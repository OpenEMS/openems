package io.openems.edge.ess.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalTime;
import java.util.Map;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.common.collect.ImmutableList;

import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodData;
import io.openems.edge.energy.api.simulation.periods.Periods;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;

class SurplusChargeTargetTest {

	private static final GlobalOptimizationContext GOC = DummyGlobalOptimizationContext.fromHandlers();

	@Nested
	class FromTest {

		@ParameterizedTest
		@ValueSource(ints = { 0, 1000 })
		void shouldOmitTarget_whenSurplusCannotReachBuffer(int surplus) {
			final var periods = Periods.builder(GOC.environment())//
					.addPeriodIfValid(GOC.startTime(), null, surplus, 0, 100., null)//
					.build();

			final var target = SurplusChargeTarget.from(context(periods));

			assertTrue(target.targetTimeByDay().isEmpty());
		}

		@Test
		void shouldCalculateDailyTargets_whenForecastSpansMultipleDays() {
			final var start = GOC.startTime().withHour(23).withMinute(15);
			final var periods = Periods.builder(GOC.environment())//
					.addPeriodIfValid(start, null, 3000, 0, 100., null)//
					.addPeriodIfValid(start.plusMinutes(15), null, 0, 2000, 100., null)//
					.addPeriodIfValid(start.plusMinutes(30), null, 1000, 0, 100., null)//
					.addPeriodIfValid(start.plusMinutes(45), null, 3000, 0, 100., null)//
					.build();

			final var target = SurplusChargeTarget.from(context(periods));

			assertEquals(LocalTime.of(23, 15), target.targetTimeByDay().get(start.toLocalDate()));
			assertEquals(LocalTime.MIDNIGHT, target.targetTimeByDay().get(start.toLocalDate().plusDays(1)));
			assertEquals(3, target.evaluationPeriodIndex());
		}

		@Test
		void shouldLocateTargetWithinHour_whenPeriodIsHourly() {
			final var start = GOC.startTime().withHour(10).withMinute(0);
			final var data = PeriodData.builder().withProduction(4000).withConsumption(new PeriodData.Prediction(0, 0))
					.build();
			final var periods = Periods.of(ImmutableList
					.of(new GlobalOptimizationContext.Period.Hour(0, start, null, data, ImmutableList.of())));

			final var target = SurplusChargeTarget.from(context(periods));

			assertEquals(LocalTime.of(10, 15), target.targetTimeByDay().get(start.toLocalDate()));
			assertEquals(0, target.evaluationPeriodIndex());
		}

		@Test
		void shouldCountOnlySurplusQuarters_whenForecastContainsGaps() {
			final var periods = Periods.builder(GOC.environment());
			for (int i = 0; i < 20; i++) {
				periods.addPeriodIfValid(GOC.startTime().plusMinutes(15L * i), null, i % 2 == 0 ? 2500 : 0, 0, 100.,
						null);
			}

			final var target = SurplusChargeTarget.from(context(periods.build()));

			assertEquals(4400, target.chargePowerLimit(GOC.startTime().toLocalDateTime(), 22000, 11000));
		}

		@Test
		void shouldKeepTodaysChargeTarget_whenTomorrowIsAlsoKnown() {
			final var start = GOC.startTime().withHour(23);
			final var periods = Periods.builder(GOC.environment());
			for (int i = 0; i < 5; i++) {
				periods.addPeriodIfValid(start.plusMinutes(15L * i), null, 2500, 0, 100., null);
			}

			final var target = SurplusChargeTarget.from(context(periods.build()));

			assertEquals(2200, target.chargePowerLimit(start.toLocalDateTime(), 22000, 19800));
		}
	}

	@Nested
	class ChargePowerLimitTest {

		@ParameterizedTest
		@CsvSource({ //
				"10000, 0, 19, 2000", //
				"10000, 450, 19, 2052", //
				"11800, 0, 19, 1640", //
				"12000, 0, 19, 0", //
				"18000, 0, 19, 0", //
				"20000, 0, 19, ", //
				"10000, 0, 0, " //
		})
		void shouldCalculatePowerLimit_whenRemainingEnergyAndTimeAreKnown(int energy, int elapsedSeconds,
				int futureQuarters, Integer expected) {
			final var quarter = GOC.startTime().toLocalDateTime();
			final var target = new SurplusChargeTarget(Map.of(), -1, Map.of(quarter, futureQuarters));

			final var result = target.chargePowerLimit(quarter.plusSeconds(elapsedSeconds), 20000, energy);

			assertEquals(expected, result);
		}

		@Test
		void shouldReturnNoLimit_whenQuarterHasNoRemainingForecast() {
			final var target = new SurplusChargeTarget(Map.of(), -1, Map.of());

			assertNull(target.chargePowerLimit(GOC.startTime().toLocalDateTime(), 20000, 10000));
		}
	}

	@Nested
	class EvaluateTest {

		@Test
		void shouldScoreMissingEnergy_whenTargetPeriodIsEvaluated() {
			final var fitness = evaluate(0, -1000).build();

			assertEquals(16000, fitness.constraintsAfterGridBuyConstraints().getFirst().value());
		}

		@Test
		void shouldSkipScoring_whenPeriodIsNotTargetPeriod() {
			assertTrue(evaluate(1, 0).build().constraintsAfterGridBuyConstraints().isEmpty());
		}

		@Test
		void shouldScoreNoMissingEnergy_whenBatteryIsFull() {
			final var fitness = evaluate(0, -17000).build();

			assertEquals(0, fitness.constraintsAfterGridBuyConstraints().getFirst().value());
		}

		@Test
		void shouldPreferFullerBattery_whenOnlyExportRevenueDiffers() {
			final var moreExport = evaluate(0, -1000).addGridSellRevenueScore(200).addGridSellEnergyWh(2000).build();
			final var fullerBattery = evaluate(0, -3000).build();

			assertTrue(fullerBattery.compareTo(moreExport) < 0);
		}

		@Test
		void shouldPreferLowerGridBuyEnergy_whenChargingWouldRequireImport() {
			final var lessImport = evaluate(0, -1000).build();
			final var fullerBattery = evaluate(0, -3000).addGridBuyEnergyWh(1).build();

			assertTrue(fullerBattery.compareTo(lessImport) > 0);
		}

		@Test
		void shouldPreferLowerGridBuyCost_whenChargingWouldCostMore() {
			final var lowerCost = evaluate(0, -1000).build();
			final var fullerBattery = evaluate(0, -3000).addGridBuyCostScore(1).build();

			assertTrue(fullerBattery.compareTo(lowerCost) > 0);
		}
	}

	private static GlobalOptimizationContext context(Periods periods) {
		return new GlobalOptimizationContext(GOC.clock(), GOC.environment(), periods.getFirst().time(), GOC.eshs(),
				GOC.eshsWithDifferentModes(), GOC.grid(), GOC.ess(), periods);
	}

	private static Fitness.Builder evaluate(int periodIndex, int energy) {
		final var target = new SurplusChargeTarget(Map.of(), 0, Map.of());
		final var energyFlow = mock(EnergyFlow.class);
		when(energyFlow.getEss()).thenReturn(energy);
		final var fitness = Fitness.builder();
		target.evaluate(GOC.periods().get(periodIndex), GlobalScheduleContext.from(GOC), energyFlow, fitness);
		return fitness;
	}
}
