package io.openems.edge.energy.optimizer;

import static com.google.common.base.Preconditions.checkArgument;

public final class EssChargingEfficiency {

	private EssChargingEfficiency() {
	}

	/**
	 * Calculates the additional input-energy factor caused by charging losses.
	 *
	 * <p>
	 * The model uses a known reference round-trip efficiency at a given C-rate. We
	 * assume equal charging and discharging efficiency and scale the charging
	 * losses linearly with the C-rate. This approximates the effect of increasing
	 * resistive losses while accounting for the shorter charging time at higher
	 * power.
	 *
	 * @param chargePowerW                 actual ESS charging power in watts
	 * @param essCapacityWh                total ESS capacity in watt-hours
	 * @param referenceCRate               C-rate at which the reference efficiency
	 *                                     is specified
	 * @param referenceRoundTripEfficiency round-trip efficiency at the reference
	 *                                     C-rate
	 * @return factor by which grid energy used for charging is multiplied
	 */
	public static double calculateEfficiencyFactor(//
			double chargePowerW, //
			double essCapacityWh, //
			double referenceCRate, //
			double referenceRoundTripEfficiency) {
		checkArgument(chargePowerW >= 0, "chargePowerW must not be negative");
		checkArgument(essCapacityWh > 0, "essCapacityWh must be positive");
		checkArgument(referenceCRate > 0, "referenceCRate must be positive");
		checkArgument(referenceRoundTripEfficiency > 0 && referenceRoundTripEfficiency <= 1,
				"referenceRoundTripEfficiency must be between 0 and 1");

		if (chargePowerW == 0) {
			return 1.0;
		}

		final double cRate = chargePowerW / essCapacityWh;

		// Assume equal charging and discharging efficiency.
		final double referenceChargeEfficiency = Math.sqrt(referenceRoundTripEfficiency);

		final double referenceLoss = 1.0 - referenceChargeEfficiency;

		// Charging loss per stored Wh increases linearly with C-rate.
		final double loss = referenceLoss * cRate / referenceCRate;

		final double efficiency = 1.0 - loss;

		if (efficiency <= 0) {
			throw new IllegalArgumentException("Charging power is too high for the configured efficiency model");
		}

		// Convert efficiency into the required input-energy factor.
		return 1.0 / efficiency;
	}

	/**
	 * Calculates the additional input-energy factor from a configured round-trip
	 * efficiency.
	 *
	 * <p>
	 * The whole round-trip loss is assigned to the energy charged from the grid,
	 * independent of the charge power.
	 *
	 * @param roundTripEfficiency round-trip efficiency in [%] (AC to AC)
	 * @return factor by which grid energy used for charging is multiplied
	 */
	public static double calculateEfficiencyFactor(int roundTripEfficiency) {
		checkArgument(roundTripEfficiency > 0 && roundTripEfficiency <= 100,
				"roundTripEfficiency must be between 1 and 100");
		return 100.0 / roundTripEfficiency;
	}
}