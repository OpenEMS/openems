package io.openems.edge.ess.controller.api;

import java.util.function.Function;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.ScheduleContext;

public final class LimitControllerEnergyScheduleHandler<//
		OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
		SCHEDULE_CONTEXT extends ScheduleContext> //
		extends EssControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

	private LimitControllerEnergyScheduleHandler(//
			OPTIMIZATION_CONTEXT coc, //
			Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction, //
			Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator, //
			PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor) {
		super(coc, cscFunction, simulator, postProcessor);
	}

	public interface LimitSimulator<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> {

		/**
		 * Returns a simulator that performs no simulation.
		 *
		 * @param <OPTIMIZATION_CONTEXT> the optimization context type
		 * @param <SCHEDULE_CONTEXT>     the schedule context type
		 * @return a simulator that performs no operation
		 */
		static <OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, SCHEDULE_CONTEXT extends ScheduleContext> //
				LimitSimulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _) -> {
			};
		}

		/**
		 * Simulates the limit for the specified period and applies the result to the
		 * energy flow model.
		 *
		 * @param period the {@link GlobalOptimizationContext.Period}
		 * @param gsc    the {@link GlobalScheduleContext}
		 * @param coc    the {@link OPTIMIZATION_CONTEXT}
		 * @param csc    the {@link SCHEDULE_CONTEXT}
		 * @param ef     the {@link EnergyFlow.Model}
		 */
		void simulate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, OPTIMIZATION_CONTEXT coc,
				SCHEDULE_CONTEXT csc, EnergyFlow.Model ef);
	}

	/**
	 * Creates a new typed {@link Builder} for a
	 * {@link LimitControllerEnergyScheduleHandler}.
	 *
	 * @param <OPTIMIZATION_CONTEXT> the optimization context type
	 * @param <SCHEDULE_CONTEXT>     the schedule context type
	 *
	 * @return a new {@link Builder} instance
	 */
	public static <//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> //
					Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> create() {
		return new Builder<>();
	}

	public static class Builder<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> //
			extends EssControllerEnergyScheduleHandler.Builder<//
					OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT, //
					Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>> {

		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulator(
				LimitSimulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator) {
			return super.setSimulator(
					((period, gsc, coc, csc, ef, _) -> simulator.simulate(period, gsc, coc, csc, ef)));
		}

		@Override
		protected Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> self() {
			return this;
		}

		@Override
		public LimitControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> build() {
			return new LimitControllerEnergyScheduleHandler<>(//
					this.coc, //
					this.cscFunction, //
					this.simulator, //
					this.postProcessor);
		}
	}
}
