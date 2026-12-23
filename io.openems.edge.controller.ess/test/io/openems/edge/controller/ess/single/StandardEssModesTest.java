package io.openems.edge.controller.ess.single;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.openems.edge.common.sum.DummySum;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.test.DummyHybridEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class StandardEssModesTest {

	@Nested
	class IsModeTest {

		@ParameterizedTest
		@CsvSource({ //
				"ZERO, true", //
				"GRID_BUY_LIMIT, true", //
				"GRID_SELL_LIMIT, true", //
				"BALANCING, false", //
				"DELAY_DISCHARGE, false", //
				"DELAY_CHARGE, false", //
				"CHARGE_FROM_GRID_25, false", //
				"DISCHARGE_TO_GRID, false" //
		})
		void shouldIdentifyMode_whenModeIsProvided(EssMode mode, boolean expected) {
			assertEquals(expected, StandardEssModes.isMode(mode));
		}
	}

	@Nested
	class ResolveSetPointTest {

		@Test
		void shouldReturnZero_whenNonHybridEss() {
			final var result = StandardEssModes.resolveSetPoint(EssMode.ZERO, new DummyManagedSymmetricEss("ess0"),
					new DummySum(), new PowerFlow());

			assertEquals(new PowerFlow.SetPoint(EssMode.ZERO, 0), result);
		}

		@Test
		void shouldAccountForDcPower_whenHybridEss() {
			final var ess = new DummyHybridEss("ess0").withActivePower(1500).withDcDischargePower(1000);

			final var result = StandardEssModes.resolveSetPoint(EssMode.ZERO, ess, new DummySum(), new PowerFlow());

			assertEquals(new PowerFlow.SetPoint(EssMode.ZERO, 500), result);
		}

		@Test
		void shouldReturnNoSetPoint_whenHybridEssValuesAreMissing() {
			final var result = StandardEssModes.resolveSetPoint(EssMode.ZERO, new DummyHybridEss("ess0"),
					new DummySum(), new PowerFlow());

			assertNull(result);
		}

		@Test
		void shouldReturnGridBuyLimit_whenGridBuyLimit() {
			final var powerFlow = new PowerFlow().withLimit(EssMode.GRID_BUY_LIMIT,
					new EssController.Limit.GreaterOrEquals(-820));

			final var result = StandardEssModes.resolveSetPoint(EssMode.GRID_BUY_LIMIT,
					new DummyManagedSymmetricEss("ess0"), new DummySum(), powerFlow);

			assertEquals(new PowerFlow.SetPoint(EssMode.GRID_BUY_LIMIT, -820), result);
		}

		@Test
		void shouldExportProduction_whenGridSellLimit() {
			final var ess = new DummyManagedSymmetricEss("ess0").withActivePower(500);
			final var sum = new DummySum().withGridActivePower(-1000).withProductionActivePower(3000);

			final var result = StandardEssModes.resolveSetPoint(EssMode.GRID_SELL_LIMIT, ess, sum, new PowerFlow());

			assertEquals(new PowerFlow.SetPoint(EssMode.GRID_SELL_LIMIT, 2500), result);
		}

		@Test
		void shouldReturnNoSetPoint_whenEssActivePowerMissing() {
			final var sum = new DummySum().withGridActivePower(-1000).withProductionActivePower(3000);

			assertNull(StandardEssModes.resolveSetPoint(EssMode.GRID_SELL_LIMIT, new DummyManagedSymmetricEss("ess0"),
					sum, new PowerFlow()));
		}

		@Test
		void shouldReturnNoSetPoint_whenGridActivePowerMissing() {
			final var ess = new DummyManagedSymmetricEss("ess0").withActivePower(500);

			assertNull(StandardEssModes.resolveSetPoint(EssMode.GRID_SELL_LIMIT, ess,
					new DummySum().withProductionActivePower(3000), new PowerFlow()));
		}

		@Test
		void shouldRejectMode_whenNoStandardEssMode() {
			assertThrows(IllegalArgumentException.class, () -> StandardEssModes.resolveSetPoint(EssMode.BALANCING,
					new DummyManagedSymmetricEss("ess0"), new DummySum(), new PowerFlow()));
		}
	}

	@Nested
	class SimulateTest {

		@Test
		void shouldSupplyConsumptionFromGrid_whenZero() {
			final var ef = new EnergyFlow.Model(0, 750, 2500, 2500, 4000, 4750);

			StandardEssModes.simulate(EssMode.ZERO, null, null, ef);

			assertEquals(0, ef.solve().getEss());
			assertEquals(750, ef.solve().getGrid());
		}

		@Test
		void shouldChargeWithRemainingGridPower_whenGridBuyLimit() {
			final var goc = DummyGlobalOptimizationContext.fromHandlers();
			final var ef = new EnergyFlow.Model(0, 2000, 2500, 2500, 4000, 4750);

			StandardEssModes.simulate(EssMode.GRID_BUY_LIMIT, goc.periods().getFirst(), GlobalScheduleContext.from(goc),
					ef);

			assertEquals(4000, ef.solve().getGrid());
			assertEquals(-2000, ef.solve().getEss());
		}

		@Test
		void shouldExportProductionAndSupplyConsumptionFromBattery_whenGridSellLimit() {
			final var ef = new EnergyFlow.Model(1500, 750, 2500, 2500, 4000, 4750);

			StandardEssModes.simulate(EssMode.GRID_SELL_LIMIT, null, null, ef);

			assertEquals(750, ef.solve().getEss());
			assertEquals(-1500, ef.solve().getGrid());
		}
	}

	@Nested
	class PostProcessTest {

		@Test
		void shouldPostProcessToGridSellLimit_whenExportReachesLimit() {
			final var result = StandardEssModes.postProcess(EssMode.BALANCING, -1000, 4000, 1000);

			assertEquals(EssMode.GRID_SELL_LIMIT, result);
		}

		@Test
		void shouldPostProcessToGridBuyLimit_whenImportReachesLimit() {
			final var result = StandardEssModes.postProcess(EssMode.BALANCING, 1000, 1000, 4000);

			assertEquals(EssMode.GRID_BUY_LIMIT, result);
		}

		@Test
		void shouldKeepSelectedMode_whenGridLimitsAreNotReached() {
			final var result = StandardEssModes.postProcess(EssMode.BALANCING, 500, 1000, 1000);

			assertEquals(EssMode.BALANCING, result);
		}
	}
}
