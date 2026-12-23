package io.openems.edge.common.userevent.manager;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.ThreadFactoryBuilder;

import io.openems.common.event.EventEmitter;
import io.openems.common.event.Subscribable;
import io.openems.common.function.Disposable;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.schedule.Schedule;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.common.userevent.schedule.impl.EshScheduleTemplateImpl;

public abstract class UserEventManager<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext>
		implements UserEvents<RUN_CONTEXT, ESH_CONTEXT>, Disposable {

	private final Logger log = LoggerFactory.getLogger(UserEventManager.class);

	protected final Clock clock;
	private final List<UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> eventDefinitions;
	private final AtomicBoolean isScheduleUpdatePending = new AtomicBoolean(true);
	private ExecutorService scheduleUpdateExecutor;

	private final EventEmitter<Schedule<RUN_CONTEXT, ESH_CONTEXT>> onUpdatedSchedule = new EventEmitter<>();
	private final Map<ScheduledUserEvent.Key, Instant> eventCompletions = new ConcurrentHashMap<>();
	private List<StoredUserEvent> storedEvents = List.of();
	private ActiveData active;

	protected UserEventManager(Clock clock,
			List<UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> eventDefinitions) {
		this.clock = clock;
		this.eventDefinitions = eventDefinitions;
		this.scheduleUpdateExecutor = Executors
				.newSingleThreadExecutor(new ThreadFactoryBuilder().setNameFormat(this.getClass().getName()).build());
	}

	/**
	 * Schedules an update of the active schedule.
	 *
	 * @return a future that completes when the schedule update finishes, or
	 *         exceptionally if the update fails
	 */
	public CompletableFuture<Void> updateSchedule() {
		if (this.scheduleUpdateExecutor == null) {
			return CompletableFuture.failedFuture(new IllegalStateException("UserEventManager is disposed"));
		}

		this.isScheduleUpdatePending.set(true);

		var future = new CompletableFuture<Void>();
		this.scheduleUpdateExecutor.execute(() -> {
			if (!this.isScheduleUpdatePending.compareAndSet(true, false)) {
				future.complete(null);
				return;
			}

			try {
				this.executeScheduleUpdate();
				future.complete(null);
			} catch (Throwable t) {
				this.log.error("Error updating schedule", t);
				future.completeExceptionally(t);
			}
		});
		return future;
	}

	@Override
	public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getActiveEvent() {
		var active = this.active;
		return (active != null) ? active.schedule.getActiveEvent() : null;
	}

	@Override
	public Schedule<RUN_CONTEXT, ESH_CONTEXT> getActiveSchedule() {
		var active = this.active;
		return (active != null) ? active.schedule : null;
	}

	public Subscribable<Schedule<RUN_CONTEXT, ESH_CONTEXT>> getOnUpdatedSchedule() {
		return this.onUpdatedSchedule;
	}

	/**
	 * Gets the definitions of the user events supported by this manager.
	 *
	 * @return the configured event definitions
	 */
	public List<UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> getEventDefinitions() {
		return this.eventDefinitions;
	}

	private UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> getEventDefinitionByKey(String key) {
		for (var def : this.eventDefinitions) {
			if (def.getKey().equals(key)) {
				return def;
			}
		}
		return null;
	}

	/**
	 * Replaces the stored user events and waits for the active schedule to be
	 * updated.
	 *
	 * <p>
	 * This method is causing a synchronous update of the schedule, which may take
	 * some time depending on the number of events and the complexity of the
	 * scheduling logic.
	 *
	 * @param storedEvents the events to store
	 */
	public void setStoredEvents(List<StoredUserEvent> storedEvents) {
		this.storedEvents = List.copyOf(storedEvents);
		this.updateSchedule().join();
	}

	/**
	 * Replaces the stored user events using their JSCalendar task representation
	 * and waits for the active schedule to be updated.
	 * 
	 * <p>
	 * This method is causing a synchronous update of the schedule, which may take
	 * some time depending on the number of events and the complexity of the
	 * scheduling logic.
	 *
	 * @param jsCalendarTasks the JSCalendar tasks to convert and store
	 */
	public void setStoredEventsByJsCalendar(
			ImmutableList<JSCalendar.Task<StoredUserEvent.GenericPayload>> jsCalendarTasks) {
		final var mappedEvents = jsCalendarTasks.stream().map(StoredUserEvent::new).toList();
		this.setStoredEvents(mappedEvents);
	}

	@Override
	public void completeEvent(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
		this.eventCompletions.put(event.getKey(), this.clock.instant());
		this.updateSchedule();
	}

	protected void executeScheduleUpdate() {
		var newData = this.buildSchedule(this.buildTimeSpan(), this.buildScheduleContext());
		this.active = newData;
		this.onUpdatedSchedule.emit(newData.schedule);
	}

	private ActiveData buildSchedule(TimeSpan timeSpan, SCHEDULE_CONTEXT scheduleContext) {
		var scheduleBuilder = this.createScheduleBuilder(scheduleContext);
		var previousSchedule = this.getActiveSchedule();
		var schedule = scheduleBuilder.build(timeSpan, previousSchedule);

		return new ActiveData(schedule, scheduleBuilder);
	}

	private ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> createScheduleBuilder(
			SCHEDULE_CONTEXT scheduleContext) {
		final var scheduleBuilder = new ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>(this.clock);

		for (var completedEntry : this.eventCompletions.entrySet()) {
			scheduleBuilder.addCompletedEvent(completedEntry.getKey(), completedEntry.getValue());
		}

		if (scheduleContext == null) {
			// When there is no schedule context yet, return an empty schedule
			return scheduleBuilder;
		}

		for (var storedEvent : this.storedEvents) {
			var eventDef = this.getEventDefinitionByKey(storedEvent.getTask().payload().type());
			if (eventDef == null) {
				this.log.warn("Can't find matching event definition for stored event type: {}",
						storedEvent.getTask().payload().type());
				continue;
			}

			eventDef.schedule(storedEvent, scheduleBuilder, scheduleContext);
		}
		return scheduleBuilder;
	}

	@Override
	public UserEventsEsh<RUN_CONTEXT, ESH_CONTEXT> createEshSnapshot(ESH_CONTEXT eshContext,
			List<ScheduleBuilder.PeriodInfo> periods) {
		final var active = this.active;
		if (active == null) {
			return new UserEventsEsh<>(eshContext, new EshScheduleTemplateImpl<>(periods));
		}

		return new UserEventsEsh<>(eshContext, active.scheduleBuilder.buildEshTemplate(periods, active.schedule));
	}

	/**
	 * Creates a view of the current user events and schedule.
	 *
	 * <p>
	 * The returned view retains the active schedule captured when this method is
	 * called. Event completions are forwarded to this manager.
	 *
	 * @return a snapshot of the current user events
	 */
	public UserEvents<RUN_CONTEXT, ESH_CONTEXT> createSnapshot() {
		final var active = this.active;

		return new UserEvents<>() {
			@Override
			public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getActiveEvent() {
				return active != null ? active.schedule.getActiveEvent() : null;
			}

			@Override
			public Schedule<RUN_CONTEXT, ESH_CONTEXT> getActiveSchedule() {
				return active != null ? active.schedule : null;
			}

			@Override
			public void completeEvent(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
				UserEventManager.this.completeEvent(event);
			}

			@Override
			public UserEventsEsh<RUN_CONTEXT, ESH_CONTEXT> createEshSnapshot(ESH_CONTEXT eshContext,
					List<ScheduleBuilder.PeriodInfo> periods) {
				if (active == null) {
					return new UserEventsEsh<>(eshContext, new EshScheduleTemplateImpl<>(periods));
				}

				return new UserEventsEsh<>(eshContext,
						active.scheduleBuilder.buildEshTemplate(periods, active.schedule));
			}
		};
	}

	@Override
	public void dispose() {
		if (this.scheduleUpdateExecutor != null) {
			this.scheduleUpdateExecutor.shutdownNow();
			this.scheduleUpdateExecutor = null;
		}
	}

	protected abstract SCHEDULE_CONTEXT buildScheduleContext();

	protected abstract TimeSpan buildTimeSpan();

	private class ActiveData {
		private final Schedule<RUN_CONTEXT, ESH_CONTEXT> schedule;
		private final ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> scheduleBuilder;

		public ActiveData(Schedule<RUN_CONTEXT, ESH_CONTEXT> schedule,
				ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> scheduleBuilder) {
			this.schedule = schedule;
			this.scheduleBuilder = scheduleBuilder;
		}
	}

}
