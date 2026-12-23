package io.openems.edge.common.userevent.schedule;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.Map;

import com.google.common.collect.ImmutableList;

import io.openems.common.utils.TimeRangeValues;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.ScheduledUserEvent;

public class Schedule<RUN_CONTEXT, ESH_CONTEXT> {
	private final TimeSpan timeSpan;
	private final TimeRangeValues<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> eventsByTime;
	private final Map<ScheduledUserEvent.Key, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> events;
	private final ImmutableList<EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>> eventsByTimeRange;
	private final Clock clock;

	public Schedule(TimeSpan timeSpan, TimeRangeValues<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> eventsByTime,
			Map<ScheduledUserEvent.Key, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> events,
			ImmutableList<EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>> eventsByTimeRange, Clock clock) {
		this.timeSpan = timeSpan;
		this.eventsByTime = eventsByTime;
		this.events = events;
		this.eventsByTimeRange = eventsByTimeRange;
		this.clock = clock;
	}

	/**
	 * Gets the time span covered by this schedule.
	 *
	 * @return the schedule's time span
	 */
	public TimeSpan getTimeSpan() {
		return this.timeSpan;
	}

	/**
	 * Gets all events in this schedule.
	 *
	 * @return the scheduled events
	 */
	public Collection<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> getEvents() {
		return this.events.values();
	}

	/**
	 * Gets all events in this schedule, grouped by their time ranges. If there is a
	 * event between two events, the time range will be split into two ranges, one
	 * for each event.
	 *
	 * @return the scheduled events with their time ranges
	 */
	public Collection<EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>> getEventsByTimeRange() {
		return this.eventsByTimeRange;
	}

	/**
	 * Gets the event scheduled at the given time.
	 *
	 * @param time the time to look up
	 * @return the event scheduled at that time, or {@code null} if there is none
	 */
	public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getEventAtTime(Instant time) {
		return this.eventsByTime.getAt(time);
	}

	/**
	 * Gets the event with the given key.
	 *
	 * @param key the event key to look up
	 * @return the event with that key, or {@code null} if there is none
	 */
	public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getEventByKey(ScheduledUserEvent.Key key) {
		return this.events.get(key);
	}

	/**
	 * Gets the event scheduled for the current time according to this schedule's
	 * clock.
	 *
	 * @return the currently active event, or {@code null} if there is none
	 */
	public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getActiveEvent() {
		return this.getEventAtTime(Instant.now(this.clock));
	}

	public record EventTimeRange<RUN_CONTEXT, ESH_CONTEXT>(//
			ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event, //
			ZonedDateTime startDate, //
			ZonedDateTime endDate) {
	}

}
