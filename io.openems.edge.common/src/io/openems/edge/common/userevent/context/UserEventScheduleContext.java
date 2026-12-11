package io.openems.edge.common.userevent.context;

import java.time.Clock;

/**
 * Represents the context in which a user event is scheduled. Should be
 * implemented by the user of the user event system to provide necessary context
 * for scheduling.
 */
public interface UserEventScheduleContext {

	/**
	 * Returns the clock used for scheduling user events. This allows for consistent
	 * time management across different parts of the system.
	 *
	 * @return the clock used for scheduling user events
	 */
	Clock clock();
}
