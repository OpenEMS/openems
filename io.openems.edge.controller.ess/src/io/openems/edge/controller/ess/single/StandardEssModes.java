package io.openems.edge.controller.ess.single;

import static java.lang.Math.max;

import com.google.common.annotations.VisibleForTesting;

import io.openems.edge.common.sum.Sum;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.ess.api.HybridEss;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssMode;

final class StandardEssModes {

	static boolean isMode(EssMode mode) {
		return switch (mode) {
		case ZERO, //
				GRID_BUY_LIMIT, //
				FUSE_PROTECTION, //
				GRID_SELL_LIMIT //
			-> true;

		default -> false;
		};
	}

	static PowerFlow.SetPoint resolveSetPoint(//
			EssMode mode, //
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow) {

		return switch (mode) {
		case ZERO //
			-> resolveZeroSetPoint(ess, powerFlow);

		case GRID_BUY_LIMIT, //
				FUSE_PROTECTION //
			-> resolveGridBuyLimitSetPoint(powerFlow);

		case GRID_SELL_LIMIT //
			-> resolveGridSellLimitSetPoint(ess, sum, powerFlow);

		default //
			-> throw new IllegalArgumentException(//
					"Unsupported standard ESS mode: " + mode);
		};
	}

	private static PowerFlow.SetPoint resolveZeroSetPoint(//
			ManagedSymmetricEss ess, //
			PowerFlow powerFlow) {

		final Integer setPointValue = switch (ess) {
		case HybridEss e -> {
			final Integer essActivePower = ess.getActivePower().get();
			final Integer essDcDischargePower = e.getDcDischargePower().get();

			if (essActivePower == null || essDcDischargePower == null) {
				yield null;
			}

			yield max(0, essActivePower - essDcDischargePower);
		}

		default -> 0;
		};

		if (setPointValue == null) {
			return null;
		}

		return powerFlow.applyLimits(EssMode.ZERO, setPointValue);
	}

	private static PowerFlow.SetPoint resolveGridBuyLimitSetPoint(//
			PowerFlow powerFlow) {

		return powerFlow.limitGreaterOrEquals();
	}

	private static PowerFlow.SetPoint resolveGridSellLimitSetPoint(//
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow) {

		final Integer essActivePower = ess.getActivePower().get();
		final Integer gridActivePower = sum.getGridActivePower().get();
		final Integer productionActivePower = sum.getProductionActivePower().get();

		if (essActivePower == null || gridActivePower == null || productionActivePower == null) {
			return null;
		}

		// All production is exported to the grid (ESS discharge to grid is not
		// permitted)
		final int setPointValue = essActivePower + gridActivePower + productionActivePower;

		return powerFlow.applyLimits(EssMode.GRID_SELL_LIMIT, setPointValue);
	}

	static void simulate(//
			EssMode mode, //
			GlobalOptimizationContext.Period period, //
			GlobalScheduleContext gsc, //
			EnergyFlow.Model ef) {

		switch (mode) {
		case ZERO //
			-> ef.commitEss(0);

		case GRID_BUY_LIMIT, //
				FUSE_PROTECTION //
			-> simulateGridBuyLimit(//
					period.duration(), //
					gsc.goc.grid().maxBuyPower(), //
					ef);

		case GRID_SELL_LIMIT //
			-> simulateGridSellLimit(ef);

		default //
			-> throw new IllegalArgumentException("Unsupported standard ESS mode: " + mode);
		}
	}

	static EssMode postProcess(//
			EssMode mode, //
			GlobalOptimizationContext.Period period, //
			GlobalScheduleContext gsc, //
			EnergyFlow ef) {

		final var maxBuyEnergy = period.duration()//
				.convertPowerToEnergy(gsc.goc.grid().maxBuyPower());

		final var maxSellEnergy = period.duration()//
				.convertPowerToEnergy(gsc.goc.grid().maxSellPowerWithBuffer());

		return postProcess(//
				mode, //
				ef.getGrid(), //
				maxBuyEnergy, //
				maxSellEnergy);
	}

	@VisibleForTesting
	static EssMode postProcess(//
			EssMode mode, //
			int grid, //
			int maxBuyEnergy, //
			int maxSellEnergy) {

		if (-grid >= maxSellEnergy) {
			return EssMode.GRID_SELL_LIMIT;
		}

		if (grid >= maxBuyEnergy) {
			return EssMode.GRID_BUY_LIMIT;
		}

		return mode;
	}

	@VisibleForTesting
	static void simulateGridBuyLimit(//
			PeriodDuration duration, //
			int maxBuyPower, //
			EnergyFlow.Model ef) {

		ef.commitGrid(duration.convertPowerToEnergy(maxBuyPower));
	}

	private static void simulateGridSellLimit(EnergyFlow.Model ef) {
		ef.commitEss(ef.getConsumption());
	}

	private StandardEssModes() {
	}
}