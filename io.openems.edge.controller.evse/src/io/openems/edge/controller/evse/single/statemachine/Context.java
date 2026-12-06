package io.openems.edge.controller.evse.single.statemachine;

import java.time.Clock;
import java.util.function.Consumer;

import io.openems.common.function.BooleanConsumer;
import io.openems.edge.common.statemachine.AbstractContext;
import io.openems.edge.controller.evse.single.ChargeSessionManager;
import io.openems.edge.controller.evse.single.ControllerEvseSingleImpl;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.PhaseSwitching;
import io.openems.edge.controller.evse.single.Types.History;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;

public class Context extends AbstractContext<ControllerEvseSingleImpl> {

	protected final Clock clock;
	protected final Mode mode;
	protected final ChargePointActions actions;
	protected final EvseChargePoint chargePoint;
	protected final History history;
	protected final PhaseSwitching phaseSwitching;
	protected final boolean reachedSessionLimit;
	protected final ChargeSessionManager chargeSessionManager;
	protected final Consumer<ChargePointActions> callback;
	protected final BooleanConsumer setPhaseSwitchFailed;

	public Context(ControllerEvseSingleImpl parent, Clock clock, Mode mode, ChargePointActions actions,
			EvseChargePoint chargePoint, History history, PhaseSwitching phaseSwitching, boolean reachedSessionLimit,
			ChargeSessionManager chargeSessionManager, Consumer<ChargePointActions> callback,
			BooleanConsumer setPhaseSwitchFailed) {
		super(parent);
		this.clock = clock;
		this.mode = mode;
		this.actions = actions;
		this.chargePoint = chargePoint;
		this.history = history;
		this.phaseSwitching = phaseSwitching;
		this.reachedSessionLimit = reachedSessionLimit;
		this.chargeSessionManager = chargeSessionManager;
		this.callback = callback;
		this.setPhaseSwitchFailed = setPhaseSwitchFailed;
	}

	private void applyActions(ChargePointActions actions) {
		this.callback.accept(actions);
	}

	/**
	 * Apply the actions provided by EVSE Cluster.
	 */
	protected void applyActions() {
		this.applyActions(this.actions);
	}

	/**
	 * Apply adjusted actions.
	 * 
	 * @param adjustedActions Callback for adjusted {@link ChargePointActions}.
	 */
	protected void applyAdjustedActions(Consumer<ChargePointActions.Builder> adjustedActions) {
		var builder = Profile.ChargePointActions.copy(this.actions);
		adjustedActions.accept(builder);
		this.applyActions(builder.build());
	}

	/**
	 * Apply minimum set-points.
	 */
	protected void applyMinSetPointActions() {
		this.applyAdjustedActions(b -> b //
				.setApplyMinSetPoint());
	}
}