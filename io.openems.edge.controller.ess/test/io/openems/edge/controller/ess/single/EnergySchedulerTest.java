package io.openems.edge.controller.ess.single;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

import io.openems.edge.controller.test.DummyController;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.energy.api.test.EnergyScheduleTester;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.ScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;

class EnergySchedulerTest {

	private interface DummyScheduleContext extends ScheduleContext {
	}

	@Test
	void shouldExposeAllowedModes_whenInternalAndExternalModesAreConfigured() {
		final var externalHandler = createSetPointControllerEsh(//
				Set.of(//
						mode(EssMode.BALANCING, true), //
						mode(EssMode.DELAY_DISCHARGE, true), //
						mode(EssMode.CHARGE_FROM_GRID_50, true), //
						mode(EssMode.EMERGENCY_CAPACITY_RESERVE, false)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(), //
						ImmutableMap.of("external", externalHandler), //
						ImmutableSet.of(//
								EssMode.DELAY_CHARGE),
						false));

		EnergyScheduleTester.from(esh);

		// Internal and external modes
		assertTrue(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.DELAY_DISCHARGE)));
		assertTrue(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.DELAY_CHARGE)));
		assertTrue(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.CHARGE_FROM_GRID_50)));

		// External mode with addToOptimizer = true
		assertTrue(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.BALANCING)));

		// External mode with addToOptimizer = false
		assertFalse(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.EMERGENCY_CAPACITY_RESERVE)));
		assertFalse(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.CHARGE_FROM_GRID_100)));
		assertFalse(esh.modes().addToOptimizer(//
				modeIndexOf(esh, EssMode.DISCHARGE_TO_GRID)));
	}

	@Test
	void shouldAssignPreferenceRanks_whenModesAreCompared() {
		assertEquals(1, EnergyScheduler.preferenceRankFor(EssMode.LIMIT_CHARGE));

		assertEquals(2, EnergyScheduler.preferenceRankFor(EssMode.BALANCING));

		assertEquals(3, EnergyScheduler.preferenceRankFor(EssMode.DELAY_DISCHARGE));
		assertEquals(3, EnergyScheduler.preferenceRankFor(EssMode.DELAY_CHARGE));

		assertEquals(4, EnergyScheduler.preferenceRankFor(EssMode.DISCHARGE_CONSUMPTION));

		assertEquals(5, EnergyScheduler.preferenceRankFor(EssMode.CHARGE_FROM_GRID_25));
		assertEquals(6, EnergyScheduler.preferenceRankFor(EssMode.CHARGE_FROM_GRID_50));
		assertEquals(7, EnergyScheduler.preferenceRankFor(EssMode.CHARGE_FROM_GRID_75));
		assertEquals(8, EnergyScheduler.preferenceRankFor(EssMode.CHARGE_FROM_GRID_100));

		assertEquals(9, EnergyScheduler.preferenceRankFor(EssMode.DISCHARGE_TO_GRID));

		assertEquals(10, EnergyScheduler.preferenceRankFor(EssMode.ZERO));
		assertEquals(10, EnergyScheduler.preferenceRankFor(EssMode.GRID_BUY_LIMIT));
		assertEquals(10, EnergyScheduler.preferenceRankFor(EssMode.GRID_SELL_LIMIT));
	}

	@Test
	void shouldCollectNonNullContexts_whenControllersProvideScheduleContexts() {
		final var setPointCsc = mock(DummyScheduleContext.class);
		final var limitCsc = mock(DummyScheduleContext.class);

		final var setPointWithContext = createSetPointControllerEsh(//
				Set.of(mode(EssMode.BALANCING, true)), //
				setPointCsc, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var setPointWithoutContext = SetPointControllerEnergyScheduleHandler.<EssController.EmptyOptimizationContext, DummyScheduleContext>create()//
				.setOptimizationContext(EssController.EmptyOptimizationContext.INSTANCE)//
				.setModes(Set.of(mode(EssMode.LIMIT_CHARGE, true)))//
				.setScheduleContext(_ -> null)//
				.build();

		final var limitWithContext = createLimitControllerEsh(//
				limitCsc, //
				LimitControllerEnergyScheduleHandler.LimitSimulator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of("limit", limitWithContext), //
						ImmutableMap.of(//
								"setA", setPointWithContext, //
								"setB", setPointWithoutContext), //
						ImmutableSet.of(), false));

		final var tester = EnergyScheduleTester.from(esh);

		final var scheduleContext = (EnergyScheduler.ScheduleContext) tester.cscs.get(esh);

		assertNotNull(scheduleContext);
		assertEquals(2, scheduleContext.essControllerCscs().size());
		assertSame(setPointCsc, scheduleContext.essControllerCscs().get(setPointWithContext));
		assertSame(limitCsc, scheduleContext.essControllerCscs().get(limitWithContext));
		assertFalse(scheduleContext.essControllerCscs().containsKey(setPointWithoutContext));
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldSimulateAllLimits_whenBeforeControllersRuns() {
		final var simulatorA = (LimitControllerEnergyScheduleHandler.LimitSimulator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(LimitControllerEnergyScheduleHandler.LimitSimulator.class);

		final var simulatorB = (LimitControllerEnergyScheduleHandler.LimitSimulator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(LimitControllerEnergyScheduleHandler.LimitSimulator.class);

		final var limitA = createLimitControllerEsh(//
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				simulatorA, //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var limitB = createLimitControllerEsh(//
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				simulatorB, //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(//
								"limitA", limitA, //
								"limitB", limitB), //
						ImmutableMap.of(), //
						ImmutableSet.of(), false));

		final var tester = EnergyScheduleTester.from(esh);

		tester.simulatePeriodWithBeforeControllers(modeIndexOf(esh, EssMode.BALANCING));

		verify(simulatorA).simulate(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				same(EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE), //
				any());

		verify(simulatorB).simulate(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				same(EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE), //
				any());
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldSimulateMappedController_whenExternalModeIsSelected() {
		final var simulator = (EssControllerEnergyScheduleHandler.Simulator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(EssControllerEnergyScheduleHandler.Simulator.class);

		final var setPoint = createSetPointControllerEsh(//
				Set.of(mode(EssMode.EMERGENCY_CAPACITY_RESERVE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				simulator, //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(), //
						ImmutableMap.of("set", setPoint), //
						ImmutableSet.of(), false));

		final var tester = EnergyScheduleTester.from(esh);

		final var simulated = tester.simulatePeriod(modeIndexOf(esh, EssMode.EMERGENCY_CAPACITY_RESERVE));

		verify(simulator).simulate(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				same(EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE), //
				same(simulated.ef()), //
				eq(EssMode.EMERGENCY_CAPACITY_RESERVE));
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldIgnoreExternalController_whenInternalModeIsSelected() {
		final var simulator = (EssControllerEnergyScheduleHandler.Simulator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(EssControllerEnergyScheduleHandler.Simulator.class);

		final var setPoint = createSetPointControllerEsh(//
				Set.of(mode(EssMode.ZERO, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				simulator, //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(), //
						ImmutableMap.of("set", setPoint), //
						ImmutableSet.of(EssMode.ZERO), false));

		final var tester = EnergyScheduleTester.from(esh);

		tester.simulatePeriod(modeIndexOf(esh, EssMode.ZERO));

		verify(simulator, never()).simulate(//
				any(), //
				any(), //
				any(), //
				any(), //
				any(), //
				any());
	}

	@Test
	void shouldSkipPostProcessing_whenSimulationRunIsNotFinal() {
		final var limit = spy(createLimitControllerEsh(//
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				LimitControllerEnergyScheduleHandler.LimitSimulator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing()));
		final var setPoint = spy(createSetPointControllerEsh(//
				Set.of(mode(EssMode.EMERGENCY_CAPACITY_RESERVE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing()));
		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of("limit", limit), //
						ImmutableMap.of("set", setPoint), //
						ImmutableSet.of(), false));
		final var tester = EnergyScheduleTester.from(esh);

		tester.simulatePeriod(modeIndexOf(esh, EssMode.EMERGENCY_CAPACITY_RESERVE));

		verify(limit, never()).postProcess(any(), any(), any(), any(), any());
		verify(setPoint, never()).postProcess(any(), any(), any(), any(), any());
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldPostProcessLimitsAndSetPoints_whenSimulationRunIsFinal() {
		final var limitPostProcessor = (EssControllerEnergyScheduleHandler.PostProcessor<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) mock(
				EssControllerEnergyScheduleHandler.PostProcessor.class);

		final var setPointPostProcessor = (EssControllerEnergyScheduleHandler.PostProcessor<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(EssControllerEnergyScheduleHandler.PostProcessor.class);

		final var limit = createLimitControllerEsh(//
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				LimitControllerEnergyScheduleHandler.LimitSimulator.doNothing(), //
				limitPostProcessor);

		final var setPoint = createSetPointControllerEsh(//
				Set.of(mode(EssMode.LIMIT_CHARGE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				setPointPostProcessor);

		when(limitPostProcessor.postProcess(//
				any(), any(), any(), any(), any(), any()))//
				.thenReturn(EssMode.BALANCING);

		when(setPointPostProcessor.postProcess(//
				any(), any(), any(), any(), any(), any()))//
				.thenReturn(EssMode.DELAY_DISCHARGE);

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of("limit", limit), //
						ImmutableMap.of("set", setPoint), //
						ImmutableSet.of(), false));

		final var tester = EnergyScheduleTester.from(esh);

		final var simulated = tester.simulatePeriod(modeIndexOf(esh, EssMode.LIMIT_CHARGE));

		final var scheduleContext = (EnergyScheduler.ScheduleContext) tester.cscs.get(esh);

		esh.simulate(//
				simulated.period(), //
				simulated.gsc(), //
				scheduleContext, //
				simulated.ef(), //
				modeIndexOf(esh, EssMode.LIMIT_CHARGE), //
				Fitness.builder(), //
				true);

		verify(limitPostProcessor).postProcess(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				any(), //
				eq(EssMode.LIMIT_CHARGE), //
				any());

		verify(setPointPostProcessor).postProcess(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				any(), //
				eq(EssMode.BALANCING), //
				any());
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldEvaluateAllSetPointControllers_whenPeriodIsEvaluated() {
		final var evaluatorA = (SetPointControllerEnergyScheduleHandler.Evaluator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(SetPointControllerEnergyScheduleHandler.Evaluator.class);

		final var evaluatorB = (SetPointControllerEnergyScheduleHandler.Evaluator<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>) //
		mock(SetPointControllerEnergyScheduleHandler.Evaluator.class);

		final var setPointA = createSetPointControllerEsh(//
				Set.of(mode(EssMode.BALANCING, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				evaluatorA, //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var setPointB = createSetPointControllerEsh(//
				Set.of(mode(EssMode.LIMIT_CHARGE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				evaluatorB, //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(), //
						ImmutableMap.of(//
								"setA", setPointA, //
								"setB", setPointB), //
						ImmutableSet.of(), false));

		final var tester = EnergyScheduleTester.from(esh);

		final var simulated = tester.simulatePeriod(modeIndexOf(esh, EssMode.BALANCING));

		final var fitness = Fitness.builder();

		tester.evaluatePeriod(//
				simulated, //
				fitness, //
				modeIndexOf(esh, EssMode.BALANCING));

		verify(evaluatorA).evaluate(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				any(), //
				eq(EssMode.BALANCING), //
				same(fitness));

		verify(evaluatorB).evaluate(//
				any(), //
				any(), //
				eq(EssController.EmptyOptimizationContext.INSTANCE), //
				any(), //
				eq(EssMode.BALANCING), //
				same(fitness));
	}

	@Test
	void shouldMapHandlersByMode_whenControllersProvideDistinctModes() {
		final var firstHandler = createSetPointControllerEsh(//
				Set.of(//
						mode(EssMode.BALANCING, true), //
						mode(EssMode.LIMIT_CHARGE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var secondHandler = createSetPointControllerEsh(//
				Set.of(//
						mode(EssMode.EMERGENCY_CAPACITY_RESERVE, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var result = EnergyScheduler.SetPointControllerEshs.from(//
				ImmutableMap.of(//
						"first", firstHandler, //
						"second", secondHandler));

		assertEquals(2, result.byControllerId().size());
		assertEquals(3, result.byMode().size());

		assertSame(firstHandler, result.byControllerId().get("first"));
		assertSame(secondHandler, result.byControllerId().get("second"));
		assertSame(firstHandler, result.byMode().get(EssMode.BALANCING));
		assertSame(firstHandler, result.byMode().get(EssMode.LIMIT_CHARGE));
		assertSame(secondHandler, result.byMode().get(EssMode.EMERGENCY_CAPACITY_RESERVE));
	}

	@Test
	void shouldRejectControllers_whenMultipleHandlersProvideSameMode() {
		final var firstHandler = createSetPointControllerEsh(//
				Set.of(mode(EssMode.BALANCING, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var secondHandler = createSetPointControllerEsh(//
				Set.of(mode(EssMode.BALANCING, true)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		assertThrows(IllegalArgumentException.class, () -> EnergyScheduler.SetPointControllerEshs
				.from(ImmutableMap.of("first", firstHandler, "second", secondHandler)));
	}

	@Test
	void shouldCollectHandlersAndModes_whenOptimizationContextIsCreated() {
		final var limitHandler = createLimitControllerEsh(//
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				LimitControllerEnergyScheduleHandler.LimitSimulator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var setPointHandler = createSetPointControllerEsh(//
				Set.of(//
						mode(EssMode.BALANCING, true), //
						mode(EssMode.LIMIT_CHARGE, false)), //
				EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE, //
				EssControllerEnergyScheduleHandler.Simulator.doNothing(), //
				SetPointControllerEnergyScheduleHandler.Evaluator.doNothing(), //
				EssControllerEnergyScheduleHandler.PostProcessor.doNothing());

		final var internalModes = ImmutableSet.of(//
				EssMode.DISCHARGE_CONSUMPTION, //
				EssMode.DELAY_CHARGE);

		final var config = new EnergyScheduler.Config(//
				ImmutableMap.of("limit", limitHandler), //
				ImmutableMap.of("set", setPointHandler), //
				internalModes, false);

		final var result = EnergyScheduler.OptimizationContext
				.from(EssControllerOptimizationContext.from(DummyGlobalOptimizationContext.fromHandlers()), config);

		assertSame(config.limitControllerEshsByControllerId(), result.limitControllerEshsByControllerId());
		assertSame(config.internalModesForOptimization(), result.internalModesForOptimization());
		assertSame(setPointHandler, result.setPointControllerEshs().byControllerId().get("set"));
		assertSame(setPointHandler, result.setPointControllerEshs().byMode().get(EssMode.BALANCING));
		assertSame(setPointHandler, result.setPointControllerEshs().byMode().get(EssMode.LIMIT_CHARGE));
	}

	@Test
	void shouldReserveEssSurplusChargeInSimulateBeforeControllers() {
		final var balancingHandler = SetPointControllerEnergyScheduleHandler.<EssController.EmptyOptimizationContext, EssControllerEnergyScheduleHandler.EmptyScheduleContext>create()//
				.setOptimizationContext(EssController.EmptyOptimizationContext.INSTANCE)//
				.setModes(Set.of(mode(EssMode.BALANCING, true)))//
				.setScheduleContext(_ -> EssControllerEnergyScheduleHandler.EmptyScheduleContext.INSTANCE)//
				.setSimulatorBeforeControllers((_, _, _, _, ef, mode) -> {
					if (mode == EssMode.BALANCING) {
						ef.reserveEssSurplusCharge(ef.getEssMaxCharge());
					}
				})//
				.build();

		final var esh = EnergyScheduler.buildEnergyScheduleHandler(//
				new DummyController("ctrlEssSingle0"), //
				_ -> new EnergyScheduler.Config(//
						ImmutableMap.of(), //
						ImmutableMap.of("balancing", balancingHandler), //
						ImmutableSet.of(EssMode.DELAY_CHARGE), //
						false));

		final var goc = DummyGlobalOptimizationContext.fromHandlers(esh);
		esh.initialize(goc);
		final var gsc = GlobalScheduleContext.from(goc);
		final var csc = esh.createScheduleContext();
		final var period = goc.periods().getFirst();

		// DELAY_CHARGE reserves 0 -> full surplus remains available
		final var efDelayCharge = new EnergyFlow.Model(//
				4000, 250, 2500, 2500, 10000, 10000);
		esh.simulateBeforeControllers(period, gsc, csc, efDelayCharge, modeIndexOf(esh, EssMode.DELAY_CHARGE),
				Fitness.builder());
		assertEquals(3750, efDelayCharge.getSurplusAfterEss());

		// BALANCING reserves full essMaxCharge -> only surplus above essMaxCharge
		// remains
		final var efBalancing = new EnergyFlow.Model(//
				4000, 250, 2500, 2500, 10000, 10000);
		esh.simulateBeforeControllers(period, gsc, csc, efBalancing, modeIndexOf(esh, EssMode.BALANCING),
				Fitness.builder());
		assertEquals(1250, efBalancing.getSurplusAfterEss());
	}

	@SuppressWarnings("unchecked")
	private static int modeIndexOf(EnergyScheduleHandler.WithDifferentModes esh, EssMode mode) {
		final var modes = (DifferentModes.Modes.SingleModes<EssMode>) esh.modes();
		return modes.getIndex(mode);
	}

	private static SetPointControllerEnergyScheduleHandler.ModeConfig mode(EssMode mode, boolean addToOptimizer) {
		return new SetPointControllerEnergyScheduleHandler.ModeConfig(mode, addToOptimizer);
	}

	private static <S extends EssControllerEnergyScheduleHandler.ScheduleContext> //
			SetPointControllerEnergyScheduleHandler<EssController.EmptyOptimizationContext, S> createSetPointControllerEsh(//
					Set<SetPointControllerEnergyScheduleHandler.ModeConfig> modes, //
					S csc, //
					EssControllerEnergyScheduleHandler.Simulator<EssController.EmptyOptimizationContext, S> simulator, //
					SetPointControllerEnergyScheduleHandler.Evaluator<EssController.EmptyOptimizationContext, S> evaluator, //
					EssControllerEnergyScheduleHandler.PostProcessor<EssController.EmptyOptimizationContext, S> postProcessor) {
		return SetPointControllerEnergyScheduleHandler.<EssController.EmptyOptimizationContext, S>create()//
				.setOptimizationContext(EssController.EmptyOptimizationContext.INSTANCE)//
				.setModes(modes)//
				.setScheduleContext(_ -> csc)//
				.setSimulator(simulator)//
				.setEvaluator(evaluator)//
				.setPostProcessor(postProcessor)//
				.build();
	}

	private static <S extends EssControllerEnergyScheduleHandler.ScheduleContext> //
			LimitControllerEnergyScheduleHandler<EssController.EmptyOptimizationContext, S> createLimitControllerEsh(//
					S csc, //
					LimitControllerEnergyScheduleHandler.LimitSimulator<EssController.EmptyOptimizationContext, S> simulator, //
					EssControllerEnergyScheduleHandler.PostProcessor<EssController.EmptyOptimizationContext, S> postProcessor) {
		return LimitControllerEnergyScheduleHandler.<EssController.EmptyOptimizationContext, S>create()//
				.setOptimizationContext(EssController.EmptyOptimizationContext.INSTANCE)//
				.setScheduleContext(_ -> csc)//
				.setSimulator(simulator)//
				.setPostProcessor(postProcessor)//
				.build();
	}
}
