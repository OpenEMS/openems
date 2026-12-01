package io.openems.edge.common.userevent.schedule;

import java.util.ArrayList;
import java.util.List;

import io.openems.common.types.IndexRange;
import io.openems.edge.common.userevent.ScheduledUserEvent;

/**
 * A period-based schedule of user events for an energy schedule handler. Each
 * instance represents a copy of the original live schedule.
 * 
 * <p>
 * Each period may contain multiple events, but only one event is considered
 * active at a time. Events can be marked as completed, which will cause the
 * schedule to skip them in future periods and use the next available event.
 *
 * @param <RUN_CONTEXT> the context used to check and execute events
 * @param <ESH_CONTEXT> the context used to build energy schedule handler
 *                      details
 */
public interface EshSchedule<RUN_CONTEXT, ESH_CONTEXT> {

	/**
	 * Gets all events in the schedule, including completed events.
	 *
	 * @return the list of all events
	 */
	List<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> getEvents();

	/**
	 * Marks all occurrences of the given event instance as completed, starting at
	 * the given period and including all later periods.
	 *
	 * @param completedPeriodIndex the first period to mark as completed
	 * @param event                the event instance to mark as completed
	 * @throws IndexOutOfBoundsException if the period index is outside the schedule
	 */
	void markEventAsCompleted(int completedPeriodIndex, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event);

	/**
	 * Marks all occurrences of the given event instance as completed, starting at
	 * the given period and including all later periods.
	 *
	 * @param completedPeriodIndex the first period to mark as completed
	 * @param event                the event instance to mark as completed
	 * @throws IndexOutOfBoundsException if the period index is outside the schedule
	 */
	void markEventAsCompleted(IndexRange completedPeriodIndex, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event);

	/**
	 * Gets the completion state of the given event instance in a period.
	 *
	 * @param periodIndex the period to inspect
	 * @param event       the event instance to look up
	 * @return whether the event is completed, or {@code false} if it is not
	 *         scheduled in the period
	 * @throws IndexOutOfBoundsException if the period index is outside the schedule
	 */
	boolean isEventCompleted(int periodIndex, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event);

	/**
	 * Gets the first non-null, uncompleted event in a period.
	 *
	 * @param periodIndex the period to inspect
	 * @return the first available event, or {@code null} if there is none
	 * @throws IndexOutOfBoundsException if the period index is outside the schedule
	 */
	ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getEventByPeriod(int periodIndex);

	/**
	 * Selects an event from the inclusive period range. Considers the first
	 * uncompleted event of each period and returns the first event encountered more
	 * than once, or the first available event if none repeats.
	 *
	 * @param indexRange the inclusive range of periods to inspect
	 * @return the selected event, or {@code null} if no event is available
	 * @throws IndexOutOfBoundsException if an inspected period is outside the
	 *                                   schedule
	 */
	public default ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getEventByPeriod(IndexRange indexRange) {
		var foundEvents = new ArrayList<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>>(
				indexRange.to() - indexRange.from() + 1);

		for (int idx = indexRange.from(); idx <= indexRange.to(); idx++) {
			var event = this.getEventByPeriod(idx);
			if (event == null) {
				continue;
			}

			if (foundEvents.contains(event)) {
				// This event spans multiple periods so we should prioritize it
				return event;
			}

			foundEvents.add(event);
		}

		return foundEvents.isEmpty() ? null : foundEvents.getFirst();
	}

}
