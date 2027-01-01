package io.openems.edge.thermometer.core;

import static io.openems.edge.common.channel.ChannelUtils.setValue;

import java.util.Objects;
import java.util.function.Consumer;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.metatype.annotations.Designate;

import io.openems.common.channel.Unit;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.function.Disposable;
import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.thermometer.api.Thermometer;

/**
 * Exposes the value of any OpenEMS {@link Channel} as a {@link Thermometer}.
 *
 * <p>
 * This makes a temperature that is only available as a Channel of some other
 * Component (e.g. a battery module temperature, an inverter sensor, a Modbus
 * register) usable wherever a {@link Thermometer} component is required.
 *
 * <p>
 * The source value is copied instantly via an Update-Listener on the source
 * Channel and converted to the Thermometer unit [0.1 °C], so consumers see the
 * value in the same Cycle. The Cycle-event handler only keeps the Listener
 * subscription in sync with the configured source Channel.
 */
@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Thermometer.FromChannel", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE, //
		property = { //
				"event.topics=" + EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
		})
public class ThermometerFromChannelImpl extends AbstractOpenemsComponent
		implements ThermometerFromChannel, Thermometer, OpenemsComponent, EventHandler {

	@Reference
	private ComponentManager componentManager;

	private Config config;
	private boolean initialized;
	private Channel<?> sourceChannel;
	private Disposable subscription;

	public ThermometerFromChannelImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Thermometer.ChannelId.values(), //
				ThermometerFromChannel.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.initialized = false;
		this.updateSubscription();
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.updateSubscription();
	}

	@Override
	@Deactivate
	protected void deactivate() {
		this.disposeSubscription();
		super.deactivate();
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
			-> this.updateSubscription();
		}
	}

	/**
	 * Keeps the Update-Listener subscription in sync with the configured source
	 * Channel, e.g. if the source Component appears late or was restarted. The
	 * actual value copy happens instantly in {@link #onSourceUpdate(Value)}.
	 */
	private void updateSubscription() {
		final Channel<?> channel = this.resolveSourceChannel();
		if (this.initialized && channel == this.sourceChannel) {
			return; // unchanged
		}
		this.initialized = true;
		this.disposeSubscription();
		this.sourceChannel = channel;
		if (channel == null) {
			setValue(this, ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true);
			setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			this.applyTemperature(null);
			return;
		}
		setValue(this, ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false);
		this.subscription = this.subscribe(channel);
		this.onSourceUpdate(channel.value()); // initial sync
	}

	private Channel<?> resolveSourceChannel() {
		final ChannelAddress address;
		try {
			address = ChannelAddress.fromString(this.config.sourceChannelAddress());
		} catch (OpenemsNamedException e) {
			return null;
		}
		try {
			return this.componentManager.getChannel(address);
		} catch (IllegalArgumentException | OpenemsNamedException e) {
			return null;
		}
	}

	private <T> Disposable subscribe(Channel<T> channel) {
		final Consumer<Value<T>> callback = this::onSourceUpdate;
		channel.onUpdate(callback);
		return () -> channel.removeOnUpdateCallback(callback);
	}

	private void disposeSubscription() {
		if (this.subscription != null) {
			this.subscription.dispose();
		}
	}

	/**
	 * Copies the source value instantly: converts it to [0.1 °C] and applies it to
	 * the {@link Thermometer.ChannelId#TEMPERATURE} Channel in the same Cycle.
	 *
	 * @param value the source Channel value
	 */
	private void onSourceUpdate(Value<?> value) {
		final var rawValue = value.get();
		if (!(rawValue instanceof Number number)) {
			// No (numeric) value available -> pass through 'undefined'
			setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			this.applyTemperature(null);
			return;
		}

		// Determine the source unit
		final var sourceUnit = switch (this.config.sourceUnit()) {
		case AUTO -> this.sourceChannel.channelDoc().getUnit();
		case DEGREE_CELSIUS -> Unit.DEGREE_CELSIUS;
		case DEZIDEGREE_CELSIUS -> Unit.DEZIDEGREE_CELSIUS;
		};

		// Find the scale factor of the source unit relative to [°C]
		final Integer scaleToDegree;
		if (sourceUnit == Unit.DEGREE_CELSIUS) {
			scaleToDegree = 0;
		} else if (sourceUnit.baseUnit == Unit.DEGREE_CELSIUS) {
			scaleToDegree = sourceUnit.scaleFactor;
		} else {
			scaleToDegree = null;
		}

		if (scaleToDegree == null) {
			// Source unit is not a temperature unit -> cannot convert
			setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, true);
			this.applyTemperature(null);
			return;
		}
		setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false);

		// Convert to [0.1 °C] (the Thermometer TEMPERATURE unit)
		final var factor = Math.pow(10, scaleToDegree + 1);
		this.applyTemperature((int) Math.round(number.doubleValue() * factor));
	}

	/**
	 * Sets the {@link Thermometer.ChannelId#TEMPERATURE} Channel and applies its
	 * process image instantly if the value changed.
	 *
	 * @param value the temperature in [0.1 °C], or null for 'undefined'
	 */
	private void applyTemperature(Integer value) {
		setValue(this, Thermometer.ChannelId.TEMPERATURE, value);
		if (!Objects.equals(this.getTemperature().get(), value)) {
			this.getTemperatureChannel().nextProcessImage();
		}
	}

	@Override
	public String debugLog() {
		return this.getTemperature().asString();
	}
}
