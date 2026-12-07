package io.openems.edge.evse.chargepoint.ambibox;

import io.openems.common.types.OptionsEnum;

/**
 * Session state of the Ambibox charger, as reported via MQTT topic
 * 'sessionState'.
 */
public enum SessionState implements OptionsEnum {
	UNDEFINED(-1, "Undefined"), //
	STOPPED(10, "Stopped"), //
	SESSION_SETUP(20, "Session setup"), //
	CABLE_CHECK(30, "Cable check"), //
	CHARGE_PARAMETER_DISCOVERY(40, "Charge parameter discovery"), //
	PRE_CHARGE(50, "Pre-charge"), //
	CHARGE_LOOP(60, "Charge loop"), //
	POST_CHARGE(70, "Post-charge"), //
	ERROR(80, "Error") //
	;

	private final int value;
	private final String name;

	SessionState(int value, String name) {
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
		return SessionState.UNDEFINED;
	}
}
