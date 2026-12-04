package io.openems.edge.evse.chargepoint.ambibox;

import static io.openems.edge.bridge.modbus.api.ElementToChannelConverters.INVERT;
import static io.openems.edge.bridge.modbus.api.ElementToChannelConverters.SCALE_FACTOR_3;
import static io.openems.edge.bridge.modbus.api.element.WordOrder.LSWMSW;
import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_BEFORE_PROCESS_IMAGE;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static org.osgi.service.component.annotations.ConfigurationPolicy.REQUIRE;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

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

import eu.chargetime.ocpp.model.core.ChargingProfile;
import eu.chargetime.ocpp.model.core.ChargingProfileKindType;
import eu.chargetime.ocpp.model.core.ChargingProfilePurposeType;
import eu.chargetime.ocpp.model.core.ChargingRateUnitType;
import eu.chargetime.ocpp.model.core.ChargingSchedule;
import eu.chargetime.ocpp.model.core.ChargingSchedulePeriod;
import eu.chargetime.ocpp.model.smartcharging.SetChargingProfileRequest;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.bridge.modbus.api.BridgeModbus;
import io.openems.edge.bridge.modbus.api.ModbusComponent;
import io.openems.edge.bridge.modbus.api.ModbusProtocol;
import io.openems.edge.bridge.modbus.api.element.DummyRegisterElement;
import io.openems.edge.bridge.modbus.api.element.FloatDoublewordElement;
import io.openems.edge.bridge.modbus.api.element.SignedDoublewordElement;
import io.openems.edge.bridge.modbus.api.element.UnsignedDoublewordElement;
import io.openems.edge.bridge.modbus.api.task.FC16WriteRegistersTask;
import io.openems.edge.bridge.modbus.api.task.FC3ReadRegistersTask;
import io.openems.edge.bridge.modbus.api.task.FC4ReadInputRegistersTask;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.taskmanager.Priority;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;
import io.openems.edge.evse.api.common.ApplySetPoint;
import io.openems.edge.evse.bridge.ocpp.api.BridgeOcpp;
import io.openems.edge.evse.bridge.ocpp.api.OcppEventListener;
import io.openems.edge.evse.chargepoint.ambibox.enums.ControlMode;
import io.openems.edge.evse.chargepoint.ambibox.enums.EvseState;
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
@GenerateTargetsFromReferences("Modbus")
public class EvseChargePointAmbiboxImpl extends EvseChargePointAmbibox
		implements EvseChargePoint, ElectricityMeter, OpenemsComponent, EventHandler, ModbusComponent {

	private final Logger log = LoggerFactory.getLogger(EvseChargePointAmbiboxImpl.class);

	private Config config;
	private volatile BridgeOcpp ocppBridge;
	private OcppEventListener ocppEventListener;

	@Override
	@Reference(//
			policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.modbus_id})(enabled=true))")
	protected void setModbus(BridgeModbus modbus) {
		super.setModbus(modbus);
	}

	@Reference(//
			policy = DYNAMIC, policyOption = GREEDY, cardinality = OPTIONAL //
	)
	protected void setOcppBridge(BridgeOcpp ocppBridge) {
		this.ocppBridge = ocppBridge;
	}

	protected void unsetOcppBridge(BridgeOcpp ocppBridge) {
		this.ocppBridge = null;
	}

	public EvseChargePointAmbiboxImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				ModbusComponent.ChannelId.values(), //
				ElectricityMeter.ChannelId.values(), //
				EvseChargePoint.ChannelId.values(), //
				EvseChargePointAmbibox.ChannelId.values() //
		);
		ElectricityMeter.calculatePhasesFromActivePower(this);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		this.config = config;
		super.activate(context, config.id(), config.alias(), config.enabled(), config.modbusUnitId());
		setValue(this, EvseChargePointAmbibox.ChannelId.OCPP_CONNECTED, false);
		this.registerOcppListener();
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		this.unregisterOcppListener();
		this.config = config;
		super.modified(context, config.id(), config.alias(), config.enabled(), config.modbusUnitId());
		this.registerOcppListener();
	}

	@Override
	@Deactivate
	protected void deactivate() {
		this.unregisterOcppListener();
		super.deactivate();
	}

	private void registerOcppListener() {
		var bridge = this.ocppBridge;
		var chargeBoxId = this.config.ocppChargeBoxId();
		if (bridge == null || chargeBoxId == null || chargeBoxId.isBlank()) {
			return;
		}
		this.ocppEventListener = new OcppEventListener() {
			@Override
			public void onConnected(String id) {
				setValue(EvseChargePointAmbiboxImpl.this, EvseChargePointAmbibox.ChannelId.OCPP_CONNECTED, true);
			}

			@Override
			public void onDisconnected(String id) {
				setValue(EvseChargePointAmbiboxImpl.this, EvseChargePointAmbibox.ChannelId.OCPP_CONNECTED, false);
			}
		};
		bridge.addChargePointListener(chargeBoxId, this.ocppEventListener);
	}

	private void unregisterOcppListener() {
		var bridge = this.ocppBridge;
		var listener = this.ocppEventListener;
		var chargeBoxId = this.config == null ? null : this.config.ocppChargeBoxId();
		if (bridge != null && listener != null && chargeBoxId != null && !chargeBoxId.isBlank()) {
			bridge.removeChargePointListener(chargeBoxId, listener);
		}
		this.ocppEventListener = null;
	}

	@Override
	protected ModbusProtocol defineModbusProtocol() {
		final var inputBase = this.config.connector().inputBaseAddress;
		final var holdingBase = this.config.connector().holdingBaseAddress;

		return new ModbusProtocol(this, //

				/*
				 * Input Registers of the EV charger; see 'User Interface (Modbus TCP)'.
				 * All values are 32 bit (2 registers each); unused registers are covered
				 * by DummyRegisterElements.
				 */
				new FC4ReadInputRegistersTask(inputBase, Priority.LOW, //

						// 0: Sleep (int32; 0: awake 1: asleep)
						m(EvseChargePointAmbibox.ChannelId.SLEEP, //
								new SignedDoublewordElement(inputBase + 0).wordOrder(LSWMSW)), //

						// 2: Current AC (float32 A)
						m(ElectricityMeter.ChannelId.CURRENT, //
								new FloatDoublewordElement(inputBase + 2).wordOrder(LSWMSW), SCALE_FACTOR_3), //

						// 4/6/8: Current AC Phase 1..3 (float32 A)
						m(ElectricityMeter.ChannelId.CURRENT_L1, //
								new FloatDoublewordElement(inputBase + 4).wordOrder(LSWMSW), SCALE_FACTOR_3), //
						m(ElectricityMeter.ChannelId.CURRENT_L2, //
								new FloatDoublewordElement(inputBase + 6).wordOrder(LSWMSW), SCALE_FACTOR_3), //
						m(ElectricityMeter.ChannelId.CURRENT_L3, //
								new FloatDoublewordElement(inputBase + 8).wordOrder(LSWMSW), SCALE_FACTOR_3), //

						// 10: Voltage AC (float32 V)
						m(ElectricityMeter.ChannelId.VOLTAGE, //
								new FloatDoublewordElement(inputBase + 10).wordOrder(LSWMSW), SCALE_FACTOR_3), //

						// 12/14/16: Voltage AC Phase 1..3 (float32 V)
						m(ElectricityMeter.ChannelId.VOLTAGE_L1, //
								new FloatDoublewordElement(inputBase + 12).wordOrder(LSWMSW), SCALE_FACTOR_3), //
						m(ElectricityMeter.ChannelId.VOLTAGE_L2, //
								new FloatDoublewordElement(inputBase + 14).wordOrder(LSWMSW), SCALE_FACTOR_3), //
						m(ElectricityMeter.ChannelId.VOLTAGE_L3, //
								new FloatDoublewordElement(inputBase + 16).wordOrder(LSWMSW), SCALE_FACTOR_3), //

						// 18: Power AC (int32 W; negative value = charging)
						m(ElectricityMeter.ChannelId.ACTIVE_POWER, //
								new SignedDoublewordElement(inputBase + 18).wordOrder(LSWMSW), INVERT), //

						// 20: Power Factor (float32)
						m(EvseChargePointAmbibox.ChannelId.POWER_FACTOR, //
								new FloatDoublewordElement(inputBase + 20).wordOrder(LSWMSW)), //

						// 22: Grid Frequency (float32 Hz)
						m(ElectricityMeter.ChannelId.FREQUENCY, //
								new FloatDoublewordElement(inputBase + 22).wordOrder(LSWMSW), SCALE_FACTOR_3), //

						// 24: Energy AC (float32 Wh) - skipped; see Energy AC import/export
						new DummyRegisterElement(inputBase + 24, inputBase + 25), //

						// 26: Energy AC import (float32 Wh)
						m(ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY, //
								new FloatDoublewordElement(inputBase + 26).wordOrder(LSWMSW)), //

						// 28: Energy AC export (float32 Wh)
						m(ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY, //
								new FloatDoublewordElement(inputBase + 28).wordOrder(LSWMSW)), //

						// 30: Voltage DC (float32 V)
						m(EvseChargePointAmbibox.ChannelId.VOLTAGE_DC, //
								new FloatDoublewordElement(inputBase + 30).wordOrder(LSWMSW)), //

						// 32: Current DC (float32 A; negative value = charging)
						m(EvseChargePointAmbibox.ChannelId.CURRENT_DC, //
								new FloatDoublewordElement(inputBase + 32).wordOrder(LSWMSW), INVERT), //

						// 34: Power DC (int32 W; negative value = charging)
						m(EvseChargePointAmbibox.ChannelId.POWER_DC, //
								new SignedDoublewordElement(inputBase + 34).wordOrder(LSWMSW), INVERT), //

						// 36: Number Phases (uint32)
						m(EvseChargePointAmbibox.ChannelId.NUMBER_PHASES, //
								new UnsignedDoublewordElement(inputBase + 36).wordOrder(LSWMSW)), //

						// 38: Minimum PowerAC (int32 W)
						m(EvseChargePointAmbibox.ChannelId.CHARGER_MIN_POWER, //
								new SignedDoublewordElement(inputBase + 38).wordOrder(LSWMSW)), //

						// 40: Maximum PowerAC (int32 W)
						m(EvseChargePointAmbibox.ChannelId.CHARGER_MAX_POWER, //
								new SignedDoublewordElement(inputBase + 40).wordOrder(LSWMSW)), //

						// 42: Inverter State (enum uint32)
						m(EvseChargePointAmbibox.ChannelId.INVERTER_STATE, //
								new UnsignedDoublewordElement(inputBase + 42).wordOrder(LSWMSW)), //

						// 44: Inverter Error (enum uint32; flag set)
						m(EvseChargePointAmbibox.ChannelId.INVERTER_ERROR, //
								new UnsignedDoublewordElement(inputBase + 44).wordOrder(LSWMSW)) //
								.onUpdateCallback(value -> setValue(this, EvseChargePointAmbibox.ChannelId.STATE_INVERTER_ERROR,
										value != null && value != 0)), //

						// 46: Inverter Temperature (float32 °C)
						m(EvseChargePointAmbibox.ChannelId.INVERTER_TEMPERATURE, //
								new FloatDoublewordElement(inputBase + 46).wordOrder(LSWMSW)), //

						// 48: Capacity (float32 Wh)
						m(EvseChargePointAmbibox.ChannelId.CAPACITY, //
								new FloatDoublewordElement(inputBase + 48).wordOrder(LSWMSW)), //

						// 50: Min State of Charge (float32 %)
						m(EvseChargePointAmbibox.ChannelId.MIN_SOC, //
								new FloatDoublewordElement(inputBase + 50).wordOrder(LSWMSW)), //

						// 52: Max State of Charge (float32 %)
						m(EvseChargePointAmbibox.ChannelId.MAX_SOC, //
								new FloatDoublewordElement(inputBase + 52).wordOrder(LSWMSW)), //

						// 54: State of Charge (float32 %)
						m(EvseChargePointAmbibox.ChannelId.EV_SOC, //
								new FloatDoublewordElement(inputBase + 54).wordOrder(LSWMSW)), //

						// 56: State of Health (float32 %)
						m(EvseChargePointAmbibox.ChannelId.STATE_OF_HEALTH, //
								new FloatDoublewordElement(inputBase + 56).wordOrder(LSWMSW)), //

						// 58: Time to full SoC (uint32 s)
						m(EvseChargePointAmbibox.ChannelId.TIME_TO_FULL_SOC, //
								new UnsignedDoublewordElement(inputBase + 58).wordOrder(LSWMSW)), //

						// 60: Number Cycles (uint32)
						m(EvseChargePointAmbibox.ChannelId.NUMBER_CYCLES, //
								new UnsignedDoublewordElement(inputBase + 60).wordOrder(LSWMSW)), //

						// 62: Min ChargePower (uint32 W)
						m(EvseChargePointAmbibox.ChannelId.EV_MIN_CHARGE_POWER, //
								new UnsignedDoublewordElement(inputBase + 62).wordOrder(LSWMSW)), //

						// 64: Max ChargePower (uint32 W)
						m(EvseChargePointAmbibox.ChannelId.EV_MAX_CHARGE_POWER, //
								new UnsignedDoublewordElement(inputBase + 64).wordOrder(LSWMSW)), //

						// 66: Min DischargePower (uint32 W); discharge management not implemented
						m(EvseChargePointAmbibox.ChannelId.EV_MIN_DISCHARGE_POWER, //
								new UnsignedDoublewordElement(inputBase + 66).wordOrder(LSWMSW)), //

						// 68: Max DischargePower (uint32 W); discharge management not implemented
						m(EvseChargePointAmbibox.ChannelId.EV_MAX_DISCHARGE_POWER, //
								new UnsignedDoublewordElement(inputBase + 68).wordOrder(LSWMSW)), //

						// 70: Battery State (enum uint32)
						m(EvseChargePointAmbibox.ChannelId.BATTERY_STATE, //
								new UnsignedDoublewordElement(inputBase + 70).wordOrder(LSWMSW)), //

						// 72: Battery Temperature (float32 °C)
						m(EvseChargePointAmbibox.ChannelId.BATTERY_TEMPERATURE, //
								new FloatDoublewordElement(inputBase + 72).wordOrder(LSWMSW)), //

						// 74: Battery Error (enum uint32; flag set)
						m(EvseChargePointAmbibox.ChannelId.BATTERY_ERROR, //
								new UnsignedDoublewordElement(inputBase + 74).wordOrder(LSWMSW)) //
								.onUpdateCallback(value -> setValue(this, EvseChargePointAmbibox.ChannelId.STATE_BATTERY_ERROR,
										value != null && value != 0)), //

						// 76: Control Mode (enum uint32)
						m(EvseChargePointAmbibox.ChannelId.CONTROL_MODE, //
								new UnsignedDoublewordElement(inputBase + 76).wordOrder(LSWMSW)) //
								.onUpdateCallback(value -> setValue(this, EvseChargePointAmbibox.ChannelId.STATE_LIMITABLE_MODE,
										value != null && value == ControlMode.LIMITABLE.getValue() && !this.isReadOnly())), //

						// 78: Power DC Battery (int32 W; negative value = charging)
						m(EvseChargePointAmbibox.ChannelId.POWER_DC_BATTERY, //
								new SignedDoublewordElement(inputBase + 78).wordOrder(LSWMSW), INVERT), //

						// 80: Charge Protocol (enum uint32)
						m(EvseChargePointAmbibox.ChannelId.CHARGE_PROTOCOL, //
								new UnsignedDoublewordElement(inputBase + 80).wordOrder(LSWMSW)), //

						// 82: Session State (enum uint32)
						m(EvseChargePointAmbibox.ChannelId.SESSION_STATE, //
								new UnsignedDoublewordElement(inputBase + 82).wordOrder(LSWMSW)) //
								.onUpdateCallback(value -> setValue(this, EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR,
										value != null && value == EvseState.ERROR.getValue())), //

						// 84: EV connected (bool)
						m(EvseChargePointAmbibox.ChannelId.EV_CONNECTED, //
								new UnsignedDoublewordElement(inputBase + 84).wordOrder(LSWMSW)), //

						// 86: Seconds to departure (uint32 s)
						m(EvseChargePointAmbibox.ChannelId.SECONDS_TO_DEPARTURE, //
								new UnsignedDoublewordElement(inputBase + 86).wordOrder(LSWMSW)), //

						// 88: Departure SoC (float32 %)
						m(EvseChargePointAmbibox.ChannelId.DEPARTURE_SOC, //
								new FloatDoublewordElement(inputBase + 88).wordOrder(LSWMSW)), //

						// 90: Departure Energy (uint32 Wh)
						m(EvseChargePointAmbibox.ChannelId.DEPARTURE_ENERGY, //
								new UnsignedDoublewordElement(inputBase + 90).wordOrder(LSWMSW)), //

						// 92: Min Energy Request (uint32 Wh)
						m(EvseChargePointAmbibox.ChannelId.MIN_ENERGY_REQUEST, //
								new UnsignedDoublewordElement(inputBase + 92).wordOrder(LSWMSW)), //

						// 94: Max Energy Request (uint32 Wh)
						m(EvseChargePointAmbibox.ChannelId.MAX_ENERGY_REQUEST, //
								new UnsignedDoublewordElement(inputBase + 94).wordOrder(LSWMSW)), //

						// 96: EvCharger Error (enum uint32; flag set)
						m(EvseChargePointAmbibox.ChannelId.EV_CHARGER_ERROR, //
								new UnsignedDoublewordElement(inputBase + 96).wordOrder(LSWMSW)) //
										.onUpdateCallback(value -> this.setEvChargerErrorFlags(value)), //

						// 98: Energy AC import session (float32 Wh)
						m(EvseChargePointAmbibox.ChannelId.ENERGY_SESSION, //
								new FloatDoublewordElement(inputBase + 98).wordOrder(LSWMSW)), //

						// 100: Energy AC export session (float32 Wh)
						m(EvseChargePointAmbibox.ChannelId.ENERGY_EXPORT_SESSION, //
								new FloatDoublewordElement(inputBase + 100).wordOrder(LSWMSW)), //

						// 102: Replug Required (bool)
						m(EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, //
								new UnsignedDoublewordElement(inputBase + 102).wordOrder(LSWMSW)) //
								.onUpdateCallback(value -> setValue(this, EvseChargePointAmbibox.ChannelId.STATE_REPLUG_REQUIRED,
										value != null && value != 0)) //
				),

				/*
				 * Holding registers of the EV charger.
				 */
				new FC3ReadRegistersTask(holdingBase, Priority.LOW, //
						// 0: Target PowerAC (int32 W; negative value = charging)
						m(EvseChargePointAmbibox.ChannelId.SET_TARGET_POWER, //
								new SignedDoublewordElement(holdingBase).wordOrder(LSWMSW), INVERT)), //

				new FC16WriteRegistersTask(holdingBase, //
						// 0: Target PowerAC (int32 W; negative value = charging)
						m(EvseChargePointAmbibox.ChannelId.SET_TARGET_POWER, //
								new SignedDoublewordElement(holdingBase).wordOrder(LSWMSW), INVERT), //

						// 2: Wake Up (uint32; 1 = wake up)
						m(EvseChargePointAmbibox.ChannelId.SET_WAKE_UP, //
								new UnsignedDoublewordElement(holdingBase + 2).wordOrder(LSWMSW)) //
				));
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
	 * Applies the charge power set-point in [W]. If the charger is connected via
	 * OCPP, the set-point is sent as OCPP 'SetChargingProfile' (TxDefaultProfile,
	 * Absolute, in W); otherwise it is written to the 'Target PowerAC' Holding
	 * Register. The sign is inverted when writing the register, i.e. negative
	 * register values charge the vehicle.
	 *
	 * @param setPointInWatt the charge power in [W]; 0 stops charging
	 */
	private void applySetPoint(int setPointInWatt) {
		if (this.isOcppConnected()) {
			this.applySetPointViaOcpp(setPointInWatt);
			return;
		}
		try {
			this.setSetTargetPower(setPointInWatt);

			// Wake up the charger if charging is requested while it is asleep
			if (setPointInWatt > 0 && this.getSleepChannel().value().orElse(false)) {
				this.setWakeUp();
			}

		} catch (OpenemsNamedException e) {
			this.log.warn("Unable to apply set-point [" + setPointInWatt + " W]: " + e.getMessage());
		}
	}

	private boolean isOcppConnected() {
		var bridge = this.ocppBridge;
		var chargeBoxId = this.config.ocppChargeBoxId();
		return bridge != null && chargeBoxId != null && !chargeBoxId.isBlank() && bridge.isConnected(chargeBoxId);
	}

	private void applySetPointViaOcpp(int setPointInWatt) {
		try {
			var period = new ChargingSchedulePeriod(0, (double) setPointInWatt);
			var schedule = new ChargingSchedule(ChargingRateUnitType.W, new ChargingSchedulePeriod[] { period });
			var profile = new ChargingProfile(1, 0, ChargingProfilePurposeType.TxDefaultProfile,
					ChargingProfileKindType.Absolute, schedule);
			this.ocppBridge.send(this.config.ocppChargeBoxId(), new SetChargingProfileRequest(1, profile));
		} catch (Exception e) {
			this.log.warn("Unable to apply OCPP set-point [" + setPointInWatt + " W]: " + e.getMessage());
		}
	}

	@Override
	public String debugLog() {
		var b = new StringBuilder() //
				.append("L:").append(this.getActivePower().asString());
		if (!this.config.readOnly()) {
			b //
					.append("|SetTargetPower:") //
					.append(this.getSetTargetPowerChannel().value().asString()) //
					.append("|SessionState:") //
					.append(this.getSessionStateChannel().value().asString()) //
					.append("|EvConnected:") //
					.append(this.getEvConnectedChannel().value().asString());
		}
		return b.toString();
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

	/**
	 * Updates the IS_READY_FOR_CHARGING state.
	 */
	private void updateIsReadyForCharging() {
		if (this.config.readOnly()) {
			return;
		}

		final var isReadyForCharging = evaluateIsReadyForCharging(//
				this.getEvConnectedChannel().getNextValue().get(), //
				this.getSessionStateChannel().getNextValue().asEnum(), //
				this.getEvChargerErrorChannel().getNextValue().get());
		setValue(this, EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, isReadyForCharging);
	}

	/**
	 * Evaluates whether charging can be started or continued.
	 *
	 * @param evConnected    is an Electric-Vehicle connected
	 * @param sessionState   the {@link EvseState}
	 * @param evChargerError the 'EvCharger Error' flag set
	 * @return true if the Charge-Point is ready for charging
	 */
	private static boolean evaluateIsReadyForCharging(Boolean evConnected, EvseState sessionState,
			Integer evChargerError) {
		if (evConnected == null || !evConnected) {
			return false;
		}
		if (sessionState == EvseState.ERROR || sessionState == EvseState.UNDEFINED) {
			return false;
		}
		return evChargerError == null || evChargerError == 0;
	}

	/**
	 * Maps the 'EvCharger Error' flag set to the individual error channels.
	 *
	 * @param value the raw register value
	 */
	private void setEvChargerErrorFlags(Long value) {
		final var bits = value == null ? 0 : value;
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_EV_COMMUNICATION, (bits & (1 << 0)) != 0);
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_PE_COMMUNICATION, (bits & (1 << 1)) != 0);
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_LOAD_DUMP, (bits & (1 << 2)) != 0);
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_PLUG_TEMPERATURE, (bits & (1 << 3)) != 0);
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_CABLE_CHECK, (bits & (1 << 4)) != 0);
		setValue(this, EvseChargePointAmbibox.ChannelId.ERR_EMERGENCY_OFF, (bits & (1 << 5)) != 0);
	}

	@Override
	public PhaseRotation getPhaseRotation() {
		return PhaseRotation.L1_L2_L3;
	}

	@Override
	public boolean isReadOnly() {
		return this.config.readOnly();
	}
}
