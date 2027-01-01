package io.openems.edge.controller.evse.single;

import java.time.Clock;

public class ChargeSessionManager {
	private final Clock clock;

	protected ChargeSession currentSession;
	private Long previousTotalEnergy;

	public ChargeSessionManager(Clock clock) {
		this.clock = clock;
		this.currentSession = ChargeSession.create(this.clock);
	}

	/**
	 * Gets the current charge session.
	 *
	 * @return the current charge session
	 */
	public ChargeSession getCurrentSession() {
		return this.currentSession;
	}

	/**
	 * Starts a new charge session.
	 */
	public void startNewSession() {
		this.currentSession = ChargeSession.create(this.clock);
	}

	/**
	 * Calculates and adds the charged energy since the previous update.
	 *
	 * @param isReadyForCharging indicates whether the charge point is ready for
	 *                           charging
	 * @param totalEnergy        the total energy in watt-hours reported by the
	 *                           charge point
	 * @return the increase in charged energy in watt-hours
	 */
	public int increaseChargedWh(boolean isReadyForCharging, Long totalEnergy) {
		if (totalEnergy == null) {
			return 0;
		}

		if (!isReadyForCharging || this.previousTotalEnergy == null || totalEnergy < this.previousTotalEnergy) {
			this.previousTotalEnergy = totalEnergy;
			return 0;
		}

		var delta = (int) (totalEnergy - this.previousTotalEnergy);
		this.previousTotalEnergy = totalEnergy;
		this.currentSession.addChargedWh(delta);
		return delta;
	}
}
