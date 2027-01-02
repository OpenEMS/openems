package io.openems.edge.controller.ess.stepsoc.statemachine;

import io.openems.edge.common.statemachine.StateHandler;
import io.openems.edge.controller.ess.stepsoc.statemachine.StateMachine.State;

public class FinishedHandler extends StateHandler<State, Context> {

	@Override
	public StateMachine.State runAndGetNextState(Context context) {
		final var log = context.log(getClass());

		log.info("Step SoC finished. Target SoC reached, no further action required");
		return State.FINISHED;
	}
}
