package io.openems.edge.common.userevent;

/**
 * A marker interface for user event payloads. Implementations of this interface
 * should contain the data required to execute a user event.
 * 
 * @param <SELF> The type of the implementing class.
 */
public interface UserEventPayload<SELF extends UserEventPayload<?>> {

}
