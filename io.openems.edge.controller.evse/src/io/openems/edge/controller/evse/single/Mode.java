package io.openems.edge.controller.evse.single;

import io.openems.common.types.OptionsEnum;

public enum Mode implements OptionsEnum {
	ZERO(0, "Zero", 5), //
	MINIMUM(1, "Minimum", 4), //
	SURPLUS(2, "Surplus", 1), //
	FORCE(3, "Force", 2) //
	;

	private final int value;
	private final String name;
	private final int eshPreferenceRank;

	private Mode(int value, String name, int eshPreferenceRank) {
		this.value = value;
		this.name = name;
		this.eshPreferenceRank = eshPreferenceRank;
	}

	@Override
	public int getValue() {
		return this.value;
	}

	@Override
	public String getName() {
		return this.name;
	}

	public int getEshPreferenceRank() {
		return this.eshPreferenceRank;
	}

	@Override
	public OptionsEnum getUndefined() {
		return ZERO;
	}

	public boolean isSurplusOrMinimum() {
		return switch (this) {
		case MINIMUM, SURPLUS -> true;
		case ZERO, FORCE -> false;
		};
	}
}
