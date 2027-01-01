package io.openems.edge.ess.controller.api;

import io.openems.common.types.OptionsEnum;

public enum EssMode implements OptionsEnum {

	UNDEFINED(-1, "Undefined"), //

	ZERO(0, "Zero"), //

	GRID_BUY_LIMIT(1, "Grid-Buy Limit"), //

	GRID_SELL_LIMIT(2, "Grid-Sell Limit"), //

	EMERGENCY_CAPACITY_RESERVE(3, "Emergency Capacity Reserve"), //

	FUSE_PROTECTION(4, "Fuse Protection"), //

	BALANCING(10, "Balancing"), //

	DELAY_DISCHARGE(20, "Delay Discharge"), //

	CHARGE_FROM_GRID_25(24, "Charge from Grid (25%)"), //

	CHARGE_FROM_GRID_50(25, "Charge from Grid (50%)"), //

	CHARGE_FROM_GRID_75(26, "Charge from Grid (75%)"), //

	CHARGE_FROM_GRID_100(27, "Charge from Grid (100%)"), //

	DELAY_CHARGE(30, "Delay Charge"), //

	DISCHARGE_CONSUMPTION(31, "Discharge Consumption"), //

	DISCHARGE_TO_GRID(34, "Discharge to Grid"), //

	LIMIT_CHARGE(40, "Limit Charge"), //

	FORCE_CHARGE(50, "Force Charge"), //

	FORCE_DISCHARGE(51, "Force Discharge"), //

	;

	private final int value;
	private final String name;

	EssMode(int value, String name) {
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
		return UNDEFINED;
	}
}