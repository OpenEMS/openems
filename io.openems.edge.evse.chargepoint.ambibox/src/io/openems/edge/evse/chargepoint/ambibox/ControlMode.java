package io.openems.edge.evse.chargepoint.ambibox;

import io.openems.common.types.OptionsEnum;

/**
 * Control mode of the Ambibox charger, as reported via MQTT topic
 * 'controlMode'. The 'limitChargePower' limit is accepted in LIMITABLE and
 * CONTROLLABLE; only DISABLED ignores it.
 */
public enum ControlMode implements OptionsEnum {
	UNDEFINED(-1, "Undefined"), //
	DISABLED(0, "Disabled"), //
	LIMITABLE(1, "Limitable"), //
	CONTROLLABLE(2, "Controllable") //
	;

	private final int value;
	private final String name;

	ControlMode(int value, String name) {
		this.value = value;
		this.name = name;
	}

	@Override
	public int getValue() {
		return this.value;
	}

	@Override
	public String getName() {
		return this.name;
	}

	@Override
	public OptionsEnum getUndefined() {
		return ControlMode.UNDEFINED;
	}
}
