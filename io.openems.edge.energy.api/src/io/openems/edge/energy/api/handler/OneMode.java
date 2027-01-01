package io.openems.edge.energy.api.handler;

import static io.openems.common.utils.FunctionUtils.doNothing;

import java.util.Objects;

import org.apache.logging.log4j.util.Supplier;

import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;

/**
 * Helper methods and classes for {@link EnergyScheduleHandler.WithOnlyOneMode}.
 */
public class OneMode {

	public static final class Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> extends
			AbstractEnergyScheduleHandler.Builder<Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		private SimulatorBeforeControllers<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers = //
				(_, _, _, _, _, _, _) -> doNothing();
		private Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator = //
				(_, _, _, _, _, _, _) -> doNothing();
		private Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator = //
				(_, _, _, _, _, _, _) -> doNothing();

		/**
		 * Sets the parent Factory-PID and Component-ID as unique ID for easier
		 * debugging.
		 * 
		 * @param parent the parent {@link OpenemsComponent}
		 */
		protected Builder(OpenemsComponent parent) {
			super(parent);
		}

		/**
		 * Sets the parent Factory-PID and Component-ID as unique ID for easier
		 * debugging.
		 * 
		 * @param parentFactoryPid the parent Factory-PID
		 * @param parentId         the parent ID
		 */
		public Builder(String parentFactoryPid, String parentId) {
			super(parentFactoryPid, parentId);
		}

		protected Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> self() {
			return this;
		}

		/**
		 * Sets a {@link Supplier} to create a ControllerScheduleContext.
		 * 
		 * @param cscSupplier the ControllerScheduleContext supplier
		 * @return myself
		 */
		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setScheduleContext(
				Supplier<SCHEDULE_CONTEXT> cscSupplier) {
			this.cscFunction = _ -> cscSupplier.get();
			return this;
		}

		/**
		 * Sets a {@link SimulatorBeforeControllers} that simulates a Period of a
		 * Schedule; at {@link EdgeEventConstants#TOPIC_CYCLE_BEFORE_CONTROLLERS}.
		 *
		 * @param simulatorBeforeControllers a simulator before controllers
		 * @return myself
		 */
		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulatorBeforeControllers(
				SimulatorBeforeControllers<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers) {
			this.simulatorBeforeControllers = simulatorBeforeControllers;
			return this;
		}

		/**
		 * Sets a {@link Simulator} that simulates a Mode for one Period of a Schedule.
		 * 
		 * @param simulator a simulator
		 * @return myself
		 */
		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulator(
				Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator) {
			this.simulator = simulator;
			return this;
		}

		/**
		 * Sets a {@link Evaluator} that simulates a Mode for one Period of a Schedule.
		 *
		 * @param evaluator a {@link Evaluator}
		 * @return myself
		 */
		public Builder<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setEvaluator(
				Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator) {
			Objects.requireNonNull(evaluator);
			this.evaluator = evaluator;
			return this;
		}

		/**
		 * Builds the {@link EnergyScheduleHandler.WithOnlyOneMode} instance.
		 *
		 * @return a {@link EnergyScheduleHandler.WithOnlyOneMode}
		 */
		public EshWithOnlyOneMode<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> build() {
			return new EshWithOnlyOneMode<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>(//
					this.parentFactoryPid, this.parentId, this.serializer, //
					this.cocFunction, //
					this.cscFunction, //
					this.simulatorBeforeControllers, //
					this.simulator, //
					this.evaluator);
		}
	}

	public static record Period<OPTIMIZATION_CONTEXT>(
			/** Duration of the Period */
			PeriodDuration duration,
			/** Grid-Buy Price [1/MWh] */
			Double gridBuyPrice, //
			/** Grid-Sell Price [1/MWh] */
			Double gridSellPrice, //
			/** ControllerOptimizationContext */
			OPTIMIZATION_CONTEXT coc, //
			/** Simulated EnergyFlow */
			EnergyFlow energyFlow) implements EnergyScheduleHandler.Period<OPTIMIZATION_CONTEXT> {

		/**
		 * This class is only used internally to apply the Schedule.
		 */
		public static record Transition(PeriodDuration duration, Double gridBuyPrice, Double gridSellPrice,
				EnergyFlow energyFlow) {
		}

		/**
		 * Builds a {@link OneMode.Period} from a {@link OneMode.Period.Transition}
		 * record.
		 * 
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param t                      the {@link DifferentModes.Period.Transition}
		 *                               record
		 * @param coc                    the ControllerOptimizationContext used during
		 *                               simulation
		 * @return a {@link Period} record
		 */
		public static <OPTIMIZATION_CONTEXT> Period<OPTIMIZATION_CONTEXT> fromTransitionRecord(Period.Transition t,
				OPTIMIZATION_CONTEXT coc) {
			return new Period<>(t.duration, t.gridBuyPrice, t.gridSellPrice, coc, t.energyFlow);
		}
	}

	public interface SimulatorBeforeControllers<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * Simulates one Period of a Schedule; at
		 * {@link EdgeEventConstants#TOPIC_CYCLE_BEFORE_CONTROLLERS}.
		 *
		 * @param parentComponentId the parent Component-ID
		 * @param period            the {@link GlobalOptimizationContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the {@link EnergyFlow.Model}
		 * @param fitness           the {@link Fitness.Builder} result
		 */
		void simulate(String parentComponentId, GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
				OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow.Model ef, Fitness.Builder fitness);
	}

	public static interface Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * Simulates one Period of a Schedule.
		 *
		 * @param parentComponentId the parent Component-ID
		 * @param period            the {@link GlobalOptimizationContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the {@link EnergyFlow.Model}
		 * @param fitness           the {@link Fitness.Builder} result
		 */
		public void simulate(String parentComponentId, GlobalOptimizationContext.Period period,
				GlobalScheduleContext gsc, OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow.Model ef,
				Fitness.Builder fitness);
	}

	public static interface Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * Evaluates one simulated period, adjusting fitness as needed.
		 *
		 * @param parentComponentId the parent Component-ID
		 * @param period            the {@link GlobalSimulationsContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the final {@link EnergyFlow}
		 * @param fitness           the {@link Fitness.Builder} result
		 */
		void evaluate(String parentComponentId, GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
				OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow ef, Fitness.Builder fitness);
	}

	private OneMode() {
	}
}
