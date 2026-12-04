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
@GenerateTargetsFromReferences("Mqtt")
public class EvseChargePointAmbiboxImpl extends EvseChargePointAmbibox
		implements EvseChargePoint, ElectricityMeter, OpenemsComponent, EventHandler {

	private final Logger log = LoggerFactory.getLogger(EvseChargePointAmbiboxImpl.class);

	/*
	 * MQTT sub-topics of the charger's IPC interface, relative to the configured
	 * topic prefix. See vendor IPC documentation (sid-OS, with software v0.5.0).
	 */
	private static final String TOPIC_MEASUREMENT_POWER_AC = "measurement/powerAc";
	private static final String TOPIC_MEASUREMENT_POWER_DC = "measurement/powerDc";
	private static final String TOPIC_MEASUREMENT_VOLTAGE_AC = "measurement/voltageAc";
	private static final String TOPIC_MEASUREMENT_CURRENT_AC = "measurement/currentAc";
	private static final String TOPIC_MEASUREMENT_FREQUENCY = "measurement/frequency";
	private static final String TOPIC_MEASUREMENT_ENERGY_IMPORT = "measurement/energyImport";
	private static final String TOPIC_MEASUREMENT_ENERGY_EXPORT = "measurement/energyExport";
	private static final String TOPIC_SESSION_SOC = "session/soc";
	private static final String TOPIC_SESSION_CONNECTED = "session/connected";
	private static final String TOPIC_SESSION_STATE = "session/state";
	private static final String TOPIC_SESSION_REPLUG_REQUIRED = "session/replugRequired";
	private static final String TOPIC_SESSION_WAKE_UP_BLOCKED = "session/wakeUpBlocked";
	private static final String TOPIC_CONTROL_LIMIT_CHARGE_POWER = "control/limitChargePower";
	private static final String TOPIC_CONTROL_STOP_CHARGE = "control/stopCharge";
	private static final String TOPIC_CONTROL_WAKE_UP = "control/wakeUp";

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
		var topicFilter = this.config.topicPrefix() + "/#";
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
		var subtopic = message.topic().substring(this.config.topicPrefix().length());
		if (subtopic.startsWith("/")) {
			subtopic = subtopic.substring(1);
		}
		try {
			switch (subtopic) {
			case TOPIC_MEASUREMENT_POWER_AC -> setValue(this, ElectricityMeter.ChannelId.ACTIVE_POWER,
					(int) Math.round(parseDouble(payload)));
			case TOPIC_MEASUREMENT_POWER_DC -> setValue(this, EvseChargePointAmbibox.ChannelId.POWER_DC,
					(int) Math.round(parseDouble(payload)));
			case TOPIC_MEASUREMENT_VOLTAGE_AC -> setValue(this, ElectricityMeter.ChannelId.VOLTAGE,
					(int) Math.round(parseDouble(payload) * 1000)); // V -> mV
			case TOPIC_MEASUREMENT_CURRENT_AC -> setValue(this, ElectricityMeter.ChannelId.CURRENT,
					(int) Math.round(parseDouble(payload) * 1000)); // A -> mA
			case TOPIC_MEASUREMENT_FREQUENCY -> setValue(this, ElectricityMeter.ChannelId.FREQUENCY,
					(int) Math.round(parseDouble(payload) * 1000)); // Hz -> mHz
			case TOPIC_MEASUREMENT_ENERGY_IMPORT -> setValue(this, ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY,
					(long) Math.round(parseDouble(payload)));
			case TOPIC_MEASUREMENT_ENERGY_EXPORT -> setValue(this, ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY,
					(long) Math.round(parseDouble(payload)));
			case TOPIC_SESSION_SOC -> setValue(this, EvseChargePointAmbibox.ChannelId.EV_SOC, (int) Math.round(parseDouble(payload)));
			case TOPIC_SESSION_CONNECTED -> setValue(this, EvseChargePointAmbibox.ChannelId.EV_CONNECTED, parseBoolean(payload));
			case TOPIC_SESSION_STATE -> this.handleSessionState(payload);
			case TOPIC_SESSION_REPLUG_REQUIRED -> {
				var replugRequired = parseBoolean(payload);
				setValue(this, EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, replugRequired);
				setValue(this, EvseChargePointAmbibox.ChannelId.STATE_REPLUG_REQUIRED, replugRequired);
			}
			case TOPIC_SESSION_WAKE_UP_BLOCKED -> setValue(this, EvseChargePointAmbibox.ChannelId.WAKE_UP_BLOCKED, parseBoolean(payload));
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
		setValue(this, EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, state.toLowerCase().contains("error"));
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
						this.config.maxHwPower())) //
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
	 * DC power (the 'limitChargePower' topic acts on the DC side) and published to
	 * MQTT topic 'control/limitChargePower'. A set-point of 0 stops the charging
	 * session via 'control/stopCharge'.
	 *
	 * @param setPointInWatt the charge power in [W] (AC); 0 stops charging
	 */
	private void applySetPoint(int setPointInWatt) {
		var bridge = this.mqttBridge;
		if (bridge == null || !bridge.isConnected()) {
			this.log.warn("Unable to apply set-point [" + setPointInWatt + " W]: MQTT bridge not connected");
			return;
		}
		var prefix = this.config.topicPrefix();
		if (setPointInWatt <= 0) {
			// A limit of 0 is no pause on this charger; end the session instead.
			// Do not stop while the session is still starting up, that would throw
			// the charger into an error state requiring a replug.
			if (this.isCharging()) {
				bridge.publish(prefix + "/" + TOPIC_CONTROL_STOP_CHARGE, "true");
			}
			return;
		}
		var dcPower = Math.clamp(Math.round(setPointInWatt * this.config.efficiency()), this.config.minDcPower(),
				Math.round(this.config.maxHwPower() * this.config.efficiency()));
		bridge.publish(prefix + "/" + TOPIC_CONTROL_LIMIT_CHARGE_POWER, String.valueOf(dcPower));
		if (!this.isCharging() && !this.getReplugRequiredChannel().value().orElse(false)
				&& !this.getWakeUpBlockedChannel().value().orElse(false)) {
			bridge.publish(prefix + "/" + TOPIC_CONTROL_WAKE_UP, "1");
		}
	}

	private boolean isCharging() {
		var state = this.getSessionStateChannel().value().orElse("");
		return state.toLowerCase().contains("charg");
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
				.append("|EvConnected:").append(this.getEvConnectedChannel().value().asString()) //
				.append("|ReplugRequired:").append(this.getReplugRequiredChannel().value().asString()) //
				.toString();
	}

}
