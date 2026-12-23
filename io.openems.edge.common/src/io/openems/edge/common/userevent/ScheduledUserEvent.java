package io.openems.edge.common.userevent;

import java.util.UUID;

import io.openems.edge.common.userevent.schedule.ScheduleEditor;

public interface ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> {

	/**
	 * Returns the key that identifies this event. The events are compared with each
	 * other by their keys. If two events have the same key, they are considered
	 * equal.
	 *
	 * @return the event key
	 */
	Key getKey();

	/**
	 * Checks whether this event can be executed with the current context.
	 *
	 * @param context the context used to evaluate whether execution is possible
	 * @return {@code true} if the event can be executed
	 */
	boolean isExecutionPossible(RUN_CONTEXT context);

	/**
	 * Executes this event and updates the schedule as needed.
	 *
	 * @param context        the context for executing the event
	 * @param scheduleEditor the editor used to update the schedule
	 */
	void run(RUN_CONTEXT context, ScheduleEditor scheduleEditor);

	/**
	 * Adds this event's details to the energy schedule handler context.
	 *
	 * @param context the context to which the event details are added
	 */
	void buildEshDetails(ESH_CONTEXT context);

	/**
	 * Copies implementation-specific state from an existing instance of this event.
	 *
	 * @param existingEvent the existing event whose state should be copied
	 */
	default void applyStateFromExistingEvent(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> existingEvent) {
	}

	interface Key {
		/**
		 * Returns the identifier of the stored event. Should be unique.
		 *
		 * @return the stored event identifier
		 */
		UUID storedEventId();
	}
}
