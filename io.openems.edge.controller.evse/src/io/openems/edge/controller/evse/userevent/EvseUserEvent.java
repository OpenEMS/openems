package io.openems.edge.controller.evse.userevent;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.energy.api.handler.Fitness;

public abstract class EvseUserEvent implements ScheduledUserEvent {

	/**
	 * Checks whether this event can be executed with the current context.
	 *
	 * @param context the context used to evaluate whether execution is possible
	 * @return {@code true} if the event can be executed
	 */
	public abstract boolean isExecutionPossible(EvseUserEventManager.RunContext context);

	/**
	 * Executes this event, should be called every cycle as long as the event is
	 * active.
	 *
	 * @param context        the context for executing the event
	 * @param scheduleEditor the editor used to update the schedule
	 */
	public abstract void run(EvseUserEventManager.RunContext context, ScheduleEditor scheduleEditor);

	/**
	 * Tracks newly charged energy in [Wh]. This method is called by the EVSE
	 * controller to provide the charged energy information.
	 *
	 * @param newlyChargedEnergyInWh the charged energy in Wh
	 * @param scheduleEditor         the editor used to update the schedule
	 */
	public void trackChargedEnergy(int newlyChargedEnergyInWh, ScheduleEditor scheduleEditor) {
	}

	/**
	 * Adds this event's details to the energy schedule handler context.
	 *
	 * @param context the context to which the event details are added
	 */
	public abstract void buildEshDetails(EvseUserEventManager.EshContext context);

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
