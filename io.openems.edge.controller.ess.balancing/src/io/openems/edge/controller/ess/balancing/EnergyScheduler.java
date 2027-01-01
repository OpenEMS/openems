package io.openems.edge.controller.ess.balancing;

import java.util.Set;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler.ModeConfig;

public final class EnergyScheduler {

	/**
	 * Builds the {@link SetPointControllerEnergyScheduleHandler}.
	 *
	 * @return a {@link SetPointControllerEnergyScheduleHandler}
	 */
	public static SetPointControllerEnergyScheduleHandler<EmptyOptimizationContext, EmptyScheduleContext> buildEssControllerEnergyScheduleHandler() {
		return SetPointControllerEnergyScheduleHandler.<EmptyOptimizationContext, EmptyScheduleContext>create()//

				.setModes(Set.of(new ModeConfig(EssMode.BALANCING, true)))//

				.setSimulatorBeforeControllers((_, _, _, _, ef, mode) -> {
					if (mode != EssMode.BALANCING) {
						return;
					}

					ef.reserveEssSurplusCharge(ef.getEssMaxCharge());
				})//

				.setSimulator((_, _, _, _, ef, mode) -> {
					if (mode != EssMode.BALANCING) {
						return;
					}

					final int balancingSetPoint = calculateBalancingSetPoint(ef);
					ef.commitEss(balancingSetPoint);
				})//

				.setPostProcessor((_, _, _, finalEf, mode, efAfterLimit) -> {
					if (mode == EssMode.EMERGENCY_CAPACITY_RESERVE) {
						return mode;
					}

					final var balancingEf = EnergyFlow.Model.copyOf(efAfterLimit);
					final int balancingSetPoint = calculateBalancingSetPoint(balancingEf);
					balancingEf.commitEss(balancingSetPoint);

					return finalEf.getEss() == balancingEf.solve().getEss() //
							? EssMode.BALANCING //
							: mode;
				})//

				.build();
	}

	private static int calculateBalancingSetPoint(EnergyFlow.Model ef) {
		return -ef.getSurplus();
	}

	private EnergyScheduler() {
	}
}
