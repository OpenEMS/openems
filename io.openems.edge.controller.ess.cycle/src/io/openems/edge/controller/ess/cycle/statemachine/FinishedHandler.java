package io.openems.edge.controller.ess.cycle.statemachine;

import io.openems.edge.common.statemachine.StateHandler;
import io.openems.edge.controller.ess.cycle.statemachine.StateMachine.State;

public class FinishedHandler extends StateHandler<State, Context> {

	@Override
	public State runAndGetNextState(Context context) {
		final var controller = context.getParent();
		final var config = context.config;
		final var log = context.log(getClass());

		log.info("Current cycle [" + controller.getCompletedCycles() + "] " //
				+ "completed out of [" + config.totalCycleNumber() + "] FINISHED");

		return State.FINISHED;
	}
}
