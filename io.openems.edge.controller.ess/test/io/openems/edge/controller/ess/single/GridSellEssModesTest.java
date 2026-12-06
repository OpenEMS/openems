package io.openems.edge.controller.ess.single;

import static io.openems.edge.energy.api.simulation.periods.PeriodDuration.QUARTER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.google.common.collect.ImmutableList;

import io.openems.edge.common.sum.DummySum;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.periods.PeriodData;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.test.DummyHybridEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class GridSellEssModesTest {

	@Nested
	class IsModeTest {

		@ParameterizedTest
		@CsvSource({ //
				"DELAY_CHARGE, true", //
				"LIMIT_CHARGE, false", //
				"DISCHARGE_CONSUMPTION, true", //
				"DISCHARGE_TO_GRID, true", //
				"BALANCING, false", //
				"CHARGE_FROM_GRID_50, false" //
		})
		void shouldIdentifyMode_whenModeIsProvided(EssMode mode, boolean expected) {
			assertEquals(expected, GridSellEssModes.isMode(mode));
		}
	}

	@Nested
	class ResolveSetPointTest {

		@ParameterizedTest
		@CsvSource({ //
				"3000, 3000", //
				"-3000, 0" //
		})
		void shouldPreventEssCharging_whenDelayCharge(int gridPower, int expectedPower) {
			final var ess = new DummyManagedSymmetricEss("ess0").withActivePower(0);

			final var result = GridSellEssModes.resolveSetPoint(EssMode.DELAY_CHARGE, ess,
					new DummySum().withGridActivePower(gridPower), new PowerFlow(), false);

			assertEquals(new PowerFlow.SetPoint(EssMode.DELAY_CHARGE, expectedPower), result);
		}

		@ParameterizedTest
		@CsvSource({ //
				"3000, 3000", //
				"-1000, 2000" //
		})
		void shouldPreventEssCharging_whenDelayChargeOnHybridEss(int gridPower, int expectedPower) {
			final var ess = new DummyHybridEss("ess0").withActivePower(0).withDcDischargePower(-2000);

			final var result = GridSellEssModes.resolveSetPoint(EssMode.DELAY_CHARGE, ess,
					new DummySum().withGridActivePower(gridPower), new PowerFlow(), false);

			assertEquals(new PowerFlow.SetPoint(EssMode.DELAY_CHARGE, expectedPower), result);
		}

		@ParameterizedTest
		@CsvSource({ //
				"DISCHARGE_CONSUMPTION, 3000, 0, 3000", //
				"DISCHARGE_CONSUMPTION, -3000, 5000, 2000", //
				"DISCHARGE_TO_GRID, 3000, 0, 8000", //
				"DISCHARGE_TO_GRID, -3000, 5000, 5000" //
		})
		void shouldSupplyConsumptionOrExportAdditionalPower_whenDischargeMode(EssMode mode, int gridPower,
				int production, int expectedPower) {
			final var sum = new DummySum().withGridActivePower(gridPower).withProductionActivePower(production);

			final var result = GridSellEssModes.resolveSetPoint(mode,
					new DummyManagedSymmetricEss("ess0").withActivePower(0), sum, new PowerFlow(), true);

			assertEquals(new PowerFlow.SetPoint(mode, expectedPower), result);
		}

		@ParameterizedTest
		@EnumSource(value = EssMode.class, names = { "DISCHARGE_CONSUMPTION", "DISCHARGE_TO_GRID" })
		void shouldChargeInsteadOfDischarging_whenProductionExceedsExportLimit(EssMode mode) {
			final var sum = new DummySum().withGridActivePower(-3000).withProductionActivePower(5000);
			final var powerFlow = new PowerFlow().withLimit(EssMode.GRID_SELL_LIMIT,
					new EssController.Limit.LessOrEquals(-2000));

			final var result = GridSellEssModes.resolveSetPoint(mode,
					new DummyManagedSymmetricEss("ess0").withActivePower(0), sum, powerFlow, true);

			assertEquals(new PowerFlow.SetPoint(EssMode.GRID_SELL_LIMIT, -2000), result);
		}

		@Test
		void shouldReturnNoSetPoint_whenDischargeToGridIsNotAllowed() {
			assertNull(GridSellEssModes.resolveSetPoint(EssMode.DISCHARGE_TO_GRID, new DummyManagedSymmetricEss("ess0"),
					new DummySum(), new PowerFlow(), false));
		}

		@ParameterizedTest
		@EnumSource(value = EssMode.class, names = { "DELAY_CHARGE", "DISCHARGE_CONSUMPTION", "DISCHARGE_TO_GRID" })
		void shouldReturnNoSetPoint_whenMeasurementsAreMissing(EssMode mode) {
			assertNull(GridSellEssModes.resolveSetPoint(mode, new DummyManagedSymmetricEss("ess0"), new DummySum(),
					new PowerFlow(), true));
		}
	}

	@Nested
	class SimulateTest {

		@ParameterizedTest
		@CsvSource({ //
				"0, 750, 750", //
				"1500, 500, 0" //
		})
		void shouldDischargeButNotCharge_whenDelayCharge(int productionEnergy, int consumptionEnergy,
				int expectedEnergy) {
			final var ef = new EnergyFlow.Model(productionEnergy, consumptionEnergy, 2500, 2500, 10000, 3750);

			GridSellEssModes.simulate(EssMode.DELAY_CHARGE, null, ef);

			assertEquals(expectedEnergy, ef.solve().getEss());
		}

		@ParameterizedTest
		@CsvSource({ //
				"DISCHARGE_CONSUMPTION, 0, 750, 750", //
				"DISCHARGE_CONSUMPTION, 1250, 500, 500", //
				"DISCHARGE_TO_GRID, 0, 750, 2000", //
				"DISCHARGE_TO_GRID, 1250, 500, 1250" //
		})
		void shouldDischarge_whenDischargeMode(EssMode mode, int productionEnergy, int consumptionEnergy,
				int expectedEnergy) {
			final var ef = new EnergyFlow.Model(productionEnergy, consumptionEnergy, 2500, 2500, 10000, 3750);

			GridSellEssModes.simulate(mode, period(QUARTER), ef);

			assertEquals(expectedEnergy, ef.solve().getEss());
		}

		@ParameterizedTest
		@EnumSource(value = EssMode.class, names = { "DISCHARGE_CONSUMPTION", "DISCHARGE_TO_GRID" })
		void shouldChargeInsteadOfDischarge_whenGridSellLimitRequiresIt(EssMode mode) {
			final var ef = new EnergyFlow.Model(1250, 500, 2500, 2500, 10000, 250);

			GridSellEssModes.simulate(mode, period(QUARTER), ef);

			assertEquals(-500, ef.solve().getEss());
			assertEquals(-250, ef.solve().getGrid());
		}

	}

	@Nested
	class PostProcessTest {

		@ParameterizedTest
		@CsvSource({ //
				"DISCHARGE_CONSUMPTION, 0, 750, 750" //
		})
		void shouldPostProcessToDelayCharge_whenSameEssSetPoint(EssMode mode, int production, int consumption,
				int finalEnergy) {
			final var efAfterLimits = new EnergyFlow.Model(production, consumption, 2500, 2500, 10000, 3750);
			final var finalEf = mock(EnergyFlow.class);
			when(finalEf.getEss()).thenReturn(finalEnergy);

			final var result = GridSellEssModes.postProcess(mode, finalEf, efAfterLimits);

			assertEquals(EssMode.DELAY_CHARGE, result);
		}

		@ParameterizedTest
		@CsvSource({ //
				"DISCHARGE_CONSUMPTION, 1250, 500, 500" //
		})
		void shouldKeepSelectedMode_whenDelayChargeWouldChangeEssEnergy(EssMode mode, int production, int consumption,
				int finalEnergy) {
			final var efAfterLimits = new EnergyFlow.Model(production, consumption, 2500, 2500, 10000, 3750);
			final var finalEf = mock(EnergyFlow.class);
			when(finalEf.getEss()).thenReturn(finalEnergy);

			final var result = GridSellEssModes.postProcess(mode, finalEf, efAfterLimits);

			assertEquals(mode, result);
		}

		@Test
		void shouldKeepBalancing_whenDelayChargeWouldProduceSameEssEnergy() {
			final var efAfterLimits = new EnergyFlow.Model(1500, 0, 2500, 2500, 10000, 3750);
			final var finalEf = mock(EnergyFlow.class);
			when(finalEf.getEss()).thenReturn(0);

			final var result = GridSellEssModes.postProcess(EssMode.BALANCING, finalEf, efAfterLimits);

			assertEquals(EssMode.BALANCING, result);
		}
	}

	private static GlobalOptimizationContext.Period period(PeriodDuration duration) {
		final var data = PeriodData.builder().build();
		return switch (duration) {
		case QUARTER ->
			new GlobalOptimizationContext.Period.Quarter(0, DummyGlobalOptimizationContext.TIME, null, data);
		case HOUR -> new GlobalOptimizationContext.Period.Hour(0, DummyGlobalOptimizationContext.TIME, null, data,
				ImmutableList.of());
		};
	}
}
