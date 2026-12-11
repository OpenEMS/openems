package io.openems.edge.controller.ess.emergencycapacityreserve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.openems.edge.controller.test.DummyController;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.test.EnergyScheduleTester;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.test.EssControllerTestContext;

class EnergySchedulerTest {

	@ParameterizedTest
	@CsvSource({ "true, 600", "false, 4000" })
	void shouldPreserveStandaloneReserveLimit(boolean reserveEnabled, int expectedDischarge) {
		final var handler = EnergyScheduler.buildEnergyScheduleHandler(new DummyController("ctrl0"),
				() -> reserveEnabled ? new EnergyScheduler.Config(20, false) : null);
		final var tester = EnergyScheduleTester.from(handler);

		assertEquals(expectedDischarge, tester.simulatePeriod().ef().commitEss(4000));
	}

	@ParameterizedTest
	@CsvSource({ "true, -1600, 1706", "false, 0, 106" })
	void shouldRespectChargeFromGridPermission_whenStandaloneReserveIsBelowMinEnergy(boolean chargeFromGridAllowed,
			int expectedEss, int expectedGrid) {
		final var handler = EnergyScheduler.buildEnergyScheduleHandler(new DummyController("ctrl0"),
				() -> new EnergyScheduler.Config(30, chargeFromGridAllowed));
		final var tester = EnergyScheduleTester.from(handler);

		final var result = tester.simulatePeriod().ef().solve();

		assertEquals(expectedEss, result.getEss());
		assertEquals(expectedGrid, result.getGrid());
	}

	@Test
	void testOptimizationContext_shouldBeNull_whenMinSocDisabled() {
		final var context = EssControllerTestContext.builder(0, 0).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(null, false));

		assertNull(handler.getOptimizationContext());
	}

	@Test
	void testOptimizationContext_shouldCalculateMinEnergyFromMinSoc() {
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(8000, 20000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));

		assertEquals(4000, handler.getOptimizationContext().minEnergy());
	}

	@Test
	void testSimulate_shouldDoNothing_whenMinSocDisabled() {
		final var context = EssControllerTestContext.builder(0, 0).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(null, false));
		final var efSpy = spy(context.ef());

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), efSpy, EssMode.UNDEFINED);

		verify(efSpy, never()).setEssLessOrEquals(anyInt());
	}

	@Test
	void testSimulate_shouldLimitDischargeToAvailableEnergyAboveMin() {
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(6000, 20000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));
		final var efSpy = spy(context.ef());

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), efSpy, EssMode.UNDEFINED);

		verify(efSpy).setEssLessOrEquals(2000);
	}

	@ParameterizedTest
	@CsvSource({ //
			"10000, 16000, 0, -2000, 2000", //
			"4000, 16000, 0, -1000, 1000", //
			"10000, 2000, 0, -500, 500", //
			"10000, 16000, 2400, -2400, 0" //
	})
	void shouldReloadWithinAvailablePower_whenBelowMinEnergy(int maxChargePower, int gridBuyPower, int production,
			int expectedEss, int expectedGrid) {
		final var context = EssControllerTestContext.builder(production, 0) //
				.withEssEnergy(2000, 20000) //
				.withEssMaxChargePower(maxChargePower) //
				.withGridMaxBuyPower(gridBuyPower) //
				.build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, true));

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), context.ef(),
				EssMode.UNDEFINED);
		context.ef().commitGrid(0);
		final var result = context.ef().solve();

		assertEquals(expectedEss, result.getEss());
		assertEquals(expectedGrid, result.getGrid());
	}

	@ParameterizedTest
	@CsvSource({ "0, 0, 0, 0", "1500, 500, -1000, 0", "500, 1500, 0, 1000" })
	void shouldReloadOnlyFromProductionSurplus_whenGridChargingIsNotAllowed(int production, int consumption,
			int expectedEss, int expectedGrid) {
		final var context = EssControllerTestContext.builder(production, consumption).withEssEnergy(2000, 20000)
				.build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), context.ef(),
				EssMode.UNDEFINED);
		context.ef().commitEss(0);
		final var result = context.ef().solve();

		assertEquals(expectedEss, result.getEss());
		assertEquals(expectedGrid, result.getGrid());
	}

	@ParameterizedTest
	@CsvSource({ //
			"true, 10000, 0, EMERGENCY_CAPACITY_RESERVE", //
			"true, 4000, 0, EMERGENCY_CAPACITY_RESERVE", //
			"true, 10000, 2400, BALANCING", //
			"false, 10000, 0, EMERGENCY_CAPACITY_RESERVE", //
			"false, 10000, 2400, BALANCING" //
	})
	void shouldRelabelReloadOnly_whenReserveLimitDeterminesCharging(boolean chargeFromGridAllowed, int maxChargePower,
			int production, EssMode expectedMode) {
		final var context = EssControllerTestContext.builder(production, 0) //
				.withEssEnergy(2000, 20000) //
				.withEssMaxChargePower(maxChargePower) //
				.build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, chargeFromGridAllowed));

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), context.ef(),
				EssMode.UNDEFINED);
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitGrid(0);

		assertEquals(expectedMode, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.BALANCING, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldKeepOriginalMode_whenMinSocDisabled() {
		final var context = EssControllerTestContext.builder(0, 0).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(null, false));
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(0);

		assertEquals(EssMode.BALANCING, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.BALANCING, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldRelabelToEmergencyCapacityReserve_whenAtOrBelowMinEnergyAndEssIsIdle() {
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(4000, 20000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(0);

		assertEquals(EssMode.EMERGENCY_CAPACITY_RESERVE, handler.postProcess(context.period(), context.gsc(),
				context.ef().solve(), EssMode.BALANCING, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldKeepOriginalMode_whenAboveMinEnergy() {
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(6000, 20000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(0);

		assertEquals(EssMode.BALANCING, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.BALANCING, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldKeepOriginalMode_whenAtMinEnergyButEssNotIdle() {
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(4000, 20000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(20, false));
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(-500);

		assertEquals(EssMode.BALANCING, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.BALANCING, efAfterLimit));
	}
}