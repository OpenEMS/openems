package io.openems.edge.core.sum;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static java.lang.Math.clamp;
import static java.lang.Math.max;
import static java.lang.Math.min;

import io.openems.edge.common.sum.Sum;

/**
 * Calculates power distribution.
 */
public record PowerDistribution(//
		Integer productionToConsumption, /* positive */
		Integer productionToGrid, /* positive */
		Integer productionToEss, /* positive */
		Integer gridToConsumption, /* positive */
		Integer essToConsumption, /* positive */
		Integer gridToEss /* discharge-to-grid negative, charge-from-grid positive */
) {

	public static final PowerDistribution EMPTY = new PowerDistribution(null, null, null, null, null, null);

	/**
	 * Creates a {@link PowerDistribution}.
	 *
	 * @param gridRaw      the gridActivePower; possibly null
	 * @param productionAc the productionAcActivePower; possibly null
	 * @param productionDc the productionDcActualPower; possibly null
	 * @param ess          the essDcDischargePower; possibly null
	 * @return a {@link PowerDistribution}; possibly {@link PowerDistribution#EMPTY}
	 */
	public static PowerDistribution of(Integer gridRaw, Integer productionAc, Integer productionDc, Integer ess) {
		if (gridRaw == null) {
			return EMPTY;
		}
		final var grid = gridRaw.intValue();
		if (productionAc == null && productionDc == null && ess == null) {
			// Only the Grid channel is measured
			return grid >= 0 //
					? /* Grid-Buy to Consumption */ new PowerDistribution(null, null, null, grid, null, null) //
					: /* Grid-Sell covered by unmeasured Production */ of(grid, -grid, 0, 0);
		}
		return of(grid, //
				productionAc != null ? productionAc : 0, //
				productionDc != null ? productionDc : 0, //
				ess != null ? ess : 0);
	}

	private static PowerDistribution of(int grid, int productionAc, int productionDc, int ess) {
		var production = productionAc + productionDc;
		if (productionAc < 0 || productionDc < 0 || production < 0) { // invalid data, incl. int overflow
			return EMPTY;
		}
		var consumption = ess + grid + production;
		if (consumption < 0) {
			// Negative consumption means there is unmeasured production: attribute
			// the deficit to the production and clamp the consumption to 0
			production -= consumption;
			if (production < 0) { // invalid data
				return EMPTY;
			}
			consumption = 0;
		}

		// DC stage (hybrid inverter): DC-PV physically charges the ESS first
		final var productionDcToEss = ess < 0 //
				? /* charge */ clamp(productionDc, 0, -ess) //
				: /* discharge/idle */ 0;
		final var productionAfterDcStage = production - productionDcToEss;
		final var remainingEssCharge = ess < 0 //
				? /* charge */ -ess - productionDcToEss //
				: 0;

		// AC stage: remaining production serves consumption first, then the remaining
		// ESS charge
		final var productionToConsumption = min(productionAfterDcStage, consumption);
		final var essToConsumption = ess > 0 //
				? /* discharge */ min(ess, consumption - productionToConsumption) //
				: /* charge */ 0;
		final var productionAfterDcStageToEss = ess < 0 //
				? /* charge */ min(productionAfterDcStage - productionToConsumption, remainingEssCharge) //
				: /* discharge/idle */ 0;
		final var productionToEss = productionDcToEss + productionAfterDcStageToEss;
		final var productionToGrid = max(0, production - productionToConsumption - productionToEss);

		final var gridToConsumption = max(0, consumption - essToConsumption - productionToConsumption);
		final var gridToEss = grid - gridToConsumption + productionToGrid;

		return new PowerDistribution(productionToConsumption, productionToGrid, productionToEss, gridToConsumption,
				essToConsumption, gridToEss);
	}

	protected void updateChannels(SumImpl sum) {
		// Power
		setValue(sum, Sum.ChannelId.PRODUCTION_TO_CONSUMPTION_POWER, this.productionToConsumption);
		setValue(sum, Sum.ChannelId.PRODUCTION_TO_GRID_POWER, this.productionToGrid);
		setValue(sum, Sum.ChannelId.PRODUCTION_TO_ESS_POWER, this.productionToEss);
		setValue(sum, Sum.ChannelId.GRID_TO_CONSUMPTION_POWER, this.gridToConsumption);
		setValue(sum, Sum.ChannelId.ESS_TO_CONSUMPTION_POWER, this.essToConsumption);
		setValue(sum, Sum.ChannelId.GRID_TO_ESS_POWER, this.gridToEss);

		// Energy
		sum.calculateProductionToConsumptionEnergy.update(this.productionToConsumption);
		sum.calculateProductionToGridEnergy.update(this.productionToGrid);
		sum.calculateProductionToEssEnergy.update(this.productionToEss);
		sum.calculateGridToConsumptionEnergy.update(this.gridToConsumption);
		sum.calculateEssToConsumptionEnergy.update(this.essToConsumption);
		if (this.gridToEss == null) {
			sum.calculateGridToEssEnergy.update(null);
			sum.calculateEssToGridEnergy.update(null);
		} else if (this.gridToEss > 0) {
			sum.calculateGridToEssEnergy.update(this.gridToEss);
			sum.calculateEssToGridEnergy.update(0);
		} else {
			sum.calculateGridToEssEnergy.update(0);
			sum.calculateEssToGridEnergy.update(-this.gridToEss);
		}
	}
}
