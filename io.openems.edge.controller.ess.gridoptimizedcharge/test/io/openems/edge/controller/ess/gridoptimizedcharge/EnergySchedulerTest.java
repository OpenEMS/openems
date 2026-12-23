package io.openems.edge.controller.ess.gridoptimizedcharge;

import static io.openems.edge.energy.api.test.DummyGlobalOptimizationContext.TIME;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.google.common.collect.ImmutableList;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.SurplusChargeTarget;
import io.openems.edge.ess.controller.api.test.EssControllerTestContext;

class EnergySchedulerTest {

	@ParameterizedTest
	@CsvSource({ //
			"QUARTER, -500", //
			"HOUR, -2000" //
	})
	void testSimulate_shouldScaleChargeEnergyWithPeriodDuration(PeriodDuration duration, int expectedEnergy) {
		final var testContext = EssControllerTestContext.builder(1500, 0).withEssEnergy(10000, 20000).build();
		final var context = new EssControllerOptimizationContext(testContext.goc(),
				new SurplusChargeTarget(Map.of(), -1, Map.of(TIME.toLocalDateTime(), 19)));
		final var handler = EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(context,
				Set.of(EssMode.LIMIT_CHARGE));
		final GlobalOptimizationContext.Period period = switch (duration) {
		case QUARTER -> testContext.period();
		case HOUR ->
			new GlobalOptimizationContext.Period.Hour(0, TIME, null, testContext.period().data(), ImmutableList.of());
		};
		final var ef = new EnergyFlow.Model(10000, 0, 10000, 10000, 40000, 15000);

		handler.simulate(period, testContext.gsc(), null, ef, EssMode.LIMIT_CHARGE);

		assertEquals(expectedEnergy, ef.solve().getEss());
	}

	@ParameterizedTest
	@CsvSource({ //
			"10000, 1500, 0, 2500, 3750, -500, LIMIT_CHARGE", //
			"10000, 250, 0, 2500, 3750, -250, LIMIT_CHARGE", //
			"10000, 0, 500, 2500, 3750, 500, DELAY_CHARGE", //
			"10000, 1500, 0, 0, 3750, 0, DELAY_CHARGE", //
			"10000, 1500, 0, 2500, 250, -1250, DELAY_CHARGE", //
			"12000, 1500, 0, 2500, 3750, 0, DELAY_CHARGE" //
	})
	void testSimulate_shouldRespectLimitsAndPostProcessEquivalentDelayCharge(int initialEnergy, int production,
			int consumption, int maxChargeEnergy, int maxGridSellEnergy, int expectedEnergy, EssMode expectedMode) {
		final var testContext = EssControllerTestContext.builder(production, consumption)
				.withEssEnergy(initialEnergy, 20000).build();
		final var context = new EssControllerOptimizationContext(testContext.goc(),
				new SurplusChargeTarget(Map.of(), -1, Map.of(TIME.toLocalDateTime(), 19)));
		final var handler = EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(context,
				Set.of(EssMode.LIMIT_CHARGE));
		final var beforeLimits = new EnergyFlow.Model(production, consumption, maxChargeEnergy, 2500, 10000,
				maxGridSellEnergy);
		final var ef = EnergyFlow.Model.copyOf(beforeLimits);

		handler.simulate(testContext.period(), testContext.gsc(), null, ef, EssMode.LIMIT_CHARGE);
		final var result = ef.solve();

		assertEquals(expectedEnergy, result.getEss());
		assertEquals(expectedMode, handler.postProcess(testContext.period(), testContext.gsc(), result,
				EssMode.LIMIT_CHARGE, beforeLimits));
	}

	@Test
	void testSimulate_shouldDoBalancing_whenSharedTargetHasNoRemainingChargingOpportunities() {
		final var testContext = EssControllerTestContext.builder(1500, 0).withEssEnergy(10000, 20000).build();
		final var context = new EssControllerOptimizationContext(testContext.goc(),
				new SurplusChargeTarget(Map.of(), -1, Map.of()));
		final var handler = EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(context,
				Set.of(EssMode.LIMIT_CHARGE));

		handler.simulate(testContext.period(), testContext.gsc(), null, testContext.ef(), EssMode.LIMIT_CHARGE);

		assertEquals(-1500, testContext.ef().solve().getEss());
	}
}
