package io.openems.edge.common.userevent.schedule;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Streams;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.timedata.DurationUnit;
import io.openems.common.types.IntArrayBuilder;
import io.openems.common.utils.DateUtils;
import io.openems.common.utils.TimeRangeValues;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.schedule.impl.EshScheduleTemplateImpl;

public class ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext> {

	private final Clock clock;
	private final Map<ScheduledUserEvent.Key, Instant> eventCompletions = new HashMap<>();
	private final List<PlannedEvent<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> oneTimeEvents = new ArrayList<>();
	private JSCalendar.Tasks<JSCalendarEventPayload<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> calendarTasks;

	public ScheduleBuilder(Clock clock) {
		this.clock = clock;
		this.calendarTasks = JSCalendar.Tasks.empty(clock);
	}

	/**
	 * Records the completion time of a scheduled event.
	 *
	 * @param eventKey       the key identifying the event
	 * @param completionTime the time at which the event was completed
	 */
	public void addCompletedEvent(ScheduledUserEvent.Key eventKey, Instant completionTime) {
		this.eventCompletions.put(eventKey, completionTime);
	}

	/**
	 * Schedules an event to repeat according to the given recurrence rules.
	 *
	 * @param start           the local start time of each occurrence
	 * @param end             the local end time of each occurrence
	 * @param recurrenceRules the recurrence rules for the event
	 * @param eventFactory    the factory used to create each event
	 */
	public void scheduleRepeatingEvent(LocalTime start, LocalTime end, JSCalendar.RecurrenceRule[] recurrenceRules,
			EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> eventFactory) {
		this.addCalendarTask(new JSCalendar.Task<>(UUID.randomUUID(), null, this.getTodayWithTime(start),
				Duration.between(start, end), ImmutableList.copyOf(recurrenceRules),
				new JSCalendarEventPayload.Event<>(eventFactory)));
	}

	/**
	 * Schedules an event for the given local start and end times.
	 *
	 * @param start        the local start date and time
	 * @param end          the local end date and time
	 * @param eventFactory the factory used to create the event
	 */
	public void scheduleOneTimeEvent(LocalDateTime start, LocalDateTime end,
			EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> eventFactory) {
		this.oneTimeEvents.add(new PlannedEvent<>(start.atZone(this.clock.getZone()), end.atZone(this.clock.getZone()),
				new JSCalendarEventPayload.Event<>(eventFactory)));
	}

	protected List<PlannedEvent<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> buildPlannedEvents(TimeSpan timeSpan) {
		final var jsCalendarTasks = Streams.stream(//
				this.calendarTasks
						.getOneTasksBetween(timeSpan.getStartInclusive().atZone(this.clock.getZone()),
								timeSpan.getEndExclusive().atZone(this.clock.getZone())) //
						.iterator()//
		).map(t -> new PlannedEvent<>(t.start(), t.end(), t.payload()));

		final var oneTimeTasks = this.oneTimeEvents.stream().filter(t -> t.timeSpan().overlapsWith(timeSpan));

		return Streams.concat(jsCalendarTasks, oneTimeTasks) //
				.sorted(Comparator.comparingInt((PlannedEvent<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> e) -> e
						.payload().eventFactory().getEventPriority()).reversed())
				.toList();
	}

	/**
	 * Builds a schedule for the requested time span.
	 *
	 * <p>
	 * Events completed before their planned start are omitted, and events present
	 * in the previous schedule retain their state.
	 *
	 * @param timeSpan         the time span covered by the schedule
	 * @param previousSchedule the schedule whose matching event states should be
	 *                         reused, or {@code null} if there is no previous
	 *                         schedule
	 * @return the schedule for the requested time span
	 */
	public Schedule<RUN_CONTEXT, ESH_CONTEXT> build(TimeSpan timeSpan,
			Schedule<RUN_CONTEXT, ESH_CONTEXT> previousSchedule) {
		final var duration = DurationUnit.ofMinutes(15);
		final var valuesBuilder = TimeRangeValues.<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>>builder(timeSpan,
				duration, ScheduledUserEvent.class);

		final var plannedEvents = this.buildPlannedEvents(timeSpan);
		final var createdEvents = new HashMap<ScheduledUserEvent.Key, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>>();
		final var eventsByTimeRange = new EventTimeRangeBuilder<RUN_CONTEXT, ESH_CONTEXT>(this.clock);

		for (var task : plannedEvents) {
			final var event = task.payload().eventFactory().createEvent(new EventFactoryData(task.start(), task.end()));
			final var completedDate = this.eventCompletions.get(event.getKey());
			if (completedDate != null && completedDate.isBefore(task.start().toInstant())) {
				// Event has been completed before the start of this period -> Skip
				continue;
			}

			if (previousSchedule != null) {
				var previousEvent = previousSchedule.getEventByKey(event.getKey());
				if (previousEvent != null) {
					event.applyStateFromExistingEvent(previousEvent);
				}
			}

			createdEvents.put(event.getKey(), event);

			final var end = DateUtils.min(task.end().toInstant(), timeSpan.getEndExclusive(), completedDate);
			final var start = DateUtils.max(task.start().toInstant(), timeSpan.getStartInclusive());
			for (var time = start; time.isBefore(end); time = time.plus(duration.getDuration())) {
				if (valuesBuilder.getByTime(time) == null) {
					valuesBuilder.setByTime(time, event);
				}
			}
		}

		for (var time = timeSpan.getStartInclusive(); time
				.isBefore(timeSpan.getEndExclusive()); time = time.plus(duration.getDuration())) {
			eventsByTimeRange.trackEvent(time, valuesBuilder.getByTime(time));
		}

		return new Schedule<>(timeSpan, valuesBuilder.build(), createdEvents, eventsByTimeRange.build(), this.clock);
	}

	/**
	 * Builds an ESH schedule template for the given periods.
	 *
	 * <p>
	 * Events recorded as completed are excluded. When a live schedule contains the
	 * same event, its state is copied to the event instance in the template.
	 *
	 * @param periods      the periods to include in the template
	 * @param liveSchedule the current schedule whose event states should be reused,
	 *                     or {@code null} if there is no live schedule
	 * @return the schedule template for the given periods
	 */
	public EshScheduleTemplate<RUN_CONTEXT, ESH_CONTEXT> buildEshTemplate(List<PeriodInfo> periods,
			Schedule<RUN_CONTEXT, ESH_CONTEXT> liveSchedule) {
		final var timeSpan = TimeSpan.rangeByTimeSpans(periods.stream().map(PeriodInfo::timeSpan).toList());
		final var plannedEvents = this.buildPlannedEvents(timeSpan);

		final var eshScheduleTemplate = new EshScheduleTemplateImpl<RUN_CONTEXT, ESH_CONTEXT>(periods);
		final var createdEvents = new ArrayList<EshEventDetails<RUN_CONTEXT, ESH_CONTEXT>>();

		for (var task : plannedEvents) {
			final var eventFactoryData = new EventFactoryData(task.start(), task.end());
			ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> baseEventInstance = task.payload().eventFactory()
					.createEvent(eventFactoryData);

			if (this.eventCompletions.containsKey(baseEventInstance.getKey())) {
				// Event has been completed - skip it in esh schedule
				continue;
			}

			if (liveSchedule != null) {
				var liveEvent = liveSchedule.getEventByKey(baseEventInstance.getKey());
				if (liveEvent != null) {
					baseEventInstance.applyStateFromExistingEvent(liveEvent);
				}
			}

			final int index = eshScheduleTemplate.addEventInstance(baseEventInstance, task.payload().eventFactory(),
					eventFactoryData);
			createdEvents.add(new EshEventDetails<>(baseEventInstance, task.timeSpan(), index));
		}

		final var eventsArrayBuilder = new IntArrayBuilder(createdEvents.size());
		for (var period : periods) {
			for (var event : createdEvents) {
				if (event.timeSpan().overlapsWith(period.timeSpan)) {
					eventsArrayBuilder.add(event.index);
				}
			}

			if (!eventsArrayBuilder.isEmpty()) {
				eshScheduleTemplate.setEventsInPeriod(period.index, eventsArrayBuilder.toArray());
				eventsArrayBuilder.clear();
			}
		}

		return eshScheduleTemplate;
	}

	private void addCalendarTask(
			JSCalendar.Task<JSCalendarEventPayload<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>> task) {
		this.calendarTasks = this.calendarTasks.withAddedTask(task);
	}

	private LocalDateTime getTodayWithTime(LocalTime time) {
		var today = LocalDate.now(this.clock);
		return today.atTime(time);
	}

	private record EshEventDetails<RUN_CONTEXT, ESH_CONTEXT>(
			ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> baseEventInstance, TimeSpan timeSpan, int index) {
	}

	private static record PlannedEvent<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext>(
			ZonedDateTime start, ZonedDateTime end,
			JSCalendarEventPayload<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> payload) {

		private TimeSpan timeSpan() {
			return TimeSpan.between(this.start.toInstant(), this.end.toInstant());
		}

	}

	public static interface EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext> {

		/**
		 * Returns the definition of events created by this factory.
		 *
		 * @return the event definition
		 */
		UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> getEventDefinition();

		/**
		 * Returns the priority used to order events created by this factory.
		 *
		 * @return the event priority
		 */
		int getEventPriority();

		/**
		 * Creates an event for the supplied start and end times.
		 *
		 * @param data the event start and end times
		 * @return the created event
		 */
		ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> createEvent(EventFactoryData data);

		/**
		 * Creates an event factory from an event definition, priority, and supplier.
		 *
		 * @param userEventDefinition the definition of events created by the factory
		 * @param eventPriority       the priority used to order the events. Higher
		 *                            values indicate higher priority.
		 * @param eventSupplier       the function that creates an event from its timing
		 *                            data
		 * @param <RUN_CONTEXT>       the type of the run context associated with the
		 *                            event
		 * @param <ESH_CONTEXT>       the type of the ESH context associated with the
		 *                            event
		 * @param <SCHEDULE_CONTEXT>  the type of the schedule context associated with
		 *                            the event
		 * @return the configured event factory
		 */
		public static <RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext> EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> of(//
				UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> userEventDefinition, //
				int eventPriority, //
				Function<EventFactoryData, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> eventSupplier) {
			return new DefaultEventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT>(userEventDefinition,
					eventPriority, eventSupplier);
		}
	}

	public record PeriodInfo(int index, TimeSpan timeSpan) {
	}

	public record EventFactoryData(ZonedDateTime start, ZonedDateTime end) {
	}

	public static class DefaultEventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext>
			implements EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> {
		private final UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> userEventDefinition;
		private final int eventPriority;
		private Function<EventFactoryData, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> eventSupplier;

		private DefaultEventFactory(UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> userEventDefinition,
				int eventPriority,
				Function<EventFactoryData, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> eventSupplier) {
			this.userEventDefinition = userEventDefinition;
			this.eventPriority = eventPriority;
			this.eventSupplier = eventSupplier;
		}

		@Override
		public UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> getEventDefinition() {
			return this.userEventDefinition;
		}

		@Override
		public int getEventPriority() {
			return this.eventPriority;
		}

		@Override
		public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> createEvent(EventFactoryData data) {
			return this.eventSupplier.apply(data);
		}
	}

	// CHECKSTYLE:OFF
	public sealed interface JSCalendarEventPayload<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext> {
		EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> eventFactory();
		// CHECKSTYLE:ON

		record Event<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext>(
				EventFactory<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> eventFactory)
				implements JSCalendarEventPayload<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> {
		}
	}

	private static class EventTimeRangeBuilder<RUN_CONTEXT, ESH_CONTEXT> {
		private final Clock clock;
		private final ImmutableList.Builder<Schedule.EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>> result = ImmutableList
				.builder();

		private ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> currentEvent;
		private Instant currentStartDate;
		private Instant lastTrackedTime;

		public EventTimeRangeBuilder(Clock clock) {
			this.clock = clock;
		}

		public void trackEvent(Instant time, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
			this.lastTrackedTime = time;

			if (this.currentEvent == event) {
				return;
			}

			this.addCurrentEvent();
			this.currentEvent = event;
			this.currentStartDate = time;
		}

		private void addCurrentEvent() {
			if (this.currentEvent == null) {
				return;
			}

			this.result.add(new Schedule.EventTimeRange<>(this.currentEvent, //
					ZonedDateTime.ofInstant(this.currentStartDate, this.clock.getZone()), //
					ZonedDateTime.ofInstant(this.lastTrackedTime, this.clock.getZone())));

			this.currentEvent = null;
		}

		public ImmutableList<Schedule.EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>> build() {
			this.addCurrentEvent();
			return this.result.build();
		}
	}
}
