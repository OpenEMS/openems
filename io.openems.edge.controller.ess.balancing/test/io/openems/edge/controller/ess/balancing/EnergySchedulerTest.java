package io.openems.edge.controller.ess.balancing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.test.EssControllerTestContext;

class EnergySchedulerTest {

	@Test
	void testSimulate_shouldSetEssToNegativeSurplus_whenBalancing() {
		final var context = EssControllerTestContext.builder(3000, 1000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler();

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), context.ef(),
				EssMode.BALANCING);

		assertEquals(-2000, context.ef().solve().getEss());
	}

	@Test
	void testSimulate_shouldDoNothing_whenNotBalancing() {
		final var context = EssControllerTestContext.builder(3000, 1000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler();

		handler.simulate(context.period(), context.gsc(), handler.createScheduleContext(), context.ef(),
				EssMode.DELAY_DISCHARGE);

		assertEquals(0, context.ef().commitEss(0));
	}

	@Test
	void testPostProcess_shouldPostProcessToBalancing_whenResultMatchesBalancingSetPoint() {
		final var context = EssControllerTestContext.builder(3000, 1000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler();
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(-2000);

		assertEquals(EssMode.BALANCING, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.DELAY_DISCHARGE, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldKeepOriginalMode_whenResultDoesNotMatchBalancing() {
		final var context = EssControllerTestContext.builder(0, 1000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler();
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(0);

		assertEquals(EssMode.DELAY_DISCHARGE, handler.postProcess(context.period(), context.gsc(), context.ef().solve(),
				EssMode.DELAY_DISCHARGE, efAfterLimit));
	}

	@Test
	void testPostProcess_shouldKeepEmergencyCapacityReserve_evenWhenResultMatchesBalancing() {
		final var context = EssControllerTestContext.builder(3000, 1000).build();
		final var handler = EnergyScheduler.buildEssControllerEnergyScheduleHandler();
		final var efAfterLimit = EnergyFlow.Model.copyOf(context.ef());
		context.ef().commitEss(-2000);

		assertEquals(EssMode.EMERGENCY_CAPACITY_RESERVE, handler.postProcess(context.period(), context.gsc(),
				context.ef().solve(), EssMode.EMERGENCY_CAPACITY_RESERVE, efAfterLimit));
	}
}
