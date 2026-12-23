package io.openems.edge.common.userevent;

import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

/**
 * A definition of a user event. This is used to schedule user events.
 */
public interface UserEventDefinition<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT extends UserEventScheduleContext> {

	/**
	 * Returns the key of the user event definition. This is used to identify the
	 * user event definition. Should be identical to the payload class.
	 *
	 * @return the key of the user event definition
	 */
	String getKey();

	/**
	 * Schedules the user event using the provided stored event and schedule
	 * builder.
	 *
	 * @param stored          The stored user event to be scheduled.
	 * @param builder         The schedule builder used to create the schedule.
	 * @param scheduleContext The context in which the user event is scheduled.
	 */
	void schedule(StoredUserEvent stored, ScheduleBuilder<RUN_CONTEXT, ESH_CONTEXT, SCHEDULE_CONTEXT> builder,
			SCHEDULE_CONTEXT scheduleContext);

}
