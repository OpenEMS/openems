package io.openems.edge.controller.ess.single;

import static java.lang.Math.max;
import static java.lang.Math.min;

import io.openems.edge.common.sum.Sum;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.ess.api.HybridEss;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssMode;

final class GridSellEssModes {

	static final int DISCHARGE_TO_GRID_POWER_W = 5000;

	static boolean isMode(EssMode mode) {
		return switch (mode) {
		case DELAY_CHARGE, //
				DISCHARGE_CONSUMPTION, //
				DISCHARGE_TO_GRID //
			-> true;

		default -> false;
		};
	}

	public static PowerFlow.SetPoint resolveSetPoint(//
			EssMode mode, //
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow, //
			boolean isDischargeToGridAllowed) {

		return switch (mode) {
		case DELAY_CHARGE //
			-> resolveDelayChargeSetPoint(ess, sum, powerFlow);

		case DISCHARGE_CONSUMPTION //
			-> resolveDischargeConsumptionSetPoint(ess, sum, powerFlow);

		case DISCHARGE_TO_GRID //
		-> {
			if (!isDischargeToGridAllowed) {
				yield null;
			}

			yield resolveDischargeToGridSetPoint(ess, sum, powerFlow);
		}

		default //
			-> throw new IllegalArgumentException("Unsupported Grid-Sell ESS mode: " + mode);
		};
	}

	private static PowerFlow.SetPoint resolveDelayChargeSetPoint(//
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow) {

		final Integer gridActivePower = sum.getGridActivePower().get();
		final Integer essActivePower = ess.getActivePower().get();

		if (gridActivePower == null || essActivePower == null) {
			return null;
		}

		final int balancingSetPoint = gridActivePower + essActivePower;

		final int delayChargeSetPoint = switch (ess) {
		case HybridEss e -> max(0, essActivePower - e.getDcDischargePower().orElse(0));

		default -> 0;
		};

		// Allow discharging ESS
		final int setPointValue = Math.max(delayChargeSetPoint, balancingSetPoint);

		return powerFlow.applyLimits(EssMode.DELAY_CHARGE, setPointValue);
	}

	private static PowerFlow.SetPoint resolveDischargeConsumptionSetPoint(//
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow) {

		final Integer gridActivePower = sum.getGridActivePower().get();
		final Integer essActivePower = ess.getActivePower().get();
		final Integer productionActivePower = sum.getProductionActivePower().get();

		if (gridActivePower == null || essActivePower == null || productionActivePower == null) {
			return null;
		}

		final int balancingSetPoint = gridActivePower + essActivePower;

		final int setPointValue = balancingSetPoint + productionActivePower;

		return powerFlow.applyLimits(EssMode.DISCHARGE_CONSUMPTION, setPointValue);
	}

	private static PowerFlow.SetPoint resolveDischargeToGridSetPoint(//
			ManagedSymmetricEss ess, //
			Sum sum, //
			PowerFlow powerFlow) {

		final Integer essActivePower = ess.getActivePower().get();
		final Integer gridActivePower = sum.getGridActivePower().get();

		if (essActivePower == null || gridActivePower == null) {
			return null;
		}

		final int realGridPower = gridActivePower + essActivePower;

		final int targetDischargePower = DISCHARGE_TO_GRID_POWER_W + max(0, realGridPower);

		return powerFlow.applyLimits(EssMode.DISCHARGE_TO_GRID, targetDischargePower);
	}

	public static void simulate(//
			EssMode mode, //
			GlobalOptimizationContext.Period period, //
			EnergyFlow.Model ef) {

		switch (mode) {
		case DELAY_CHARGE //
			-> simulateDelayCharge(ef);

		case DISCHARGE_CONSUMPTION //
			-> simulateDischargeConsumption(ef);

		case DISCHARGE_TO_GRID //
			-> simulateDischargeToGrid(period, ef);

		default -> throw new IllegalArgumentException("Unsupported Grid-Sell ESS mode: " + mode);
		}
	}

	private static void simulateDelayCharge(EnergyFlow.Model ef) {
		ef.commitEss(-min(0, ef.getSurplus()));
	}

	private static void simulateDischargeConsumption(EnergyFlow.Model ef) {
		ef.commitEss(ef.getConsumption());
	}

	private static void simulateDischargeToGrid(//
			GlobalOptimizationContext.Period period, //
			EnergyFlow.Model ef) {

		final int dischargeEnergy = period.duration().convertPowerToEnergy(DISCHARGE_TO_GRID_POWER_W);

		final int target = max(0, -ef.getSurplus()) + dischargeEnergy;

		ef.commitEss(target);
	}

	static EssMode postProcess(//
			EssMode mode, //
			EnergyFlow finalEf, //
			EnergyFlow.Model efAfterLimits) {

		if (mode != EssMode.DISCHARGE_CONSUMPTION) {
			return mode;
		}

		final var delayChargeEf = EnergyFlow.Model.copyOf(efAfterLimits);
		simulateDelayCharge(delayChargeEf);

		return finalEf.getEss() == delayChargeEf.solve().getEss() //
				? EssMode.DELAY_CHARGE //
				: mode;
	}

	private GridSellEssModes() {
	}
}