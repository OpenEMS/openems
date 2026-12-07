package io.openems.edge.evse.chargepoint.ambibox;

import io.openems.common.types.OptionsEnum;

/**
 * Session state of the Ambibox charger, as reported via MQTT topic
 * 'sessionState' (e.g. STOPPED, SESSION_SETUP, CHARGE_LOOP, ERROR).
 */
public enum SessionState implements OptionsEnum {
	UNDEFINED(-1, "Undefined"), //
	STOPPED(0, "Stopped"), //
	SESSION_SETUP(1, "Session setup"), //
	CHARGE_LOOP(2, "Charge loop"), //
	ERROR(3, "Error") //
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
