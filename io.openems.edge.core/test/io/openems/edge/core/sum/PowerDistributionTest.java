package io.openems.edge.core.sum;

import static io.openems.edge.core.sum.PowerDistribution.EMPTY;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

public class PowerDistributionTest {

	@Test
	void testEmpty() {
		// Missing Grid channel or invalid data (negative production) yield EMPTY
		assertEquals(EMPTY, PowerDistribution.of(null, null, null, null));
		assertEquals(EMPTY, PowerDistribution.of(0, -1, null, 0));
		assertEquals(EMPTY, PowerDistribution.of(0, null, -1, 0));
		assertEquals(EMPTY, PowerDistribution.of(0, Integer.MAX_VALUE, Integer.MAX_VALUE, 0));
	}

	@Test
	void testZeroConsumption() {
		// Consumption exactly 0 is valid: all Production goes to the Grid
		assertDistribution(//
				in -> in //
						.grid(-1000) //
						.productionAc(1000) //
						.ess(0),
				out -> out //
						.productionToGrid(1000));

		// Missing Production meter; ESS discharge exactly covers Grid-Sell,
		// so the export is attributed to the ESS
		assertDistribution(//
				in -> in //
						.grid(-500) //
						.ess(500),
				out -> out //
						.gridToEss(-500));
	}

	@Test
	void testGridBuyOnlyToConsumption() {
		// Only Grid-Buy, no PV/ESS channels:
		// All of it goes to the consumption, the other flows stay null
		assertDistribution(//
				in -> in //
						.grid(1000),
				out -> out //
						.productionToConsumption(null) //
						.productionToGrid(null) //
						.productionToEss(null) //
						.gridToConsumption(1000) //
						.essToConsumption(null) //
						.gridToEss(null));
	}

	@Test
	void testGridSellOnlyAttributedToUnmeasuredProduction() {
		// Only Grid-Sell, no other channels: the export is attributed to the
		// (unmeasured) Production
		assertDistribution(//
				in -> in //
						.grid(-1000),
				out -> out //
						.productionToGrid(1000));
	}

	@Test
	void testNegativeConsumptionAttributedToUnmeasuredProduction() {
		// Negative consumption means there is unmeasured production: the deficit
		// is attributed to the Production and the consumption is clamped to 0
		assertDistribution(//
				in -> in //
						.grid(-5000) //
						.productionAc(1000),
				out -> out //
						.productionToGrid(5000));

		// ESS discharge covers part of the Grid-Sell, the rest is unmeasured production
		assertDistribution(//
				in -> in //
						.grid(-3000) //
						.productionAc(1000) //
						.ess(500),
				out -> out //
						.productionToGrid(2500) //
						.gridToEss(-500));

		// Missing Production meter: ESS discharge and unmeasured production cover
		// the Grid-Sell
		assertDistribution(//
				in -> in //
						.grid(-600) //
						.ess(500),
				out -> out //
						.productionToGrid(100) //
						.gridToEss(-500));
	}

	@Test
	void testPartialInputChannels() {
		// Grid-Buy and Production, but no ESS channel: ESS defaults to 0.
		// Production serves Consumption; Grid-Buy serves the rest
		assertDistribution(//
				in -> in //
						.grid(1000) //
						.productionAc(2000),
				out -> out //
						.productionToConsumption(2000) //
						.gridToConsumption(1000));

		// Grid-Buy and ESS discharge, but no Production channel: Production defaults to
		// 0. Grid-Buy and ESS discharge serve Consumption
		assertDistribution(//
				in -> in //
						.grid(1000) //
						.ess(500),
				out -> out //
						.gridToConsumption(1000) //
						.essToConsumption(500));

		// Grid-Sell and Production, but no ESS channel: the export is not
		// attributed to the ESS
		assertDistribution(//
				in -> in //
						.grid(-500) //
						.productionAc(1000),
				out -> out //
						.productionToConsumption(500) //
						.productionToGrid(500));
	}

	@Test
	void testSellWithDischargeExportAttributedToEss() {
		// PV production and ESS discharging to grid:
		// PV serves the consumption first, Grid-Sell is attributed to the ESS
		assertDistribution(//
				in -> in //
						.grid(-1000) //
						.productionAc(2000) //
						.ess(500),
				out -> out //
						.productionToConsumption(1500) //
						.productionToGrid(500) //
						.gridToEss(-500));
	}

	@Test
	void testDischargeAndGridBuyServeConsumption() {
		// PV covers the consumption; remaining 1.5 kW consumption comes from
		// Grid-Buy (1 kW) and ESS discharge (500 W)
		assertDistribution(//
				in -> in //
						.grid(1000) //
						.productionAc(2000) //
						.ess(500),
				out -> out //
						.productionToConsumption(2000) //
						.gridToConsumption(1000) //
						.essToConsumption(500));
	}

	@Test
	void testChargeCaseConsumptionFromProductionFirst() {
		// PV production serves consumption; Grid-Buy serves the rest and charges ESS
		assertDistribution(//
				in -> in //
						.grid(1000) //
						.productionAc(2000) //
						.ess(-500),
				out -> out //
						.productionToConsumption(2000) //
						.gridToConsumption(500) //
						.gridToEss(500));
	}

	@Test
	void testConsumptionServedFromProductionFirst() {
		// Grid-Buy (5.7 kW) and PV (1.2 kW) serve the Consumption (3 kW) and charge
		// the ESS (3.9 kW): Production serves the Consumption first, Grid-Buy covers
		// the remaining Consumption and charges the ESS
		assertDistribution(//
				in -> in //
						.grid(5700) //
						.productionAc(1200) //
						.ess(-3900),
				out -> out //
						.productionToConsumption(1200) //
						.gridToConsumption(1800) //
						.gridToEss(3900));
	}

	@Test
	void testSellAndChargeFromProduction() {
		// Grid-Sell while ESS charges: Production serves Consumption, charges
		// the ESS and the rest goes to the Grid.
		assertDistribution(//
				in -> in //
						.grid(-1000) //
						.productionAc(5000) //
						.ess(-2000),
				out -> out //
						.productionToConsumption(2000) //
						.productionToEss(2000) //
						.productionToGrid(1000));
	}

	@Test
	void testHybridDcPvChargesEssFirst() {
		// Hybrid inverter: DC-PV (productionDc) physically charges the ESS first;
		// the remaining production goes through the AC stage.
		// DC-PV 3 kW charges the ESS (2 kW), AC-PV 1 kW plus surplus DC serve the
		// consumption (3 kW), Grid-Buy covers the rest
		assertDistribution(//
				in -> in //
						.grid(1000) //
						.productionAc(1000) //
						.productionDc(3000) //
						.ess(-2000),
				out -> out //
						.productionToConsumption(2000) //
						.productionToEss(2000) //
						.gridToConsumption(1000));

		// DC-PV exceeds the ESS charge need: the surplus is exported via the AC stage
		assertDistribution(//
				in -> in //
						.grid(-3000) //
						.productionAc(0) //
						.productionDc(5000) //
						.ess(-2000),
				out -> out //
						.productionToEss(2000) //
						.productionToGrid(3000));

		// Grid charges the remaining ESS need after DC-PV
		assertDistribution(//
				in -> in //
						.grid(2000) //
						.productionAc(1000) //
						.productionDc(1000) //
						.ess(-3000),
				out -> out //
						.productionToConsumption(1000) //
						.productionToEss(1000) //
						.gridToEss(2000));
	}

	@Test
	void testDischargeExportAttributedToEss() {
		// Consumption is served from Production and ESS discharge.
		// ESS discharges to Grid-Sell.
		assertDistribution(//
				in -> in //
						.grid(-300) //
						.productionAc(1000) //
						.ess(800),
				out -> out //
						.productionToConsumption(1000) //
						.essToConsumption(500) //
						.gridToEss(-300));
	}

	/**
	 * Asserts that {@link PowerDistribution#of(Integer, Integer, Integer, Integer)}
	 * with the given input channels produces the expected distribution.
	 *
	 * @param input    the input channels (grid/productionAc/productionDc/ess active
	 *                 power)
	 * @param expected the expected flows; unset flows default to 0
	 */
	private static void assertDistribution(Consumer<Input> input, Consumer<Output> expected) {
		var in = new Input();
		input.accept(in);
		var out = new Output();
		expected.accept(out);
		assertEquals(out.build(), PowerDistribution.of(in.grid, in.productionAc, in.productionDc, in.ess));
	}

	/** Input channels for {@link #assertDistribution(Consumer, Consumer)}. */
	private static class Input {
		private Integer grid;
		private Integer productionAc;
		private Integer productionDc;
		private Integer ess;

		Input grid(Integer value) {
			this.grid = value;
			return this;
		}

		Input productionAc(Integer value) {
			this.productionAc = value;
			return this;
		}

		Input productionDc(Integer value) {
			this.productionDc = value;
			return this;
		}

		Input ess(Integer value) {
			this.ess = value;
			return this;
		}
	}

	/** Builds an expected {@link PowerDistribution}; unset flows default to 0. */
	private static class Output {
		private Integer productionToConsumption = 0;
		private Integer productionToGrid = 0;
		private Integer productionToEss = 0;
		private Integer gridToConsumption = 0;
		private Integer essToConsumption = 0;
		private Integer gridToEss = 0;

		Output productionToConsumption(Integer value) {
			this.productionToConsumption = value;
			return this;
		}

		Output productionToGrid(Integer value) {
			this.productionToGrid = value;
			return this;
		}

		Output productionToEss(Integer value) {
			this.productionToEss = value;
			return this;
		}

		Output gridToConsumption(Integer value) {
			this.gridToConsumption = value;
			return this;
		}

		Output essToConsumption(Integer value) {
			this.essToConsumption = value;
			return this;
		}

		Output gridToEss(Integer value) {
			this.gridToEss = value;
			return this;
		}

		PowerDistribution build() {
			return new PowerDistribution(this.productionToConsumption, this.productionToGrid, this.productionToEss,
					this.gridToConsumption, this.essToConsumption, this.gridToEss);
		}
	}
}
