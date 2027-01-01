package io.openems.edge.thermometer.channel;

import static io.openems.edge.common.channel.ChannelUtils.setValue;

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
import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.channel.Channel;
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
 * The source value is read once per Cycle (on
 * {@link EdgeEventConstants#TOPIC_CYCLE_AFTER_PROCESS_IMAGE}) and converted to
 * the Thermometer unit [0.1 °C].
 */
@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Thermometer.Channel", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE, //
		property = { //
				"event.topics=" + EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
		})
public class ThermometerChannelImpl extends AbstractOpenemsComponent
		implements ThermometerChannel, Thermometer, OpenemsComponent, EventHandler {

	@Reference
	private ComponentManager componentManager;

	private Config config;

	public ThermometerChannelImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Thermometer.ChannelId.values(), //
				ThermometerChannel.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.config = config;
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
			-> this.updateTemperature();
		}
	}

	/**
	 * Reads the source Channel, converts its value to [0.1 °C] and applies it to
	 * the {@link Thermometer.ChannelId#TEMPERATURE} Channel.
	 */
	private void updateTemperature() {
		// Resolve the source Channel-Address
		final ChannelAddress address;
		try {
			address = ChannelAddress.fromString(this.config.sourceChannelAddress());
		} catch (OpenemsNamedException e) {
			setValue(this, ThermometerChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true);
			setValue(this, ThermometerChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			setValue(this, Thermometer.ChannelId.TEMPERATURE, null);
			return;
		}

		// Resolve the source Channel
		final Channel<?> channel;
		try {
			channel = this.componentManager.getChannel(address);
		} catch (IllegalArgumentException | OpenemsNamedException e) {
			setValue(this, ThermometerChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true);
			setValue(this, ThermometerChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			setValue(this, Thermometer.ChannelId.TEMPERATURE, null);
			return;
		}
		setValue(this, ThermometerChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false);

		// Read the source value
		final var value = channel.value().get();
		if (!(value instanceof Number number)) {
			// No (numeric) value available -> pass through 'undefined'
			setValue(this, ThermometerChannel.ChannelId.WRONG_SOURCE_UNIT, false);
			setValue(this, Thermometer.ChannelId.TEMPERATURE, null);
			return;
		}

		// Determine the source unit
		final var sourceUnit = switch (this.config.sourceUnit()) {
		case AUTO -> channel.channelDoc().getUnit();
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
			setValue(this, ThermometerChannel.ChannelId.WRONG_SOURCE_UNIT, true);
			setValue(this, Thermometer.ChannelId.TEMPERATURE, null);
			return;
		}
		setValue(this, ThermometerChannel.ChannelId.WRONG_SOURCE_UNIT, false);

		// Convert to [0.1 °C] (the Thermometer TEMPERATURE unit) and apply
		final var factor = Math.pow(10, scaleToDegree + 1);
		setValue(this, Thermometer.ChannelId.TEMPERATURE, (int) Math.round(number.doubleValue() * factor));
	}

	@Override
	public String debugLog() {
		return this.getTemperature().asString();
	}

}
