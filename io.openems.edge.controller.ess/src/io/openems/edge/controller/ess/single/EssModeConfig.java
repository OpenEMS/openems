package io.openems.edge.controller.ess.single;

import io.openems.edge.ess.controller.api.EssMode;

public enum EssModeConfig {

	ZERO(EssMode.ZERO), //

	GRID_BUY_LIMIT(EssMode.GRID_BUY_LIMIT), //

	GRID_SELL_LIMIT(EssMode.GRID_SELL_LIMIT), //

	BALANCING(EssMode.BALANCING), //

	DELAY_DISCHARGE(EssMode.DELAY_DISCHARGE), //

	CHARGE_FROM_GRID_25(EssMode.CHARGE_FROM_GRID_25), //

	CHARGE_FROM_GRID_50(EssMode.CHARGE_FROM_GRID_50), //

	CHARGE_FROM_GRID_75(EssMode.CHARGE_FROM_GRID_75), //

	CHARGE_FROM_GRID_100(EssMode.CHARGE_FROM_GRID_100), //

	DELAY_CHARGE(EssMode.DELAY_CHARGE), //

	LIMIT_CHARGE(EssMode.LIMIT_CHARGE), //

	DISCHARGE_CONSUMPTION(EssMode.DISCHARGE_CONSUMPTION), //

	;

	public final EssMode essMode;

	EssModeConfig(EssMode essMode) {
		this.essMode = essMode;
	}
}
