package io.openems.edge.ess.controller.api;

import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;

public record EssControllerOptimizationContext(//
		GlobalOptimizationContext goc, //
		SurplusChargeTarget surplusChargeTarget) implements EssController.OptimizationContext {

	/**
	 * Creates the {@link EssControllerOptimizationContext}.
	 *
	 * @param goc the {@link GlobalOptimizationContext}
	 * @return the {@link EssControllerOptimizationContext}
	 */
	public static EssControllerOptimizationContext from(GlobalOptimizationContext goc) {
		return new EssControllerOptimizationContext(goc, SurplusChargeTarget.from(goc));
	}
}
