package io.openems.edge.thermometer.core;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;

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
import io.openems.common.function.Disposable;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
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
 * The source Component is injected via a dynamic {@link Reference}, so this
 * Component is notified when the source Component is activated or deactivated.
 * The source value is copied instantly via an Update-Listener on the source
 * Channel and converted to the Thermometer unit [0.1 °C], so consumers see the
 * value in the same Cycle. If the source Channel does not exist yet, e.g.
 * because it is created asynchronously, the Cycle-event handler retries
 * resolving it until it appears.
 */
@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Thermometer.FromChannel", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE, //
		property = { //
				"event.topics=" + EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
		})
@GenerateTargetsFromReferences({ "source" })
public class ThermometerFromChannelImpl extends AbstractOpenemsComponent
		implements ThermometerFromChannel, Thermometer, OpenemsComponent, EventHandler {

	private Config config;
	private boolean initialized;
	private OpenemsComponent source;
	private volatile Channel<?> sourceChannel;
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

	@Reference(cardinality = OPTIONAL, policy = DYNAMIC, //
			target = "(&(id=${config.sourceComponentId})(enabled=true))")
	protected synchronized void bindSource(OpenemsComponent source) {
		this.source = source;
		this.updateSubscription();
	}

	protected synchronized void unbindSource(OpenemsComponent source) {
		this.source = null;
		this.updateSubscription();
	}

	@Override
	@Deactivate
	protected synchronized void deactivate() {
		this.disposeSubscription();
		super.deactivate();
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE -> {
			// Fallback for asynchronously created Channels: retry resolving while no
			// source Channel is subscribed. Once subscribed, this is a no-op.
			if (this.sourceChannel == null) {
				this.updateSubscription();
			}
		}
		}
	}

	/**
	 * Keeps the Update-Listener subscription in sync with the bound source
	 * Component and the configured source Channel. The actual value copy happens
	 * instantly in {@link #onSourceUpdate(Channel, Value)}.
	 */
	private synchronized void updateSubscription() {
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
		this.onSourceUpdate(channel, channel.value()); // initial sync
	}

	private Channel<?> resolveSourceChannel() {
		if (this.config == null || this.source == null) {
			return null;
		}
		return this.source.channelOrNull(this.config.sourceChannelId());
	}

	private <T> Disposable subscribe(Channel<T> channel) {
		final Consumer<Value<T>> callback = value -> this.onSourceUpdate(channel, value);
		channel.onUpdate(callback);
		return () -> channel.removeOnUpdateCallback(callback);
	}

	private void disposeSubscription() {
		if (this.subscription != null) {
			this.subscription.dispose();
			this.subscription = null;
		}
	}

	/**
	 * Copies the source value instantly: converts it to [0.1 °C] and applies it to
	 * the {@link Thermometer.ChannelId#TEMPERATURE} Channel in the same Cycle.
	 *
	 * @param sourceChannel the source Channel
	 * @param value         the source Channel value
	 */
	private void onSourceUpdate(Channel<?> sourceChannel, Value<?> value) {
		final var rawValue = value.get();
		if (!(rawValue instanceof Number number)) {
			// No (numeric) value available -> pass through 'undefined'
			setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			this.applyTemperature(null);
			return;
		}

		// Determine the source unit from the Channel's declared unit
		final var sourceUnit = sourceChannel.channelDoc().getUnit();

		final boolean isWrongSourceUnit;
		final Integer temperature;
		if (sourceUnit == Unit.DEGREE_CELSIUS) {
			isWrongSourceUnit = false;
			// Convert from [°C] to [0.1 °C] (the Thermometer TEMPERATURE unit)
			temperature = (int) Math.round(number.doubleValue() * 10);
		} else if (sourceUnit.baseUnit == Unit.DEGREE_CELSIUS) {
			isWrongSourceUnit = false;
			// Convert to [0.1 °C] (the Thermometer TEMPERATURE unit)
			final var factor = Math.pow(10, sourceUnit.scaleFactor + 1);
			temperature = (int) Math.round(number.doubleValue() * factor);
		} else {
			isWrongSourceUnit = true;
			temperature = null;
		}
		setValue(this, ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, isWrongSourceUnit);
		this.applyTemperature(temperature);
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
