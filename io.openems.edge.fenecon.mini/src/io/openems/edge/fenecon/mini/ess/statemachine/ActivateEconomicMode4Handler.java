package io.openems.edge.fenecon.mini.ess.statemachine;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.edge.common.statemachine.StateHandler;
import io.openems.edge.fenecon.mini.ess.SetupMode;
import io.openems.edge.fenecon.mini.ess.statemachine.StateMachine.State;

public class ActivateEconomicMode4Handler extends StateHandler<State, Context> {

	@Override
	public State runAndGetNextState(Context context) throws OpenemsNamedException {
		final var ess = context.getParent();
		final var log = context.log(getClass());

		if (ess.getSetupMode() != SetupMode.OFF) {
			log.info("Wait for Setup-Mode OFF");
			return State.ACTIVATE_ECONOMIC_MODE_4;
		}

		log.info("Setup-Mode is OFF");
		return State.GO_READONLY_MODE;
	}

}
