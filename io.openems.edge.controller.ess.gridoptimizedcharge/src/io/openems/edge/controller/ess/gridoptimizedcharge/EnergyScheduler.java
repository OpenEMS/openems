package io.openems.edge.controller.ess.gridoptimizedcharge;

import static java.lang.Math.min;

import java.util.Set;
import java.util.stream.Collectors;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler.ModeConfig;

public class EnergyScheduler {

	/**
	 * Builds the {@link SetPointControllerEnergyScheduleHandler}.
	 *
	 * @param context the {@link EssControllerOptimizationContext}
	 * @param modes   the currently available modes
	 * @return the {@link SetPointControllerEnergyScheduleHandler}
	 */
	public static SetPointControllerEnergyScheduleHandler<EssControllerOptimizationContext, EmptyScheduleContext> buildSetPointControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context, Set<EssMode> modes) {
		return SetPointControllerEnergyScheduleHandler.<EssControllerOptimizationContext, EmptyScheduleContext>create()//

				.setOptimizationContext(context)//

				.setModes(modes.stream()//
						.map(mode -> new ModeConfig(mode, true))//
						.collect(Collectors.toSet()))//

				.setSimulatorBeforeControllers((period, gsc, coc, _, ef, mode) -> {
					if (mode != EssMode.LIMIT_CHARGE || !modes.contains(mode)) {
						return;
					}

					final var chargePower = coc.surplusChargeTarget().chargePowerLimit(period.time().toLocalDateTime(),
							gsc.goc.ess().totalEnergy(), gsc.ess.getInitialEnergy());

					ef.reserveEssSurplusCharge(chargePower == null //
							? ef.getEssMaxCharge() //
							: period.duration().convertPowerToEnergy(chargePower));
				})//

				.setSimulator((period, gsc, coc, _, ef, mode) -> {
					if (mode != EssMode.LIMIT_CHARGE || !modes.contains(mode)) {
						return;
					}

					final var chargePower = coc.surplusChargeTarget().chargePowerLimit(period.time().toLocalDateTime(),
							gsc.goc.ess().totalEnergy(), gsc.ess.getInitialEnergy());

					ef.commitEss(chargePower == null ? -ef.getSurplus()
							: -min(period.duration().convertPowerToEnergy(chargePower), ef.getSurplus()));
				})//

				.setPostProcessor((_, _, _, finalEf, mode, efAfterLimits) -> {
					if (mode != EssMode.LIMIT_CHARGE || !modes.contains(mode)) {
						return mode;
					}

					final var delayChargeEf = EnergyFlow.Model.copyOf(efAfterLimits);
					delayChargeEf.commitEss(-min(0, delayChargeEf.getSurplus()));

					return finalEf.getEss() == delayChargeEf.solve().getEss() //
							? EssMode.DELAY_CHARGE //
							: mode;
				})//

				.build();
	}

	private EnergyScheduler() {
	}
}
