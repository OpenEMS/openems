package io.openems.edge.common.userevent.manager;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.Schedule;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

public interface UserEvents<RUN_CONTEXT, ESH_CONTEXT> {

	/**
	 * Gets the event that is active at the current time.
	 *
	 * @return the active event, or {@code null} if there is no active event
	 */
	ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getActiveEvent();

	/**
	 * Gets the current schedule.
	 *
	 * @return the active schedule, or {@code null} if no schedule is available
	 */
	Schedule<RUN_CONTEXT, ESH_CONTEXT> getActiveSchedule();

	/**
	 * Marks an event as completed.
	 *
	 * @param event the event to mark as completed
	 */
	void completeEvent(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event);

	/**
	 * Creates an energy schedule handler snapshot for the given context and
	 * periods.
	 *
	 * <p>
	 * This copies the active schedule and its events into a new snapshot, which can
	 * be used to populate the energy schedule handler context.
	 *
	 * @param eshContext the energy schedule handler context to populate
	 * @param periods    the periods to include in the snapshot
	 * @return the energy schedule handler snapshot
	 */
	UserEventsEsh<RUN_CONTEXT, ESH_CONTEXT> createEshSnapshot(ESH_CONTEXT eshContext,
			List<ScheduleBuilder.PeriodInfo> periods);
}
