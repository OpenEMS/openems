package io.openems.edge.common.userevent.schedule;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;

public interface EshScheduleTemplate<EVENT extends ScheduledUserEvent> {

	/**
	 * Gets the base event instances used by this template.
	 *
	 * @return the base event instances
	 */
	List<EVENT> getBaseEventInstances();

	/**
	 * Creates a schedule from this template.
	 *
	 * @return the created schedule
	 */
	EshSchedule<EVENT> createSchedule();
}
