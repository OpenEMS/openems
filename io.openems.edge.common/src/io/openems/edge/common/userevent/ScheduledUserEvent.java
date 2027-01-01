package io.openems.edge.common.userevent;

import java.util.UUID;

/**
 * A user event that is placed in a schedule.
 *
 * <p>
 * Components using a
 * {@link io.openems.edge.common.userevent.manager.UserEventManager} provide
 * their own base class implementing this interface, which defines how the event
 * is executed (e.g. a {@code run()} method with a component specific context).
 */
public interface ScheduledUserEvent {

	/**
	 * Returns the key that identifies this event. The events are compared with each
	 * other by their keys. If two events have the same key, they are considered
	 * equal.
	 *
	 * @return the event key
	 */
	Key getKey();

	/**
	 * Copies implementation-specific state from an existing instance of this event.
	 *
	 * @param existingEvent the existing event whose state should be copied
	 */
	default void applyStateFromExistingEvent(ScheduledUserEvent existingEvent) {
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
