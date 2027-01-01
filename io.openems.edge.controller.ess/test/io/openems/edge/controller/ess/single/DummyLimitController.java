package io.openems.edge.controller.ess.single;

import java.util.function.Supplier;

import io.openems.edge.common.test.AbstractDummyOpenemsComponent;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;

class DummyLimitController extends AbstractDummyOpenemsComponent<DummyLimitController>
		implements EssController.WithLimit<EmptyOptimizationContext, EmptyScheduleContext> {

	private final String essId;
	private final EssMode essMode;
	private final Supplier<Limit> getLimitFunction;

	DummyLimitController(//
			String id, //
			String essId, //
			EssMode essMode, //
			Supplier<Limit> getLimitFunction) {
		super(id, ChannelId.values());
		this.essId = essId;
		this.essMode = essMode;
		this.getLimitFunction = getLimitFunction;
	}

	@Override
	protected DummyLimitController self() {
		return this;
	}

	@Override
	public void enableRun() {
		// no-op for tests
	}

	@Override
	public void disableRun() {
		// no-op for tests
	}

	@Override
	public String getEssId() {
		return this.essId;
	}

	@Override
	public EssMode getEssMode() {
		return this.essMode;
	}

	@Override
	public LimitControllerEnergyScheduleHandler<EmptyOptimizationContext, EmptyScheduleContext> buildLimitControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context) {
		return LimitControllerEnergyScheduleHandler.<EmptyOptimizationContext, EmptyScheduleContext>create()//
				.build();
	}

	@Override
	public Limit getLimit() {
		return this.getLimitFunction.get();
	}
}
