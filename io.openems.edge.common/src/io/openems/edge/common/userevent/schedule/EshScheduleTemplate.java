package io.openems.edge.common.userevent.schedule;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;

public interface EshScheduleTemplate<RUN_CONTEXT, ESH_CONTEXT> {

	/**
	 * Gets the base event instances used by this template.
	 *
	 * @return the base event instances
	 */
	List<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> getBaseEventInstances();

	/**
	 * Creates a schedule from this template.
	 *
	 * @return the created schedule
	 */
	EshSchedule<RUN_CONTEXT, ESH_CONTEXT> createSchedule();
}
