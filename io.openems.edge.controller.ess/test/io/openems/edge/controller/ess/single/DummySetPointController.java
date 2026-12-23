package io.openems.edge.controller.ess.single;

import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import io.openems.edge.common.test.AbstractDummyOpenemsComponent;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;

class DummySetPointController<OPTIMIZATION_CONTEXT extends EssController.OptimizationContext>
		extends AbstractDummyOpenemsComponent<DummySetPointController<OPTIMIZATION_CONTEXT>>
		implements EssController.WithSetPoint<OPTIMIZATION_CONTEXT, EmptyScheduleContext> {

	private final String essId;
	private final Set<EssMode> essModes;
	private final BiFunction<EssMode, OPTIMIZATION_CONTEXT, Integer> getSetPointFunction;
	private final Supplier<OPTIMIZATION_CONTEXT> optimizationContextSupplier;

	DummySetPointController(//
			String id, //
			String essId, //
			Set<EssMode> essModes, //
			BiFunction<EssMode, OPTIMIZATION_CONTEXT, Integer> getSetPointFunction, //
			Supplier<OPTIMIZATION_CONTEXT> optimizationContextSupplier) {
		super(id, ChannelId.values());
		this.essId = essId;
		this.essModes = essModes;
		this.getSetPointFunction = getSetPointFunction;
		this.optimizationContextSupplier = optimizationContextSupplier;
	}

	@Override
	protected DummySetPointController<OPTIMIZATION_CONTEXT> self() {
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
	public Set<EssMode> getEssModes() {
		return this.essModes;
	}

	@Override
	public SetPointControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, EmptyScheduleContext> buildSetPointControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context) {
		return SetPointControllerEnergyScheduleHandler.<OPTIMIZATION_CONTEXT, EmptyScheduleContext>create()//
				.setOptimizationContext(this.optimizationContextSupplier.get())//
				.build();
	}

	@Override
	public Integer getSetPoint(EssMode mode, OPTIMIZATION_CONTEXT optimizationContext) {
		return this.getSetPointFunction.apply(mode, optimizationContext);
	}
}
