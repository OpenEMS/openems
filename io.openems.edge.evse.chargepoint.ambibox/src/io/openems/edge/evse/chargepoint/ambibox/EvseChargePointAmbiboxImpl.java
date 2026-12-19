package io.openems.edge.evse.chargepoint.ambibox;

import static io.openems.common.utils.FunctionUtils.doNothing;
import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_BEFORE_PROCESS_IMAGE;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static io.openems.edge.evse.chargepoint.ambibox.Constants.EFFICIENCY_AC_TO_DC;
import static io.openems.edge.evse.chargepoint.ambibox.Constants.MAX_HW_POWER;
import static io.openems.edge.evse.chargepoint.ambibox.Constants.MIN_DC_POWER;
import static org.osgi.service.component.annotations.ConfigurationPolicy.REQUIRE;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.event.propertytypes.EventTopics;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.common.utils.EnumUtils;
import io.openems.edge.bridge.mqtt.api.BridgeMqtt;
import io.openems.edge.bridge.mqtt.api.BridgeMqtt.MqttSubscription;
import io.openems.edge.bridge.mqtt.api.MqttMessage;
import io.openems.edge.bridge.mqtt.api.QoS;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;
import io.openems.edge.evse.api.common.ApplySetPoint;
import io.openems.edge.meter.api.ElectricityMeter;
import io.openems.edge.meter.api.PhaseRotation;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Evse.ChargePoint.Ambibox", //
		immediate = true, //
		configurationPolicy = REQUIRE //
)
@EventTopics({ //
		TOPIC_CYCLE_BEFORE_PROCESS_IMAGE, //
})
@GenerateTargetsFromReferences("mqttBridge")
public class EvseChargePointAmbiboxImpl extends AbstractOpenemsComponent
		implements EvseChargePointAmbibox, EvseChargePoint, ElectricityMeter, OpenemsComponent, EventHandler {

	private final Logger log = LoggerFactory.getLogger(EvseChargePointAmbiboxImpl.class);

	private Config config;
	private MqttSubscription subscription;

	@Reference(//
			policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.mqtt_id})(enabled=true))")
	private volatile BridgeMqtt mqttBridge;

	public EvseChargePointAmbiboxImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				ElectricityMeter.ChannelId.values(), //
				EvseChargePoint.ChannelId.values(), //
				EvseChargePointAmbibox.ChannelId.values() //
		);
		ElectricityMeter.calculatePhasesFromActivePower(this);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		this.config = config;
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.subscribeToMqtt();
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		this.unsubscribeFromMqtt();
		this.config = config;
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.subscribeToMqtt();
	}

	@Override
	@Deactivate
	protected void deactivate() {
		this.unsubscribeFromMqtt();
		super.deactivate();
	}

	private void subscribeToMqtt() {
		var bridge = this.mqttBridge;
		if (bridge == null || !bridge.isConnected()) {
			return;
		}
		var topicFilter = MqttTopic.PREFIX + "#";
		this.subscription = bridge.subscribe(topicFilter, QoS.AT_LEAST_ONCE, this::handleMqttMessage);
		this.log.info("Subscribed to MQTT topics: " + topicFilter);
	}

	private void unsubscribeFromMqtt() {
		if (this.subscription != null) {
			this.subscription.unsubscribe();
			this.subscription = null;
		}
	}

	private void handleMqttMessage(MqttMessage message) {
		var payload = new String(message.payload(), StandardCharsets.UTF_8).trim();

		switch (message.topic()) {
		case MqttTopic.POWER_AC // negative while charging -> invert
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.ACTIVE_POWER, payload, -1);
		case MqttTopic.POWER_DC // negative while charging -> invert
			-> this.setIntValueWithFactor(EvseChargePointAmbibox.ChannelId.POWER_DC, payload, -1);
		case MqttTopic.CURRENT_DC // negative while charging -> invert, A -> mA
			-> this.setIntValueWithFactor(EvseChargePointAmbibox.ChannelId.CURRENT_DC, payload, -1000);
		case MqttTopic.VOLTAGE_DC // V -> mV
			-> this.setIntValueWithFactor(EvseChargePointAmbibox.ChannelId.VOLTAGE_DC, payload, 1000);
		case MqttTopic.VOLTAGE_AC // V -> mV
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.VOLTAGE, payload, 1000);
		case MqttTopic.VOLTAGE_AC_L1 // V -> mV
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.VOLTAGE_L1, payload, 1000);
		case MqttTopic.VOLTAGE_AC_L2 // V -> mV
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.VOLTAGE_L2, payload, 1000);
		case MqttTopic.VOLTAGE_AC_L3 // V -> mV
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.VOLTAGE_L3, payload, 1000);
		case MqttTopic.CURRENT_AC // A -> mA
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.CURRENT, payload, 1000);
		case MqttTopic.CURRENT_AC_L1 // A -> mA
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.CURRENT_L1, payload, 1000);
		case MqttTopic.CURRENT_AC_L2 // A -> mA
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.CURRENT_L2, payload, 1000);
		case MqttTopic.CURRENT_AC_L3 // A -> mA
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.CURRENT_L3, payload, 1000);
		case MqttTopic.FREQUENCY // Hz -> mHz
			-> this.setIntValueWithFactor(ElectricityMeter.ChannelId.FREQUENCY, payload, 1000);
		case MqttTopic.ENERGY_IMPORT //
			-> setValue(this, ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY, payload);
		case MqttTopic.ENERGY_EXPORT //
			-> setValue(this, ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY, payload);
		case MqttTopic.ENERGY_IMPORT_SESSION //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.ENERGY_SESSION, payload);
		case MqttTopic.INVERTER_TEMPERATURE //
			-> this.setIntValueWithFactor(EvseChargePointAmbibox.ChannelId.INVERTER_TEMPERATURE, payload, 1);
		case MqttTopic.SOC //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.EV_SOC, payload);
		case MqttTopic.EV_CONNECTED //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.EV_CONNECTED, payload);
		case MqttTopic.SESSION_STATE //
			-> this.handleSessionState(payload);
		case MqttTopic.CONTROL_MODE //
			-> this.handleControlMode(payload);
		case MqttTopic.SLEEP //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.SLEEP, payload);
		case MqttTopic.REPLUG_REQUIRED //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, payload);
		case MqttTopic.WAKE_UP_BLOCKED //
			-> setValue(this, EvseChargePointAmbibox.ChannelId.WAKE_UP_BLOCKED, payload);
		default //
			-> doNothing();
		}
	}

	private void setIntValueWithFactor(io.openems.edge.common.channel.ChannelId channelId, String payload,
			float factor) {
		Integer value = null;
		try {
			value = Math.round(Float.parseFloat(payload) * factor);
		} catch (Exception e) {
			this.log.warn("Failed to parse payload [{}] for channel [{}]: {}", //
					payload, channelId.name(), e.getMessage());
		}
		setValue(this, channelId, value);
	}

	private void handleSessionState(String payload) {
		var state = Optional.ofNullable(EnumUtils.toEnum(SessionState.class, payload)) //
				.orElse(SessionState.UNDEFINED);
		setValue(this, EvseChargePointAmbibox.ChannelId.SESSION_STATE, state);
		setValue(this, EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, //
				switch (state) {
				case ERROR //
					-> true;
				case CHARGE_LOOP, SESSION_SETUP, STOPPED, UNDEFINED, CABLE_CHECK, CHARGE_PARAMETER_DISCOVERY,
						PRE_CHARGE, POST_CHARGE //
					-> false;
				});
	}

	private void handleControlMode(String payload) {
		final var controlMode = Optional.ofNullable(EnumUtils.toEnum(ControlMode.class, payload))
				.orElse(ControlMode.UNDEFINED);
		setValue(this, EvseChargePointAmbibox.ChannelId.CONTROL_MODE, controlMode);
		setValue(this, EvseChargePointAmbibox.ChannelId.STATE_CONTROL_DISABLED, //
				!this.config.readOnly() // Only if: not read-only,...
						&& this.getEvConnectedChannel().getNextValue().orElse(false) // EV connected,...
						&& switch (controlMode) { // and control-mode DISABLED
						case DISABLED -> true;
						case CONTROLLABLE, LIMITABLE, UNDEFINED -> false;
						});
	}

	@Override
	public ChargePointAbilities getChargePointAbilities() {
		if (this.config == null) {
			return null;
		}
		if (this.config.readOnly()) {
			return ChargePointAbilities.create()//
					.build();
		}
		return ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.Watt(THREE_PHASE, MIN_DC_POWER, MAX_HW_POWER)) //
				.setIsEvConnected(this.getEvConnectedChannel().value().orElse(false)) //
				.setIsReadyForCharging(this.getIsReadyForCharging()) //
				.setPhaseSwitchManual(null) // Phase Switch not available
				.build();
	}

	@Override
	public void apply(ChargePointActions actions) {
		if (this.config == null || this.config.readOnly()) {
			return;
		}
		this.applySetPoint(actions.getApplySetPointInWatt().value());
	}

	/**
	 * Applies the charge power set-point in [W] (AC). The set-point is converted to
	 * DC power (the 'limitChargePower' topic acts on the DC side) and published
	 * retained to MQTT topic 'limitChargePower'. A set-point of 0 stops the
	 * charging session via 'stopCharge'.
	 *
	 * @param setPointInWatt the charge power in [W] (AC); 0 stops charging
	 */
	private void applySetPoint(int setPointInWatt) {
		var bridge = this.mqttBridge;
		if (bridge == null || !bridge.isConnected()) {
			this.log.warn("Unable to apply set-point [" + setPointInWatt + " W]: MQTT bridge not connected");
			return;
		}

		if (setPointInWatt <= 0) {
			// A limit of 0 is no pause on this charger; end the session instead.
			// Do not stop while the session is still starting up, that would throw
			// the charger into an error state requiring a replug.
			if (this.isCharging()) {
				bridge.publish(MqttTopic.CONTROL_STOP_CHARGE, "true", QoS.AT_LEAST_ONCE, false);
			}
			return;
		}

		var dcPower = Math.clamp(//
				Math.round(setPointInWatt * EFFICIENCY_AC_TO_DC), //
				MIN_DC_POWER, //
				Math.round(MAX_HW_POWER * EFFICIENCY_AC_TO_DC));
		bridge.publish(MqttTopic.CONTROL_LIMIT_CHARGE_POWER, String.valueOf(dcPower), QoS.AT_LEAST_ONCE, true);

		if (!this.isCharging() && !this.getReplugRequiredChannel().value().orElse(false)
				&& !this.getWakeUpBlockedChannel().value().orElse(false)) {
			bridge.publish(MqttTopic.CONTROL_WAKE_UP, "true", QoS.AT_LEAST_ONCE, false);
		}
	}

	private boolean isCharging() {
		return switch (this.getSessionStateChannel().value().<SessionState>asEnum()) {
		case CHARGE_LOOP -> true;
		case UNDEFINED, STOPPED, SESSION_SETUP, ERROR, CABLE_CHECK, CHARGE_PARAMETER_DISCOVERY, PRE_CHARGE,
				POST_CHARGE ->
			false;
		};
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case TOPIC_CYCLE_BEFORE_PROCESS_IMAGE //
			-> this.updateIsReadyForCharging();
		}
	}

	private void updateIsReadyForCharging() {
		if (this.config.readOnly()) {
			return;
		}
		var ready = this.getEvConnectedChannel().getNextValue().orElse(false) //
				&& !this.getReplugRequiredChannel().getNextValue().orElse(false) //
				&& !this.getStateSessionErrorChannel().getNextValue().orElse(false);
		setValue(this, EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, ready);
	}

	@Override
	public PhaseRotation getPhaseRotation() {
		return PhaseRotation.L1_L2_L3;
	}

	@Override
	public boolean isReadOnly() {
		return this.config.readOnly();
	}

	@Override
	public String debugLog() {
		return new StringBuilder() //
				.append("L:").append(this.getActivePower().asString()) //
				.append("|Ldc:").append(this.channel(EvseChargePointAmbibox.ChannelId.POWER_DC).value().asString()) //
				.append("|SessionState:").append(this.getSessionStateChannel().value().asString()) //
				.append("|ControlMode:").append(this.getControlModeChannel().value().asString()) //
				.append("|EvConnected:").append(this.getEvConnectedChannel().value().asString()) //
				.append("|ReplugRequired:").append(this.getReplugRequiredChannel().value().asString()) //
				.toString();
	}

}
