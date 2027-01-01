package io.openems.edge.controller.ess.single.userevent;

import static io.openems.common.test.TestUtils.createDummyClock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.ess.controller.api.EssMode;

class EssUserEventManagerTest {

	@Test
	void shouldValidateAndSerializeManualOneShotPayload() {
		assertThrows(NullPointerException.class, () -> new EssManualOneShotPayload(null, 2000, 80));
		assertThrows(IllegalArgumentException.class,
				() -> new EssManualOneShotPayload(EssOneShotDirection.CHARGE, 0, 80));
		assertThrows(IllegalArgumentException.class,
				() -> new EssManualOneShotPayload(EssOneShotDirection.CHARGE, -500, 80));
		assertThrows(IllegalArgumentException.class,
				() -> new EssManualOneShotPayload(EssOneShotDirection.DISCHARGE, 2000, -1));
		assertThrows(IllegalArgumentException.class,
				() -> new EssManualOneShotPayload(EssOneShotDirection.DISCHARGE, 2000, 101));

		final var payload = new EssManualOneShotPayload(EssOneShotDirection.CHARGE, 3500, 85);
		final var serialized = EssManualOneShotPayload.serializer().serialize(payload).getAsJsonObject();
		assertEquals(EssManualOneShotPayload.KEY, serialized.get("class").getAsString());
		assertEquals(payload, EssManualOneShotPayload.serializer().deserialize(serialized));
	}

	@Test
	void shouldValidateAndSerializeSmartOneShotPayload() {
		assertThrows(IllegalArgumentException.class,
				() -> new EssSmartOneShotPayload(EssOneShotDirection.DISCHARGE, 20));
		assertThrows(IllegalArgumentException.class, () -> new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, -1));
		assertThrows(IllegalArgumentException.class, () -> new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, 101));

		final var payload = new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, 90);
		final var serialized = EssSmartOneShotPayload.serializer().serialize(payload).getAsJsonObject();
		assertEquals(EssSmartOneShotPayload.KEY, serialized.get("class").getAsString());
		assertEquals(payload, EssSmartOneShotPayload.serializer().deserialize(serialized));
	}

	@Test
	void shouldScheduleSmartOneShotAndPopulateEshContextWithoutOverridingMode() {
		final var clock = createDummyClock();
		final var manager = new EssUserEventManager(clock);
		try {
			final var startTime = ZonedDateTime.now(clock);
			final var start = startTime.toInstant();
			final var payload = new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, 85);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(UUID.randomUUID()) //
					.setStart(startTime.toLocalDateTime()) //
					.setDuration(Duration.ofHours(3)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssSmartOneShotPayload.KEY, payload,
							EssSmartOneShotPayload.serializer())) //
					.build();

			manager.setStoredEventsByJsCalendar(ImmutableList.of(task));

			final var activeEvent = manager.getActiveEvent();
			assertNotNull(activeEvent);

			// SmartOneShot does not override mode at runtime
			final var runCtx = new EssUserEventRunContext(40, true, true);
			assertTrue(activeEvent.isExecutionPossible(runCtx));
			activeEvent.run(runCtx, () -> manager.completeEvent(activeEvent));
			assertNull(runCtx.getMode());
			assertNull(runCtx.getPowerW());

			// ESH snapshot includes the smart one-shot event
			final var periods = List.of(//
					new ScheduleBuilder.PeriodInfo(0, TimeSpan.between(start, start.plus(Duration.ofMinutes(15)))));
			final var snapshot = manager.createEshSnapshot(periods);
			assertEquals(1, snapshot.getBaseEventInstances().size());
			assertTrue(snapshot.getBaseEventInstances().getFirst() instanceof EssSmartOneShotEvent);
		} finally {
			manager.dispose();
		}
	}

	@Test
	void shouldRunForceChargeAndCompleteWhenTargetSocReached() {
		final var clock = createDummyClock();
		final var completedIds = new ArrayList<UUID>();
		final var manager = new EssUserEventManager(clock);
		try {
			final var taskUid = UUID.randomUUID();
			final var payload = new EssManualOneShotPayload(EssOneShotDirection.CHARGE, 3000, 80);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(taskUid) //
					.setStart(ZonedDateTime.now(clock).toLocalDateTime()) //
					.setDuration(Duration.ofHours(2)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssManualOneShotPayload.KEY, payload,
							EssManualOneShotPayload.serializer())) //
					.build();

			manager.setStoredEventsByJsCalendar(ImmutableList.of(task));

			final var activeEvent = manager.getActiveEvent();
			assertNotNull(activeEvent);

			// Below target SoC with grid charge allowed -> emits FORCE_CHARGE action
			final var activeCtx = new EssUserEventRunContext(50, true, false);
			assertTrue(activeEvent.isExecutionPossible(activeCtx));
			activeEvent.run(activeCtx, () -> {
				manager.completeEvent(activeEvent);
				completedIds.add(activeEvent.getKey().storedEventId());
			});
			assertEquals(EssMode.FORCE_CHARGE, activeCtx.getMode());
			assertEquals(3000, activeCtx.getPowerW());
			assertTrue(completedIds.isEmpty());

			// Target SoC reached -> completes event and notifies callback
			final var doneCtx = new EssUserEventRunContext(80, true, false);
			assertTrue(activeEvent.isExecutionPossible(doneCtx));
			activeEvent.run(doneCtx, () -> {
				manager.completeEvent(activeEvent);
				completedIds.add(activeEvent.getKey().storedEventId());
			});
			assertNull(doneCtx.getMode());
			assertEquals(List.of(taskUid), completedIds);

			// After completion update, event is no longer active
			manager.updateSchedule().join();
			assertNull(manager.getActiveEvent());
		} finally {
			manager.dispose();
		}
	}

	@Test
	void shouldCompleteManualOneShotWhenGridPermissionDisabled() {
		final var clock = createDummyClock();
		final var completedIds = new ArrayList<UUID>();
		final var manager = new EssUserEventManager(clock);
		try {
			final var taskUid = UUID.randomUUID();
			final var payload = new EssManualOneShotPayload(EssOneShotDirection.CHARGE, 3000, 80);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(taskUid) //
					.setStart(ZonedDateTime.now(clock).toLocalDateTime()) //
					.setDuration(Duration.ofHours(2)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssManualOneShotPayload.KEY, payload,
							EssManualOneShotPayload.serializer())) //
					.build();

			manager.setStoredEventsByJsCalendar(ImmutableList.of(task));

			final var activeEvent = manager.getActiveEvent();
			assertNotNull(activeEvent);

			final var blockedCtx = new EssUserEventRunContext(50, false, true);
			assertTrue(activeEvent.isExecutionPossible(blockedCtx));
			activeEvent.run(blockedCtx, () -> {
				manager.completeEvent(activeEvent);
				completedIds.add(activeEvent.getKey().storedEventId());
			});
			assertNull(blockedCtx.getMode());
			assertEquals(List.of(taskUid), completedIds);

			manager.updateSchedule().join();
			assertNull(manager.getActiveEvent());
		} finally {
			manager.dispose();
		}
	}

	@Test
	void shouldCompleteSmartOneShotWhenGridPermissionDisabled() {
		final var clock = createDummyClock();
		final var completedIds = new ArrayList<UUID>();
		final var manager = new EssUserEventManager(clock);
		try {
			final var taskUid = UUID.randomUUID();
			final var payload = new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, 85);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(taskUid) //
					.setStart(ZonedDateTime.now(clock).toLocalDateTime()) //
					.setDuration(Duration.ofHours(2)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssSmartOneShotPayload.KEY, payload,
							EssSmartOneShotPayload.serializer())) //
					.build();

			manager.setStoredEventsByJsCalendar(ImmutableList.of(task));

			final var activeEvent = manager.getActiveEvent();
			assertNotNull(activeEvent);

			final var blockedCtx = new EssUserEventRunContext(50, false, true);
			assertTrue(activeEvent.isExecutionPossible(blockedCtx));
			activeEvent.run(blockedCtx, () -> {
				manager.completeEvent(activeEvent);
				completedIds.add(activeEvent.getKey().storedEventId());
			});
			assertEquals(List.of(taskUid), completedIds);

			manager.updateSchedule().join();
			assertNull(manager.getActiveEvent());
		} finally {
			manager.dispose();
		}
	}

	@Test
	void shouldIsolateCompletionStateAcrossEshRuns() {
		final var clock = createDummyClock();
		final var manager = new EssUserEventManager(clock);
		try {
			final var start = ZonedDateTime.now(clock).toInstant();
			final var payload = new EssManualOneShotPayload(EssOneShotDirection.DISCHARGE, 2500, 30);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(UUID.randomUUID()) //
					.setStart(ZonedDateTime.now(clock).toLocalDateTime()) //
					.setDuration(Duration.ofHours(1)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssManualOneShotPayload.KEY, payload,
							EssManualOneShotPayload.serializer())) //
					.build();

			manager.setStoredEventsByJsCalendar(ImmutableList.of(task));

			final var periods = List.of(//
					new ScheduleBuilder.PeriodInfo(0, TimeSpan.between(start, start.plus(Duration.ofMinutes(15)))), //
					new ScheduleBuilder.PeriodInfo(1,
							TimeSpan.between(start.plus(Duration.ofMinutes(15)), start.plus(Duration.ofMinutes(30)))));
			final var snapshot = manager.createEshSnapshot(periods);

			final var run1 = snapshot.createRun();
			final var run2 = snapshot.createRun();

			final var eventInRun1 = run1.getEventByPeriod(0);
			assertNotNull(eventInRun1);
			run1.markEventAsCompleted(0, eventInRun1);
			assertNull(run1.getEventByPeriod(0));
			assertNull(run1.getEventByPeriod(1));

			// Second run still sees the uncompleted event in both periods
			assertNotNull(run2.getEventByPeriod(0));
			assertNotNull(run2.getEventByPeriod(1));
		} finally {
			manager.dispose();
		}
	}
}
