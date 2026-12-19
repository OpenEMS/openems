package io.openems.edge.controller.ess.single.userevent;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

public abstract class EssUserEvent implements ScheduledUserEvent {

	/**
	 * Checks whether this event can be executed with the current context.
	 *
	 * @param context the context used to evaluate whether execution is possible
	 * @return {@code true} if the event can be executed
	 */
	public abstract boolean isExecutionPossible(EssUserEventRunContext context);

	/**
	 * Executes this event; should be called every cycle as long as the event is
	 * active.
	 *
	 * @param context        the context for executing the event
	 * @param scheduleEditor the editor used to update the schedule
	 */
	public abstract void run(EssUserEventRunContext context, ScheduleEditor scheduleEditor);

	/**
	 * Evaluates this event for the given simulation period and adds any fitness
	 * constraints.
	 *
	 * @param period  the simulated {@link GlobalOptimizationContext.Period}
	 * @param gsc     the {@link GlobalScheduleContext}
	 * @param ef      the solved {@link EnergyFlow.Model}
	 * @param fitness the {@link Fitness.Builder}
	 */
	public void evaluatePeriod(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow ef,
			Fitness.Builder fitness) {
	}
}
