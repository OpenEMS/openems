package io.openems.edge.controller.evse.single;

import static io.openems.common.test.TestUtils.createDummyClock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.time.Clock;

import org.junit.jupiter.api.Test;

class ChargeSessionManagerTest {

	final Clock clock = createDummyClock();

	@Test
	void addsOnlyEnergySincePreviousReading() {
		final var manager = new ChargeSessionManager(this.clock);

		assertEquals(0, manager.increaseChargedWh(true, 1_000L));
		assertEquals(250, manager.increaseChargedWh(true, 1_250L));
		assertEquals(150, manager.increaseChargedWh(true, 1_400L));
		assertEquals(400, manager.getCurrentSession().getChargedWh());
	}

	@Test
	void doesNotAddEnergyWhileChargePointIsNotReady() {
		final var manager = new ChargeSessionManager(this.clock);

		assertEquals(0, manager.increaseChargedWh(true, 1_000L));
		assertEquals(0, manager.increaseChargedWh(false, 1_200L));
		assertEquals(300, manager.increaseChargedWh(true, 1_500L));
		assertEquals(300, manager.getCurrentSession().getChargedWh());
	}

	@Test
	void handlesMissingAndResetEnergyReadings() {
		final var manager = new ChargeSessionManager(this.clock);

		assertEquals(0, manager.increaseChargedWh(true, 1_000L));
		assertEquals(0, manager.increaseChargedWh(true, null));
		assertEquals(100, manager.increaseChargedWh(true, 1_100L));
		assertEquals(0, manager.increaseChargedWh(true, 100L));
		assertEquals(50, manager.increaseChargedWh(true, 150L));
		assertEquals(150, manager.getCurrentSession().getChargedWh());
	}

	@Test
	void startsFreshSession() {
		final var manager = new ChargeSessionManager(this.clock);
		final var firstSession = manager.getCurrentSession();
		manager.increaseChargedWh(true, 1_000L);
		manager.increaseChargedWh(true, 1_250L);

		manager.startNewSession();

		assertNotSame(firstSession, manager.getCurrentSession());
		assertEquals(0, manager.getCurrentSession().getChargedWh());
	}
}
