package io.openems.edge.common.userevent.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonObject;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;

class UserEventManagerTest {

	private static final Instant NOW = Instant.parse("2025-01-01T10:00:00+01:00");
	private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
	private static final LocalDateTime EVENT_START = LocalDateTime.of(2025, 1, 1, 10, 0);
	private static final LocalDateTime EVENT_END = EVENT_START.plusHours(1);

	private static final String EVENT_DEF_KEY = "test";

	private TestEventManager manager;

	@AfterEach
	void disposeManager() {
		if (this.manager != null) {
			this.manager.dispose();
		}
	}

	@Test
	void testEventScheduling() {
		var definition = new TestEventDef();
		this.manager = new TestEventManager(CLOCK, List.of(definition), new TestScheduleContext(CLOCK));

		final var knownEventId = UUID.randomUUID();
		this.manager.setStoredEventsByJsCalendar(ImmutableList.of(//
				buildJsCalendarTask(knownEventId, EVENT_DEF_KEY, EVENT_START, EVENT_END),
				buildJsCalendarTask(UUID.randomUUID(), "unknown", EVENT_START, EVENT_END)));

		assertEquals(List.of(definition), this.manager.getEventDefinitions());
		assertEquals(1, definition.scheduledEvents);
		assertEquals(1, this.manager.getActiveSchedule().getEvents().size());
		assertEquals(knownEventId, this.manager.getActiveEvent().getKey().storedEventId());
		assertSame(this.manager.getActiveEvent(), this.manager.getActiveSchedule().getActiveEvent());

		final var snapshot = this.manager.createSnapshot();

		this.manager.setStoredEvents(List.of());
		assertEquals(0, this.manager.getActiveSchedule().getEvents().size());
		assertEquals(1, snapshot.getActiveSchedule().getEvents().size());
	}

	@Test
	void testEventCompletion() {
		this.manager = new TestEventManager(CLOCK, List.of(new TestEventDef()), new TestScheduleContext(CLOCK));
		this.manager.setStoredEventsByJsCalendar(ImmutableList.of(//
				buildJsCalendarTask(UUID.randomUUID(), EVENT_DEF_KEY, EVENT_START, EVENT_END)));

		final var schedule = this.manager.getActiveSchedule();
		assertNotNull(schedule.getActiveEvent());
		this.manager.completeEvent(schedule.getActiveEvent());
		this.manager.updateSchedule().join();

		assertNull(this.manager.getActiveEvent());
	}

	@Test
	void testCreatesEshSnapshotAndPopulatesContext() {
		final var storedEventUid = UUID.randomUUID();
		this.manager = new TestEventManager(CLOCK, List.of(new TestEventDef()), new TestScheduleContext(CLOCK));
		this.manager.setStoredEventsByJsCalendar(ImmutableList.of(//
				buildJsCalendarTask(storedEventUid, EVENT_DEF_KEY, EVENT_START, EVENT_END)));

		var eshContext = new TestEshContext();
		var periods = List
				.of(new ScheduleBuilder.PeriodInfo(0, TimeSpan.between(NOW, NOW.plus(Duration.ofMinutes(15)))));

		var esh = this.manager.createEshSnapshot(eshContext, periods);

		assertSame(eshContext, esh.getEshContext());
		assertEquals(List.of(storedEventUid), eshContext.calls());
		assertEquals(1, esh.createRun().getEvents().size());
	}

	@Test
	void testUpdateAfterDisposeFails() {
		this.manager = new TestEventManager(CLOCK, List.of(), new TestScheduleContext(CLOCK));
		this.manager.dispose();

		assertThrows(CompletionException.class, () -> this.manager.updateSchedule().join());
	}

	private static JSCalendar.Task<StoredUserEvent.GenericPayload> buildJsCalendarTask(UUID id, String eventDefType,
			LocalDateTime start, LocalDateTime end) {
		return new JSCalendar.Task<>(//
				id, //
				null, //
				start, //
				Duration.between(start, end), //
				ImmutableList.of(), //
				new StoredUserEvent.GenericPayload(eventDefType, new JsonObject()));
	}

	private static class TestEventManager
			extends UserEventManager<TestRunContext, TestEshContext, TestScheduleContext> {
		private final TestScheduleContext scheduleContext;

		TestEventManager(Clock clock,
				List<UserEventDefinition<TestRunContext, TestEshContext, TestScheduleContext>> eventDefinitions,
				TestScheduleContext scheduleContext) {
			super(clock, eventDefinitions);
			this.scheduleContext = scheduleContext;
		}

		@Override
		protected TestScheduleContext buildScheduleContext() {
			return this.scheduleContext;
		}

		@Override
		protected TimeSpan buildTimeSpan() {
			return TimeSpan.between(NOW.minus(Duration.ofMinutes(15)), NOW.plus(Duration.ofHours(2)));
		}
	}

	private static class TestRunContext {
		@SuppressWarnings("unused")
		private int runExecutions = 0;
	}

	private record TestEshContext(List<UUID> calls) {
		TestEshContext() {
			this(new ArrayList<>());
		}
	}

	private static record TestScheduleContext(Clock clock) implements UserEventScheduleContext {
	}

	private static class TestEventDef
			implements UserEventDefinition<TestRunContext, TestEshContext, TestScheduleContext> {
		private int scheduledEvents;

		@Override
		public String getKey() {
			return EVENT_DEF_KEY;
		}

		@Override
		public void schedule(StoredUserEvent stored,
				ScheduleBuilder<TestRunContext, TestEshContext, TestScheduleContext> builder,
				TestScheduleContext scheduleContext) {
			this.scheduledEvents++;
			final var start = stored.getTask().start();
			final var end = stored.getTask().start().plus(stored.getTask().duration());
			builder.scheduleOneTimeEvent(start, end, ScheduleBuilder.EventFactory.of(this, 0,
					data -> new TestEvent(new TestEventKey(stored.getTask().uid(), data.start(), data.end()))));
		}
	}

	private static record TestEventKey(UUID storedEventId, ZonedDateTime start, ZonedDateTime end)
			implements ScheduledUserEvent.Key {
	}

	private static class TestEvent implements ScheduledUserEvent<TestRunContext, TestEshContext> {
		private final TestEventKey key;

		TestEvent(TestEventKey key) {
			this.key = key;
		}

		@Override
		public TestEventKey getKey() {
			return this.key;
		}

		@Override
		public boolean isExecutionPossible(TestRunContext testRunContext) {
			return true;
		}

		@Override
		public void run(TestRunContext context, ScheduleEditor scheduleEditor) {
			context.runExecutions++;
		}

		@Override
		public void buildEshDetails(TestEshContext context) {
			context.calls().add(this.key.storedEventId);
		}
	}
}
