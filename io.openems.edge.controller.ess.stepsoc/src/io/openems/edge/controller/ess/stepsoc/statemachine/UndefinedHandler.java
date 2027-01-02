package io.openems.edge.controller.ess.stepsoc.statemachine;

import io.openems.edge.common.startstop.StartStoppable;
import io.openems.edge.common.statemachine.StateHandler;
import io.openems.edge.controller.ess.stepsoc.statemachine.StateMachine.State;

public class UndefinedHandler extends StateHandler<State, Context> {

	@Override
	public StateMachine.State runAndGetNextState(Context context) {
		final var soc = context.ess.getSoc();
		final var allowedCharge = context.ess.getAllowedChargePower();
		final var allowedDischarge = context.ess.getAllowedDischargePower();
		final var log = context.log(getClass());

		if (context.ess instanceof StartStoppable e && !e.isStarted()) {
			log.info("Ess " + context.ess.id() + " has not started yet!");
			return State.UNDEFINED;
		}

		if (context.power == 0) {
			log.info("Power is 0");
			return State.UNDEFINED;
		}

		if (!soc.isDefined()) {
			log.info("Ess SoC is not defined");
			return State.UNDEFINED;
		}

		if (!allowedCharge.isDefined()) {
			log.info("Ess allowedCharge is not defined");
			return State.UNDEFINED;
		}

		if (!allowedDischarge.isDefined()) {
			log.info("Ess allowedDischarge is not defined");
			return State.UNDEFINED;
		}

		return State.ALIGNING;
	}
}
