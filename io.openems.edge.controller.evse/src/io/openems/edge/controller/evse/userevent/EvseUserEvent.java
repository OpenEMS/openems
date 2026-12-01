package io.openems.edge.controller.evse.userevent;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.energy.api.handler.Fitness;

public abstract class EvseUserEvent
		implements ScheduledUserEvent<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext> {

	/**
	 * Evaluates the whole ESH run and adds custom constraints to the fitness
	 * builder.
	 *
	 * @param fitness The fitness builder to which custom constraints can be added.
	 */
	public abstract void evaluateWholeEshRun(Fitness.Builder fitness);

	/**
	 * Creates a payload for the OneTasks EVSE API based on the event's details.
	 *
	 * @return A payload object that can be sent to the OneTasks EVSE API.
	 */
	public abstract OneTasksEvseApiPayload createOneTasksEvseApiPayload();
}
