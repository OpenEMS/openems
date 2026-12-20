package io.openems.edge.controller.ess.single.userevent;

import io.openems.edge.ess.controller.api.EssMode;

public final class EssUserEventRunContext {

	private final Integer soc;
	private final boolean chargeFromGridAllowed;
	private final boolean dischargeToGridAllowed;
	private EssMode mode;
	private Integer powerW;

	public EssUserEventRunContext(Integer soc, boolean chargeFromGridAllowed, boolean dischargeToGridAllowed) {
		this.soc = soc;
		this.chargeFromGridAllowed = chargeFromGridAllowed;
		this.dischargeToGridAllowed = dischargeToGridAllowed;
	}

	public Integer getSoc() {
		return this.soc;
	}

	public boolean isChargeFromGridAllowed() {
		return this.chargeFromGridAllowed;
	}

	public boolean isDischargeToGridAllowed() {
		return this.dischargeToGridAllowed;
	}

	public void setAction(EssMode mode, Integer powerW) {
		this.mode = mode;
		this.powerW = powerW;
	}

	public EssMode getMode() {
		return this.mode;
	}

	public Integer getPowerW() {
		return this.powerW;
	}
}
