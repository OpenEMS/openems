package io.openems.edge.controller.evse.single;

import static io.openems.common.test.TestUtils.createDummyClock;
import static java.time.temporal.ChronoUnit.MINUTES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.userevent.ScheduledUserEvent;

class ChargeSessionTest {

	@Test
	void addsChargedEnergy() {
		var clock = createDummyClock();
		var session = ChargeSession.create(clock, 1_000);
		assertEquals(1_000, session.getChargedWh());

		session.addChargedWh(250);
		session.addChargedWh(750);

		assertEquals(2_000, session.getChargedWh());
	}

	@Test
	void testCompletedUserEvents() {
		final var firstEvent = new TestEventKey(UUID.randomUUID());
		final var secondEvent = new TestEventKey(UUID.randomUUID());

		var clock = createDummyClock();
		var session = ChargeSession.create(clock);
		session.markUserEventAsCompleted(firstEvent);

		assertTrue(session.isUserEventCompleted(firstEvent));
		assertFalse(session.isUserEventCompleted(secondEvent));

		// Test if returned list instance is independent.
		var completedEvents = session.getCompletedUserEvents();
		completedEvents.remove(firstEvent);
		assertTrue(session.isUserEventCompleted(firstEvent));

		var copy = session.copy();
		copy.markUserEventAsCompleted(secondEvent);

		assertTrue(copy.isUserEventCompleted(firstEvent));
		assertTrue(copy.isUserEventCompleted(secondEvent));
		assertFalse(session.isUserEventCompleted(secondEvent));

		copy.markUserEventAsCompleted(new TestEventKey(UUID.randomUUID()));
		assertEquals(3, copy.getCompletedUserEvents().size());
	}

	@Test
	void testEventsAndStartTime() {
		var clock = createDummyClock();
		var session = ChargeSession.create(clock);

		assertEquals(clock.instant(), session.getStartTime());
		assertEquals(clock.instant(), session.getTimeSinceThisChargeStarted());

		session.addEvent(new ChargeSession.ChargeSessionEvent.ChargePause(clock.instant()));
		assertNull(session.getTimeSinceThisChargeStarted());

		clock.leap(5, MINUTES);
		session.addEvent(new ChargeSession.ChargeSessionEvent.ChargeResume(clock.instant()));
		assertEquals(clock.instant(), session.getTimeSinceThisChargeStarted());
	}

	@Test
	void testEventsOrder() {
		var clock = createDummyClock();
		var session = ChargeSession.create(clock);

		session.addEvent(new ChargeSession.ChargeSessionEvent.ChargePause(clock.instant().plus(5, MINUTES)));
		session.addEvent(new ChargeSession.ChargeSessionEvent.ChargeResume(clock.instant().plus(2, MINUTES)));

		var events = session.getEvents();
		assertEquals(2, events.size());
		assertInstanceOf(ChargeSession.ChargeSessionEvent.ChargeResume.class, events.get(0));
		assertInstanceOf(ChargeSession.ChargeSessionEvent.ChargePause.class, events.get(1));
	}

	private record TestEventKey(UUID storedEventId) implements ScheduledUserEvent.Key {
	}
}
