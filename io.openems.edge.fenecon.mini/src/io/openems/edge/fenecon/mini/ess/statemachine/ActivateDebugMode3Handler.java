package io.openems.edge.fenecon.mini.ess.statemachine;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.edge.common.statemachine.StateHandler;
import io.openems.edge.fenecon.mini.ess.PcsMode;
import io.openems.edge.fenecon.mini.ess.SetupMode;
import io.openems.edge.fenecon.mini.ess.statemachine.StateMachine.State;

public class ActivateDebugMode3Handler extends StateHandler<State, Context> {

	@Override
	public State runAndGetNextState(Context context) throws OpenemsNamedException {
		final var ess = context.getParent();
		final var log = context.log(getClass());

		if (ess.getPcsMode() != PcsMode.DEBUG) {
			log.info("Wait for PCS-Mode DEBUG");
			return State.ACTIVATE_DEBUG_MODE_3;
		}

		log.info("PCS-Mode is DEBUG -> Set Setup-Mode OFF");
		ess.setSetupMode(SetupMode.OFF);

		return State.ACTIVATE_DEBUG_MODE_4;
	}

}
