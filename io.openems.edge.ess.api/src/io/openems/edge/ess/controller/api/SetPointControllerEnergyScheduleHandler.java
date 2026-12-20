package io.openems.edge.ess.controller.api;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

public final class SetPointControllerEnergyScheduleHandler<//
		OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
		SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
		extends EssControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

	public record ModeConfig(EssMode mode, boolean addToOptimizer) {
	}

	private final ImmutableMap<EssMode, Boolean> modes;
	private final Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers;
	private final Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator;

	private SetPointControllerEnergyScheduleHandler(//
			OPTIMIZATION_CONTEXT coc, //
			Set<ModeConfig> modes, //
			Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction, //
			Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers, //
			Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator, //
			Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator, //
			PostProcessor<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> postProcessor) {
		super(coc, cscFunction, simulator, postProcessor);
		final var modesBuilder = ImmutableMap.<EssMode, Boolean>builder();
		modes.forEach(m -> modesBuilder.put(m.mode(), m.addToOptimizer()));
		this.modes = modesBuilder.buildOrThrow();
		this.simulatorBeforeControllers = simulatorBeforeControllers;
		this.evaluator = evaluator;
	}

	/**
	 * Runs pre-controller simulation for the given ESS mode (e.g. reserving surplus
	 * for ESS charging before surplus consumers run).
	 *
	 * @param period the {@link GlobalOptimizationContext.Period}
	 * @param gsc    the {@link GlobalScheduleContext}
	 * @param csc    the {@link SCHEDULE_CONTEXT}
	 * @param ef     the {@link EnergyFlow.Model}
	 * @param mode   the {@link EssMode}
	 */
	public void simulateBeforeControllers(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
			SCHEDULE_CONTEXT csc, EnergyFlow.Model ef, EssMode mode) {
		this.simulatorBeforeControllers.simulate(period, gsc, this.coc, csc, ef, mode);
	}

	/**
	 * Returns all ESS modes this controller can simulate, regardless of whether
	 * they are selectable by the optimizer (e.g. includes manually-selected-only
	 * modes).
	 *
	 * @return an immutable set of all supported {@link EssMode ESS modes}
	 */
	public ImmutableSet<EssMode> getModes() {
		return this.modes.keySet();
	}

	/**
	 * Returns the subset of {@link #getModes()} that the optimizer may select
	 * automatically.
	 *
	 * @return an immutable set of {@link EssMode ESS modes} used for optimization
	 */
	public ImmutableSet<EssMode> getModesForOptimization() {
		return this.modes.entrySet().stream()//
				.filter(Map.Entry::getValue)//
				.map(Map.Entry::getKey)//
				.collect(ImmutableSet.toImmutableSet());
	}

	/**
	 * Evaluates the given ESS mode for the specified period and applies the result
	 * to the fitness builder.
	 *
	 * @param period  the {@link GlobalOptimizationContext.Period}
	 * @param gsc     the {@link GlobalScheduleContext}
	 * @param ef      the {@link EnergyFlow}
	 * @param mode    the {@link EssMode}
	 * @param fitness the {@link Fitness.Builder}
	 */
	public void evaluate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow ef,
			EssMode mode, Fitness.Builder fitness) {
		this.evaluator.evaluate(period, gsc, this.coc, ef, mode, fitness);
	}

	/**
	 * Creates a new typed {@link SetPointControllerEnergyScheduleHandler.Builder}
	 * for a {@link SetPointControllerEnergyScheduleHandler}.
	 *
	 * @param <OPTIMIZATION_CONTEXT> the optimization context type
	 * @param <SCHEDULE_CONTEXT>     the schedule context type
	 *
	 * @return a new {@link SetPointControllerEnergyScheduleHandler.Builder}
	 *         instance
	 */
	public static <//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> //
					Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> create() {
		return new Builder<>();
	}

	public static class Builder<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
			extends EssControllerEnergyScheduleHandler.Builder<//
					OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT, //
					Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>> {

		private Set<ModeConfig> modes = Set.of();
		protected Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers = Simulator.doNothing();
		protected Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator = Evaluator.doNothing();

		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setModes(//
				Set<ModeConfig> modes) {
			this.modes = modes;
			return this;
		}

		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulatorBeforeControllers(
				Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers) {
			this.simulatorBeforeControllers = simulatorBeforeControllers;
			return this.self();
		}

		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setEvaluator(
				Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator) {
			this.evaluator = evaluator;
			return this.self();
		}

		@Override
		protected Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> self() {
			return this;
		}

		@Override
		public SetPointControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> build() {
			return new SetPointControllerEnergyScheduleHandler<>(//
					this.coc, //
					this.modes, //
					this.cscFunction, //
					this.simulatorBeforeControllers, //
					this.simulator, //
					this.evaluator, //
					this.postProcessor);
		}
	}

	public interface Evaluator<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends ScheduleContext> {

		/**
		 * Returns an evaluator that performs no evaluation.
		 *
		 * @param <OPTIMIZATION_CONTEXT> the optimization context type
		 * @param <SCHEDULE_CONTEXT>     the schedule context type
		 * @return an evaluator that performs no operation
		 */
		static <OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, SCHEDULE_CONTEXT extends ScheduleContext> Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _, _) -> {
			};
		}

		/**
		 * Evaluates the given ESS mode for the specified period and updates the
		 * provided fitness builder.
		 *
		 * @param period  the {@link GlobalOptimizationContext.Period}
		 * @param gsc     the {@link GlobalScheduleContext}
		 * @param coc     the {@link OPTIMIZATION_CONTEXT}
		 * @param ef      the {@link EnergyFlow}
		 * @param mode    the {@link EssMode}
		 * @param fitness the {@link Fitness.Builder}
		 */
		void evaluate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, OPTIMIZATION_CONTEXT coc,
				EnergyFlow ef, EssMode mode, Fitness.Builder fitness);
	}
}
