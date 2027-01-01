package io.openems.edge.common.userevent.manager;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.Schedule;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

public interface UserEvents<EVENT extends ScheduledUserEvent> {

	/**
	 * Gets the event that is active at the current time.
	 *
	 * @return the active event, or {@code null} if there is no active event
	 */
	EVENT getActiveEvent();

	/**
	 * Gets the current schedule.
	 *
	 * @return the active schedule, or {@code null} if no schedule is available
	 */
	Schedule<EVENT> getActiveSchedule();

	/**
	 * Marks an event as completed.
	 *
	 * @param event the event to mark as completed
	 */
	void completeEvent(EVENT event);

	/**
	 * Creates an energy schedule handler snapshot for the given periods.
	 *
	 * <p>
	 * This copies the active schedule and its events into a new snapshot, which can
	 * be used to build component specific energy schedule handler details.
	 *
	 * @param periods the periods to include in the snapshot
	 * @return the energy schedule handler snapshot
	 */
	UserEventsEsh<EVENT> createEshSnapshot(List<ScheduleBuilder.PeriodInfo> periods);
}
