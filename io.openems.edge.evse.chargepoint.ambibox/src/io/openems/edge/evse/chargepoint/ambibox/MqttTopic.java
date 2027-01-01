package io.openems.edge.evse.chargepoint.ambibox;

public class MqttTopic {

	/*
	 * MQTT topics of the charger's IPC interface as absolute, full topics below the
	 * fixed prefix PREFIX. The charger publishes all values flat below the prefix.
	 * See vendor IPC documentation (sid-OS) and the
	 * ha-ambiconnect/ioBroker.ambiconnect integrations, measured on firmware 0.4.8.
	 */
	public static final String PREFIX = "device/evCharger/0/";

	public static final String POWER_AC = PREFIX + "powerAc";
	public static final String POWER_DC = PREFIX + "powerDc";
	public static final String CURRENT_DC = PREFIX + "currentDc";
	public static final String VOLTAGE_DC = PREFIX + "voltageDc";
	public static final String VOLTAGE_AC = PREFIX + "voltageAc";
	public static final String VOLTAGE_AC_L1 = PREFIX + "voltageAc1";
	public static final String VOLTAGE_AC_L2 = PREFIX + "voltageAc2";
	public static final String VOLTAGE_AC_L3 = PREFIX + "voltageAc3";
	public static final String CURRENT_AC = PREFIX + "currentAc";
	public static final String CURRENT_AC_L1 = PREFIX + "currentAc1";
	public static final String CURRENT_AC_L2 = PREFIX + "currentAc2";
	public static final String CURRENT_AC_L3 = PREFIX + "currentAc3";
	public static final String FREQUENCY = PREFIX + "frequency";
	public static final String ENERGY_IMPORT = PREFIX + "energyAcImport";
	public static final String ENERGY_EXPORT = PREFIX + "energyAcExport";
	public static final String ENERGY_IMPORT_SESSION = PREFIX + "energyAcImportSession";
	public static final String INVERTER_TEMPERATURE = PREFIX + "inverterTemperature";
	public static final String SOC = PREFIX + "soc";
	public static final String EV_CONNECTED = PREFIX + "evConnected";
	public static final String SESSION_STATE = PREFIX + "sessionState";
	public static final String CONTROL_MODE = PREFIX + "controlMode";
	public static final String SLEEP = PREFIX + "sleep";
	public static final String REPLUG_REQUIRED = PREFIX + "replugRequired";
	public static final String WAKE_UP_BLOCKED = PREFIX + "wakeUpBlocked";

	// Control topics
	public static final String CONTROL_LIMIT_CHARGE_POWER = PREFIX + "limitChargePower";
	public static final String CONTROL_STOP_CHARGE = PREFIX + "stopCharge";
	public static final String CONTROL_WAKE_UP = PREFIX + "wakeUp";

	private MqttTopic() {
	}

}
