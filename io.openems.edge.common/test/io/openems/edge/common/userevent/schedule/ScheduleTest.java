package io.openems.edge.common.userevent.schedule;

import static io.openems.common.jscalendar.JSCalendar.RecurrenceFrequency.DAILY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;

class ScheduleTest {

	private static final ZoneOffset ZONE = ZoneOffset.UTC;
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2025-01-01T10:00:00Z"), ZONE);
	private static final LocalDateTime START = LocalDateTime.of(2025, 1, 1, 10, 0);
	private static final TestDefinition DEFINITION = new TestDefinition();

	@Test
	void testBuildUsesPriorityAndExposesScheduleData() {
		final var lowPriority = new TestEvent();
		final var highPriority = new TestEvent();

		var timeSpan = TimeSpan.between(START.toInstant(ZONE), START.plusHours(2).toInstant(ZONE));
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusHours(1), factory(1, () -> lowPriority));
		builder.scheduleOneTimeEvent(START.plusMinutes(30), START.plusMinutes(90), factory(10, () -> highPriority));

		var schedule = builder.build(timeSpan, null);

		assertEquals(timeSpan, schedule.getTimeSpan());
		assertEquals(2, schedule.getEvents().size());
		assertSame(lowPriority, schedule.getEventAtTime(START.toInstant(ZONE)));
		assertSame(highPriority, schedule.getEventAtTime(START.plusMinutes(45).toInstant(ZONE)));
		assertNull(schedule.getEventAtTime(START.plusMinutes(90).toInstant(ZONE)));
		assertSame(highPriority, schedule.getEventByKey(highPriority.getKey()));
		assertSame(lowPriority, schedule.getActiveEvent());
		assertEquals(List.of(START.atZone(ZONE), START.plusMinutes(30).atZone(ZONE)),
				schedule.getEventsByTimeRange().stream().map(Schedule.EventTimeRange::startDate).toList());
	}

	@Test
	void testBuildCopiesStateAndStopsAtCompletion() {
		final var key = new TestKey(UUID.randomUUID());
		var firstBuilder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		firstBuilder.scheduleOneTimeEvent(START, START.plusHours(2), factory(0, () -> new TestEvent(key)));
		var previous = firstBuilder.build(TimeSpan.between(START.toInstant(ZONE), START.plusHours(2).toInstant(ZONE)),
				null);
		((TestEvent) previous.getEventByKey(key)).state = 42;

		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusHours(2), factory(0, () -> new TestEvent(key)));
		builder.addCompletedEvent(key, START.plusMinutes(30).toInstant(ZONE));
		var schedule = builder.build(TimeSpan.between(START.toInstant(ZONE), START.plusHours(2).toInstant(ZONE)),
				previous);

		assertEquals(42, ((TestEvent) schedule.getEventByKey(key)).state);
		assertSame(schedule.getEventByKey(key), schedule.getEventAtTime(START.plusMinutes(15).toInstant(ZONE)));
		assertNull(schedule.getEventAtTime(START.plusMinutes(30).toInstant(ZONE)));
	}

	@Test
	void testCompletedBeforeStartRemovesEvent() {
		final var key = new TestKey(UUID.randomUUID());
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusHours(1), factory(0, () -> new TestEvent(key)));
		builder.addCompletedEvent(key, START.minusMinutes(1).toInstant(ZONE));

		var schedule = builder.build(TimeSpan.between(START.toInstant(ZONE), START.plusHours(2).toInstant(ZONE)), null);

		assertTrue(schedule.getEvents().isEmpty());
		assertNull(schedule.getEventByKey(key));
	}

	@Test
	void testBuildRepeatingEvent() {
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleRepeatingEvent(START.toLocalTime(), START.toLocalTime().plusHours(1),
				new JSCalendar.RecurrenceRule[] { JSCalendar.RecurrenceRule.create() //
						.setFrequency(DAILY) //
						.build() },
				factory(0, () -> new TestEvent()));

		final var nextDayStart = START.plusDays(1);
		var schedule = builder.build(TimeSpan.between(START.toInstant(ZONE), nextDayStart.plusHours(2).toInstant(ZONE)),
				null);

		assertEquals(List.of(START.atZone(ZONE), nextDayStart.atZone(ZONE)),
				schedule.getEventsByTimeRange().stream().map(Schedule.EventTimeRange::startDate).toList());

		assertNotNull(schedule.getEventAtTime(START.toInstant(ZONE)), "Event should be scheduled at first day");
		assertNull(schedule.getEventAtTime(START.plusHours(2).toInstant(ZONE)),
				"Event is only scheduled for 1 hour, so it should not be present after that");
		assertNotSame(schedule.getEventAtTime(START.toInstant(ZONE)),
				schedule.getEventAtTime(nextDayStart.toInstant(ZONE)),
				"Event instances for different days should be different objects");
		assertNotNull(schedule.getEventAtTime(nextDayStart.toInstant(ZONE)), "Event should be scheduled at second day");
		assertNull(schedule.getEventAtTime(nextDayStart.plusHours(2).toInstant(ZONE)),
				"Event is only scheduled for 1 hour, so it should not be present after that on second day");
	}

	private static ScheduleBuilder.EventFactory<Void, Void, TestContext> factory(int priority,
			java.util.function.Supplier<TestEvent> eventSupplier) {
		return ScheduleBuilder.EventFactory.of(DEFINITION, priority, data -> eventSupplier.get());
	}

	private static record TestKey(UUID storedEventId) implements ScheduledUserEvent.Key {
	}

	private static class TestEvent implements ScheduledUserEvent<Void, Void> {
		private final TestKey key;
		private int state;

		TestEvent() {
			this(new TestKey(UUID.randomUUID()));
		}

		TestEvent(TestKey key) {
			this.key = key;
		}

		@Override
		public TestKey getKey() {
			return this.key;
		}

		@Override
		public boolean isExecutionPossible(Void unused) {
			return true;
		}

		@Override
		public void run(Void context, ScheduleEditor scheduleEditor) {
		}

		@Override
		public void buildEshDetails(Void context) {
		}

		@Override
		public void applyStateFromExistingEvent(ScheduledUserEvent<Void, Void> existingEvent) {
			this.state = ((TestEvent) existingEvent).state;
		}
	}

	private static class TestDefinition implements UserEventDefinition<Void, Void, TestContext> {
		@Override
		public String getKey() {
			return "test";
		}

		@Override
		public void schedule(StoredUserEvent stored, ScheduleBuilder<Void, Void, TestContext> builder,
				TestContext scheduleContext) {
		}
	}

	private static record TestContext(Clock clock) implements UserEventScheduleContext {
	}
}
