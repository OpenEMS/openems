package io.openems.edge.ess.controller.api;

import java.util.Set;

import io.openems.edge.controller.api.Controller;
import io.openems.edge.ess.api.ManagedSymmetricEss;

/**
 * A Controller for {@link ManagedSymmetricEss}, used by
 * "Ess.Controller.Single".
 */
public sealed interface EssController extends EssRunControl {

	/**
	 * An {@link EssController} that provides a {@link Limit}; executed on
	 * {@link io.openems.edge.common.event.EdgeEventConstants#TOPIC_CYCLE_BEFORE_CONTROLLERS}.
	 */
	non-sealed interface WithLimit<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
			extends EssController {

		/**
		 * Builds the {@link LimitControllerEnergyScheduleHandler} used by energy
		 * scheduling.
		 *
		 * @param context the {@link EssControllerOptimizationContext}
		 * @return the configured {@link LimitControllerEnergyScheduleHandler}
		 */
		LimitControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> buildLimitControllerEnergyScheduleHandler(
				EssControllerOptimizationContext context);

		/**
		 * Returns the {@link EssMode} that is provided and supported.
		 *
		 * @return the supported {@link EssMode}
		 */
		EssMode getEssMode();

		/**
		 * Returns the limit.
		 *
		 * @return the {@link Limit}
		 */
		Limit getLimit();
	}

	/**
	 * An {@link EssController} that provides a setpoint; executed together with
	 * other {@link Controller Controllers}.
	 */
	non-sealed interface WithSetPoint<//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
			extends EssController {

		/**
		 * Builds the {@link SetPointControllerEnergyScheduleHandler} used by energy
		 * scheduling.
		 *
		 * @param context the {@link EssControllerOptimizationContext}
		 * @return the configured {@link SetPointControllerEnergyScheduleHandler}
		 */
		SetPointControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> buildSetPointControllerEnergyScheduleHandler(
				EssControllerOptimizationContext context);

		/**
		 * Returns the available {@link EssMode EssModes} that are provided and
		 * supported.
		 *
		 * @return a set of supported {@link EssMode} values
		 */
		Set<EssMode> getEssModes();

		/**
		 * Returns the setpoint for the given {@link EssMode} using the optimization
		 * context.
		 *
		 * @param mode                the ESS mode
		 * @param optimizationContext the optimizationContext; may be null
		 * @return the setpoint for the specified mode
		 */
		Integer getSetPoint(EssMode mode, OPTIMIZATION_CONTEXT optimizationContext);
	}

	interface OptimizationContext {
	}

	/**
	 * Empty {@link OptimizationContext} for controllers that don't need
	 * optimization context.
	 */
	enum EmptyOptimizationContext implements OptimizationContext {
		INSTANCE
	}

	sealed interface Limit {

		record LessOrEquals(int value) implements Limit {
		}

		record GreaterOrEquals(int value) implements Limit {
		}
	}
}
