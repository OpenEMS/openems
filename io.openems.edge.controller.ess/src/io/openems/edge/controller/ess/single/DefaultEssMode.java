package io.openems.edge.controller.ess.single;

import io.openems.edge.ess.controller.api.EssMode;

public enum DefaultEssMode {

	ZERO(EssMode.ZERO), //

	BALANCING(EssMode.BALANCING), //

	;

	public final EssMode essMode;

	DefaultEssMode(EssMode essMode) {
		this.essMode = essMode;
	}
}
