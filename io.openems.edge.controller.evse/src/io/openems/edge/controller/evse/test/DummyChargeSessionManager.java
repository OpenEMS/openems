package io.openems.edge.controller.evse.test;

import java.time.Clock;

import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.single.ChargeSessionManager;

public class DummyChargeSessionManager extends ChargeSessionManager {

	public DummyChargeSessionManager(Clock clock) {
		super(clock);
	}

	public void setChargeSession(ChargeSession chargeSession) {
		this.currentSession = chargeSession;
	}

	@Override
	public void startNewSession() {
		// Do nothing
	}
}
