package io.openems.edge.ess.controller.api;

import java.util.function.Function;

import io.openems.common.utils.FunctionUtils;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

public abstract sealed class EssControllerEnergyScheduleHandler<//
		OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
		SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
		permits LimitControllerEnergyScheduleHandler, SetPointControllerEnergyScheduleHandler {

	protected final OPTIMIZATION_CONTEXT coc;
	protected final Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction;
	protected final Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator;
	protected final PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor;

	protected EssControllerEnergyScheduleHandler(//
			OPTIMIZATION_CONTEXT coc, //
			Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction, //
			Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator, //
			PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor) {
		this.coc = coc;
		this.cscFunction = cscFunction;
		this.simulator = simulator;
		this.postProcessor = postProcessor;
	}

	/**
	 * Returns the optimization context.
	 *
	 * @return the {@link OPTIMIZATION_CONTEXT}
	 */
	public OPTIMIZATION_CONTEXT getOptimizationContext() {
		return this.coc;
	}

	/**
	 * Creates a new schedule context based on the current optimization context.
	 *
	 * @return a newly created {@link SCHEDULE_CONTEXT}
	 */
	public SCHEDULE_CONTEXT createScheduleContext() {
		return this.cscFunction.apply(this.coc);
	}

	/**
	 * Simulates the given ESS mode for the specified period and applies the result
	 * to the energy flow model.
	 *
	 * @param period the {@link GlobalOptimizationContext.Period}
	 * @param gsc    the {@link GlobalScheduleContext}
	 * @param csc    the {@link SCHEDULE_CONTEXT}
	 * @param ef     the {@link EnergyFlow.Model}
	 * @param mode   the {@link EssMode}
	 */
	public void simulate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, SCHEDULE_CONTEXT csc,
			EnergyFlow.Model ef, EssMode mode) {
		this.simulator.simulate(period, gsc, this.coc, csc, ef, mode);
	}

	/**
	 * Post-processes the given ESS mode for the specified period and returns the
	 * post-processed mode.
	 *
	 * @param period       the {@link GlobalOptimizationContext.Period}
	 * @param gsc          the {@link GlobalScheduleContext}
	 * @param finalEf      the {@link EnergyFlow} after full simulation
	 * @param mode         the {@link EssMode} to post-process
	 * @param efAfterLimit the {@link EnergyFlow.Model} snapshot after limit
	 *                     controllers applied but before setpoint controllers
	 * @return the post-processed {@link EssMode}
	 */
	public EssMode postProcess(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow finalEf,
			EssMode mode, EnergyFlow.Model efAfterLimit) {
		return this.postProcessor.postProcess(period, gsc, this.coc, finalEf, mode, efAfterLimit);
	}

	protected abstract static class Builder<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext, //
			SELF extends Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT, SELF>> {

		protected OPTIMIZATION_CONTEXT coc;
		protected Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction = FunctionUtils.alwaysReturn(null);
		protected Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator = Simulator.doNothing();
		protected PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor = PostProcessor.doNothing();

		public SELF setOptimizationContext(OPTIMIZATION_CONTEXT coc) {
			this.coc = coc;
			return this.self();
		}

		public SELF setScheduleContext(Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> scheduleContextFunction) {
			this.cscFunction = scheduleContextFunction;
			return this.self();
		}

		public SELF setSimulator(Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator) {
			this.simulator = simulator;
			return this.self();
		}

		public SELF setPostProcessor(PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor) {
			this.postProcessor = postProcessor;
			return this.self();
		}

		protected abstract SELF self();

		public abstract EssControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> build();
	}

	public interface ScheduleContext {
	}

	public enum EmptyScheduleContext implements ScheduleContext {
		INSTANCE
	}

	public interface Simulator<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> {

		/**
		 * Returns a simulator that performs no simulation.
		 *
		 * @param <OPTIMIZATION_CONTEXT> the optimization context type
		 * @param <SCHEDULE_CONTEXT>     the schedule context type
		 * @return a simulator that performs no operation
		 */
		static <OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, SCHEDULE_CONTEXT extends ScheduleContext> Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _, _) -> {
			};
		}

		/**
		 * Simulates the given ESS mode for the specified period and applies the result
		 * to the energy flow model.
		 *
		 * @param period the {@link GlobalOptimizationContext.Period}
		 * @param gsc    the {@link GlobalScheduleContext}
		 * @param coc    the {@link OPTIMIZATION_CONTEXT}
		 * @param csc    the {@link SCHEDULE_CONTEXT}
		 * @param ef     the {@link EnergyFlow.Model}
		 * @param mode   the {@link EssMode}
		 */
		void simulate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, OPTIMIZATION_CONTEXT coc,
				SCHEDULE_CONTEXT csc, EnergyFlow.Model ef, EssMode mode);
	}

	public interface PostProcessor<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> {

		/**
		 * Returns a post-processor that performs no post-processing.
		 *
		 * @param <OPTIMIZATION_CONTEXT> the optimization context type
		 * @param <SCHEDULE_CONTEXT>     the schedule context type
		 * @return a post-processor that performs no operation
		 */
		static <OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, SCHEDULE_CONTEXT extends ScheduleContext> PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, mode, _) -> mode;
		}

		/**
		 * Post-processes the given ESS mode for the specified period and returns the
		 * post-processed mode.
		 *
		 * @param period       the {@link GlobalOptimizationContext.Period}
		 * @param gsc          the {@link GlobalScheduleContext}
		 * @param coc          the {@link OPTIMIZATION_CONTEXT}
		 * @param finalEf      the {@link EnergyFlow} after full simulation
		 * @param mode         the {@link EssMode} to post-process
		 * @param efAfterLimit the {@link EnergyFlow.Model} snapshot after limit
		 *                     controllers applied but before setpoint controllers
		 * @return the post-processed {@link EssMode}
		 */
		EssMode postProcess(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
				OPTIMIZATION_CONTEXT coc, EnergyFlow finalEf, EssMode mode, EnergyFlow.Model efAfterLimit);
	}
}
