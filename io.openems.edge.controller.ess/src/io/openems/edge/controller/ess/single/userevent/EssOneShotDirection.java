package io.openems.edge.controller.ess.single.userevent;

import io.openems.edge.ess.controller.api.EssMode;

public enum EssOneShotDirection {
	CHARGE(EssMode.FORCE_CHARGE), //
	DISCHARGE(EssMode.FORCE_DISCHARGE), //
	;

	public final EssMode forceMode;

	EssOneShotDirection(EssMode forceMode) {
		this.forceMode = forceMode;
	}
}
