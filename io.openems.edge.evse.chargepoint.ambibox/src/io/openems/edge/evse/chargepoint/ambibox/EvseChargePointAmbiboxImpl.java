package io.openems.edge.evse.chargepoint.ambibox;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_BEFORE_PROCESS_IMAGE;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static org.osgi.service.component.annotations.ConfigurationPolicy.REQUIRE;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.nio.charset.StandardCharsets;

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
import io.openems.edge.bridge.mqtt.api.BridgeMqtt;
import io.openems.edge.bridge.mqtt.api.BridgeMqtt.MqttSubscription;
import io.openems.edge.bridge.mqtt.api.MqttMessage;
import io.openems.edge.bridge.mqtt.api.QoS;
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
public class EvseChargePointAmbiboxImpl extends EvseChargePointAmbibox
		implements EvseChargePoint, ElectricityMeter, OpenemsComponent, EventHandler {

	private final Logger log = LoggerFactory.getLogger(EvseChargePointAmbiboxImpl.class);

	/*
	 * MQTT topics of the charger's IPC interface, relative to the fixed topic
	 * prefix TOPIC_PREFIX. The charger publishes all values flat below the prefix.
	 * See vendor IPC documentation (sid-OS) and the
	 * ha-ambiconnect/ioBroker.ambiconnect integrations, measured on firmware 0.4.8.
	 */
	private static final String TOPIC_PREFIX = "device/evCharger/0";

	/*
	 * The charger drops the charging session below approx. 510 W DC, so the minimum
	 * DC power sent to the .limitChargePower. topic is 600 W.
	 */
	private static final int MIN_DC_POWER = 600;

	/*
	 * Factor to convert an AC set-point in W to the DC-side .limitChargePower. in W.
	 */
	private static final double EFFICIENCY_AC_TO_DC = 0.95;

	/*
	 * Maximum AC charging power of the ambiCHARGE Home in W (fixed hardware limit).
	 */
	private static final int MAX_HW_POWER = 11000;
	private static final String TOPIC_POWER_AC = "powerAc";
	private static final String TOPIC_POWER_DC = "powerDc";
	private static final String TOPIC_CURRENT_DC = "currentDc";
	private static final String TOPIC_VOLTAGE_DC = "voltageDc";
	private static final String TOPIC_VOLTAGE_AC = "voltageAc";
	private static final String TOPIC_VOLTAGE_AC_L1 = "voltageAc1";
	private static final String TOPIC_VOLTAGE_AC_L2 = "voltageAc2";
	private static final String TOPIC_VOLTAGE_AC_L3 = "voltageAc3";
	private static final String TOPIC_CURRENT_AC = "currentAc";
	private static final String TOPIC_CURRENT_AC_L1 = "currentAc1";
	private static final String TOPIC_CURRENT_AC_L2 = "currentAc2";
	private static final String TOPIC_CURRENT_AC_L3 = "currentAc3";
	private static final String TOPIC_FREQUENCY = "frequency";
	private static final String TOPIC_ENERGY_IMPORT = "energyAcImport";
	private static final String TOPIC_ENERGY_EXPORT = "energyAcExport";
	private static final String TOPIC_ENERGY_IMPORT_SESSION = "energyAcImportSession";
	private static final String TOPIC_INVERTER_TEMPERATURE = "inverterTemperature";
	private static final String TOPIC_SOC = "soc";
	private static final String TOPIC_EV_CONNECTED = "evConnected";
	private static final String TOPIC_SESSION_STATE = "sessionState";
	private static final String TOPIC_CONTROL_MODE = "controlMode";
	private static final String TOPIC_SLEEP = "sleep";
	private static final String TOPIC_REPLUG_REQUIRED = "replugRequired";
	private static final String TOPIC_WAKE_UP_BLOCKED = "wakeUpBlocked";
	private static final String TOPIC_CONTROL_LIMIT_CHARGE_POWER = "limitChargePower";
	private static final String TOPIC_CONTROL_STOP_CHARGE = "stopCharge";
	private static final String TOPIC_CONTROL_WAKE_UP = "wakeUp";

	private Config config;
	private MqttSubscription subscription;

	private volatile BridgeMqtt mqttBridge;

	@Reference(//
			policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.mqtt_id})(enabled=true))")
	protected void setMqttBridge(BridgeMqtt mqttBridge) {
		this.mqttBridge = mqttBridge;
	}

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
		var topicFilter = TOPIC_PREFIX + "/#";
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
		var subtopic = message.topic().substring(TOPIC_PREFIX.length());
		if (subtopic.startsWith("/")) {
			subtopic = subtopic.substring(1);
		}
		try {
			switch (subtopic) {
			case TOPIC_POWER_AC -> // negative while charging -> invert for OpenEMS
				setValue(this, ElectricityMeter.ChannelId.ACTIVE_POWER, (int) Math.round(-parseDouble(payload)));
			case TOPIC_POWER_DC -> // negative while charging -> invert for OpenEMS
				setValue(this, EvseChargePointAmbibox.ChannelId.POWER_DC, (int) Math.round(-parseDouble(payload)));
			case TOPIC_CURRENT_DC -> // negative while charging -> invert for OpenEMS
				setValue(this, EvseChargePointAmbibox.ChannelId.CURRENT_DC, -parseDouble(payload));
			case TOPIC_VOLTAGE_DC ->
				setValue(this, EvseChargePointAmbibox.ChannelId.VOLTAGE_DC, parseDouble(payload));
			case TOPIC_VOLTAGE_AC -> // V -> mV
				setValue(this, ElectricityMeter.ChannelId.VOLTAGE, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_VOLTAGE_AC_L1 -> // V -> mV
				setValue(this, ElectricityMeter.ChannelId.VOLTAGE_L1, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_VOLTAGE_AC_L2 -> // V -> mV
				setValue(this, ElectricityMeter.ChannelId.VOLTAGE_L2, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_VOLTAGE_AC_L3 -> // V -> mV
				setValue(this, ElectricityMeter.ChannelId.VOLTAGE_L3, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_CURRENT_AC -> // A -> mA
				setValue(this, ElectricityMeter.ChannelId.CURRENT, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_CURRENT_AC_L1 -> // A -> mA
				setValue(this, ElectricityMeter.ChannelId.CURRENT_L1, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_CURRENT_AC_L2 -> // A -> mA
				setValue(this, ElectricityMeter.ChannelId.CURRENT_L2, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_CURRENT_AC_L3 -> // A -> mA
				setValue(this, ElectricityMeter.ChannelId.CURRENT_L3, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_FREQUENCY -> // Hz -> mHz
				setValue(this, ElectricityMeter.ChannelId.FREQUENCY, (int) Math.round(parseDouble(payload) * 1000));
			case TOPIC_ENERGY_IMPORT -> setValue(this, ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY,
					(long) Math.round(parseDouble(payload)));
			case TOPIC_ENERGY_EXPORT -> setValue(this, ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY,
					(long) Math.round(parseDouble(payload)));
			case TOPIC_ENERGY_IMPORT_SESSION -> setValue(this, EvseChargePointAmbibox.ChannelId.ENERGY_SESSION,
					(long) Math.round(parseDouble(payload)));
			case TOPIC_INVERTER_TEMPERATURE -> setValue(this, EvseChargePointAmbibox.ChannelId.INVERTER_TEMPERATURE,
					parseDouble(payload));
			case TOPIC_SOC ->
				setValue(this, EvseChargePointAmbibox.ChannelId.EV_SOC, (int) Math.round(parseDouble(payload)));
			case TOPIC_EV_CONNECTED ->
				setValue(this, EvseChargePointAmbibox.ChannelId.EV_CONNECTED, parseBoolean(payload));
			case TOPIC_SESSION_STATE -> this.handleSessionState(payload);
			case TOPIC_CONTROL_MODE -> this.handleControlMode(payload);
			case TOPIC_SLEEP -> setValue(this, EvseChargePointAmbibox.ChannelId.SLEEP, parseBoolean(payload));
			case TOPIC_REPLUG_REQUIRED -> {
				var replugRequired = parseBoolean(payload);
				setValue(this, EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, replugRequired);
				setValue(this, EvseChargePointAmbibox.ChannelId.STATE_REPLUG_REQUIRED, replugRequired);
			}
			case TOPIC_WAKE_UP_BLOCKED ->
				setValue(this, EvseChargePointAmbibox.ChannelId.WAKE_UP_BLOCKED, parseBoolean(payload));
			default -> {
				// ignore other topics
			}
			}
		} catch (Exception e) {
			this.log.warn("Failed to handle MQTT message on topic [{}] with payload [{}]: {}", message.topic(), payload,
					e.getMessage());
		}
	}

	private void handleSessionState(String state) {
		setValue(this, EvseChargePointAmbibox.ChannelId.SESSION_STATE, state);
		setValue(this, EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, "ERROR".equalsIgnoreCase(state));
	}

	private void handleControlMode(String mode) {
		setValue(this, EvseChargePointAmbibox.ChannelId.CONTROL_MODE, mode);
		setValue(this, EvseChargePointAmbibox.ChannelId.STATE_NOT_CONTROLLABLE, //
				!this.config.readOnly() && !"CONTROLLABLE".equalsIgnoreCase(mode));
	}

	private static double parseDouble(String payload) {
		return Double.parseDouble(payload);
	}

	private static boolean parseBoolean(String payload) {
		return Boolean.parseBoolean(payload) || payload.equals("1");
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
				.setApplySetPoint(new ApplySetPoint.Ability.Watt(THREE_PHASE, //
						ApplySetPoint.MIN_POWER_THREE_PHASE, //
						MAX_HW_POWER)) //
				.setIsEvConnected(this.getEvConnectedChannel().value().orElse(false)) //
				.setIsReadyForCharging(this.getIsReadyForCharging()) //
				// Phase Switch not available
				.setPhaseSwitchManual(null)//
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
		var prefix = TOPIC_PREFIX;
		if (setPointInWatt <= 0) {
			// A limit of 0 is no pause on this charger; end the session instead.
			// Do not stop while the session is still starting up, that would throw
			// the charger into an error state requiring a replug.
			if (this.isCharging()) {
				bridge.publish(prefix + "/" + TOPIC_CONTROL_STOP_CHARGE, "true", QoS.AT_LEAST_ONCE, false);
			}
			return;
		}
		var dcPower = Math.clamp(Math.round(setPointInWatt * EFFICIENCY_AC_TO_DC), MIN_DC_POWER,
				Math.round(MAX_HW_POWER * EFFICIENCY_AC_TO_DC));
		bridge.publish(prefix + "/" + TOPIC_CONTROL_LIMIT_CHARGE_POWER, String.valueOf(dcPower), QoS.AT_LEAST_ONCE,
				true);
		if (!this.isCharging() && !this.getReplugRequiredChannel().value().orElse(false)
				&& !this.getWakeUpBlockedChannel().value().orElse(false)) {
			bridge.publish(prefix + "/" + TOPIC_CONTROL_WAKE_UP, "true", QoS.AT_LEAST_ONCE, false);
		}
	}

	private boolean isCharging() {
		var state = this.getSessionStateChannel().value().orElse("");
		return state.toUpperCase().contains("CHARGE");
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case TOPIC_CYCLE_BEFORE_PROCESS_IMAGE -> {
			this.updateIsReadyForCharging();
		}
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
