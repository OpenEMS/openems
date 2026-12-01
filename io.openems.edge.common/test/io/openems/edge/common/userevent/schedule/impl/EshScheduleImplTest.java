package io.openems.edge.common.userevent.schedule.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.common.types.IndexRange;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;

class EshScheduleImplTest {

	private static final ZoneOffset ZONE = ZoneOffset.UTC;
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2025-01-01T10:00:00Z"), ZONE);
	private static final LocalDateTime START = LocalDateTime.of(2025, 1, 1, 10, 0);
	private static final TestDefinition DEFINITION = new TestDefinition();

	@Test
	void testBuilderTemplateCreatesIndependentScheduleAndCopiesState() {
		var shortKey = new TestKey(UUID.randomUUID());
		var spanningKey = new TestKey(UUID.randomUUID());
		final var periods = periods();
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusMinutes(15), factory(shortKey, 10));
		builder.scheduleOneTimeEvent(START, START.plusMinutes(45), factory(spanningKey, 5));
		var liveSchedule = builder.build(TimeSpan.between(START.toInstant(ZONE), START.plusMinutes(45).toInstant(ZONE)),
				null);
		((TestEvent) liveSchedule.getEventByKey(spanningKey)).state = 42;

		var template = (EshScheduleTemplateImpl<Void, Void>) builder.buildEshTemplate(periods, liveSchedule);
		var schedule = template.createSchedule();
		var baseSpanningEvent = getEventByKey(template.getBaseEventInstances(), spanningKey);
		var runSpanningEvent = getEventByKey(schedule.getEvents(), spanningKey);

		assertSame(periods, template.getPeriodInfos());
		assertEquals(2, template.getBaseEventInstances().size());
		assertNotSame(baseSpanningEvent, runSpanningEvent);
		assertEquals(42, baseSpanningEvent.state);
		assertEquals(42, runSpanningEvent.state);
		assertSame(getEventByKey(schedule.getEvents(), shortKey), schedule.getEventByPeriod(0));
		assertSame(runSpanningEvent, schedule.getEventByPeriod(new IndexRange(0, 2)));
	}

	@Test
	void testCompletionSkipsEventFromMarkedPeriodAndFallsBack() {
		var shortKey = new TestKey(UUID.randomUUID());
		var spanningKey = new TestKey(UUID.randomUUID());
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusMinutes(15), factory(shortKey, 10));
		builder.scheduleOneTimeEvent(START, START.plusMinutes(45), factory(spanningKey, 5));
		var schedule = builder.buildEshTemplate(periods(), null).createSchedule();
		var shortEvent = getEventByKey(schedule.getEvents(), shortKey);
		var spanningEvent = getEventByKey(schedule.getEvents(), spanningKey);

		schedule.markEventAsCompleted(0, shortEvent);

		assertTrue(schedule.isEventCompleted(0, shortEvent));
		assertFalse(schedule.isEventCompleted(0, spanningEvent));
		assertSame(spanningEvent, schedule.getEventByPeriod(0));
		assertSame(spanningEvent, schedule.getEventByPeriod(1));

		schedule.markEventAsCompleted(2, spanningEvent);
		assertFalse(schedule.isEventCompleted(1, spanningEvent));
		assertTrue(schedule.isEventCompleted(2, spanningEvent));
		assertNull(schedule.getEventByPeriod(2));
	}

	@Test
	void testEarliestCompletionWinsAndUnknownEventsAreIgnored() {
		var key = new TestKey(UUID.randomUUID());
		var builder = new ScheduleBuilder<Void, Void, TestContext>(CLOCK);
		builder.scheduleOneTimeEvent(START, START.plusMinutes(45), factory(key, 0));
		var schedule = builder.buildEshTemplate(periods(), null).createSchedule();
		var event = getEventByKey(schedule.getEvents(), key);
		var unknownEvent = new TestEvent(new TestKey(UUID.randomUUID()));

		schedule.markEventAsCompleted(2, event);
		schedule.markEventAsCompleted(1, event);
		schedule.markEventAsCompleted(0, unknownEvent);

		assertTrue(schedule.isEventCompleted(1, event));
		assertFalse(schedule.isEventCompleted(0, event));
		assertFalse(schedule.isEventCompleted(0, unknownEvent));
		assertSame(event, schedule.getEventByPeriod(0));
		assertThrows(IndexOutOfBoundsException.class, () -> schedule.getEventByPeriod(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> schedule.getEventByPeriod(3));
	}

	private static List<ScheduleBuilder.PeriodInfo> periods() {
		return List.of(//
				period(0, 0), //
				period(1, 15), //
				period(2, 30));
	}

	private static ScheduleBuilder.PeriodInfo period(int index, int startMinutes) {
		var start = START.plusMinutes(startMinutes).toInstant(ZONE);
		return new ScheduleBuilder.PeriodInfo(index, TimeSpan.startAt(start, Duration.ofMinutes(15)));
	}

	private static ScheduleBuilder.EventFactory<Void, Void, TestContext> factory(TestKey key, int priority) {
		return ScheduleBuilder.EventFactory.of(DEFINITION, priority, data -> new TestEvent(key));
	}

	private static TestEvent getEventByKey(List<ScheduledUserEvent<Void, Void>> events, TestKey key) {
		return (TestEvent) events.stream() //
				.filter(event -> event.getKey().equals(key)) //
				.findFirst() //
				.orElseThrow();
	}

	private static record TestKey(UUID storedEventId) implements ScheduledUserEvent.Key {
	}

	private static class TestEvent implements ScheduledUserEvent<Void, Void> {
		private final TestKey key;
		private int state;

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
