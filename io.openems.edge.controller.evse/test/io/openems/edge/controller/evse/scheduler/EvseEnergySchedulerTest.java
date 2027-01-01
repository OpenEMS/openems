package io.openems.edge.controller.evse.scheduler;

import static io.openems.common.jscalendar.JSCalendar.RecurrenceFrequency.DAILY;
import static io.openems.common.utils.FunctionUtils.doNothing;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static io.openems.edge.controller.evse.TestUtils.createSingleCtrl;
import static io.openems.edge.controller.evse.single.PhaseSwitching.AUTOMATIC;
import static io.openems.edge.evse.api.common.ApplyPhaseSwitch.PhaseSwitchDirection.TO_SINGLE_PHASE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.test.TestUtils;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.cluster.LogVerbosity;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.userevent.EvseManualUserEventDef;
import io.openems.edge.controller.evse.userevent.EvseSmartUserEventDef;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.Periods;
import io.openems.edge.energy.api.test.DummyEnergySchedulable;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.energy.api.test.EnergyScheduleTester;
import io.openems.edge.evse.api.common.ApplyPhaseSwitch;
import io.openems.edge.evse.api.common.ApplyPhaseSwitch.PhaseSwitchAbility.Internal;
import io.openems.edge.evse.api.common.ApplySetPoint;

class EvseEnergySchedulerTest {

	private static final String CTRL_FORCE = "ctrlEvseSingle0";
	private static final String CTRL_SURPLUS0 = "ctrlEvseSingle1";
	private static final String CTRL_SURPLUS1 = "ctrlEvseSingle2";
	private static final String CTRL_MINIMUM = "ctrlEvseSingle3";
	private static final String CTRL_NOT_READY = "ctrlEvseSingle4";

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void testStoragePrioritySerialization(boolean priority) {
		final var serializer = EvseEnergyScheduler.ClusterEshConfig.serializer(TestUtils.createDummyClock());
		var json = new JsonObject();
		json.addProperty("distributionStrategy", "EQUAL_POWER");
		json.add("params", new JsonArray());
		json.addProperty("surplusEssHasPriority", priority);

		assertEquals(json, serializer.serialize(serializer.deserialize(json)));
	}

	@Test
	void testStoragePriorityLegacyDeserialization() {
		final var serializer = EvseEnergyScheduler.ClusterEshConfig.serializer(TestUtils.createDummyClock());
		var json = new JsonObject();
		json.addProperty("distributionStrategy", "EQUAL_POWER");
		json.add("params", new JsonArray());

		var serialized = serializer.serialize(serializer.deserialize(json)).getAsJsonObject();
		assertFalse(serialized.get("surplusEssHasPriority").getAsBoolean());
	}

	@ParameterizedTest
	@CsvSource({ //
			"false, 80000, 100000, 10000, 2760", //
			"true, 80000, 100000, 10000, 1250", //
			"true, 97000, 100000, 10000, 1250", //
			"true, 97999, 100000, 10000, 1749", //
			"true, 98000, 100000, 10000, 2760", //
			"true, 100000, 100000, 10000, 2760", //
			"true, 0, 0, 0, 2760", //
			"true, 80000, 100000, 16000, 0", //
			"true, 80000, 100000, 0, 2760", //
			"true, 97999999, 100000000, 10000, 1250" //
	})
	void testStoragePrioritySurplus(boolean priority, int initialEnergy, int totalEnergy, int maxChargePower,
			int expectedEvEnergy) {
		var result = simulateStoragePriority(priority,
				new GlobalOptimizationContext.Ess(initialEnergy, totalEnergy, maxChargePower, 10000), //
				_ -> doNothing(), Mode.SURPLUS);

		assertEquals(expectedEvEnergy, result.getManagedConsumption("ctrlEvseSingle0"));
	}

	@Test
	void testStoragePriorityPreservesEssChargingAndCurtailmentSurplus() {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> ef.setGridGreaterOrEquals(0, EnergyFlow.Curtailment.ALLOW), Mode.SURPLUS);

		assertEquals(1250, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(-2500, result.getEss());
		assertEquals(0, result.getGrid());
		assertEquals(0, result.getExcessProduction());
	}

	@ParameterizedTest
	@CsvSource({ "-1000, 2750", "0, 2760" })
	void testStoragePriorityRespectsCommittedEssEnergy(int essEnergy, int expectedEvEnergy) {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> ef.commitEss(essEnergy), Mode.SURPLUS);

		assertEquals(expectedEvEnergy, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(essEnergy, result.getEss());
	}

	@ParameterizedTest
	@CsvSource({ "0, 2760", "1000, 2750", "2500, 1250" })
	void testStoragePriorityRespectsEssSurplusChargeReservation(int reservedEssEnergy, int expectedEvEnergy) {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> ef.reserveEssSurplusCharge(reservedEssEnergy), Mode.SURPLUS);

		assertEquals(expectedEvEnergy, result.getManagedConsumption("ctrlEvseSingle0"));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1000, 2500 })
	void testStoragePriorityDisabledIgnoresEssSurplusChargeReservation(int reservedEssEnergy) {
		var result = simulateStoragePriority(false, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> ef.reserveEssSurplusCharge(reservedEssEnergy), Mode.SURPLUS);

		assertEquals(2760, result.getManagedConsumption("ctrlEvseSingle0"));
	}

	@Test
	void testStoragePriorityDoesNotUseForcedEssDischargeAsSurplus() {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> {
					ef.addManagedConsumption("earlierConsumer", 1000);
					ef.commitEss(1000);
				}, Mode.SURPLUS);

		assertEquals(2750, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(1000, result.getEss());
	}

	@Test
	void testStoragePriorityAccountsForEarlierConsumers() {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 10000, 10000),
				ef -> ef.addManagedConsumption("earlierConsumer", 500), Mode.SURPLUS);

		assertEquals(500, result.getManagedConsumption("earlierConsumer"));
		assertEquals(0, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(-2500, result.getEss());
	}

	@Test
	void testStoragePriorityKeepsMinimumWithMultipleChargePoints() {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 16000, 10000),
				_ -> doNothing(), Mode.MINIMUM, Mode.SURPLUS, Mode.FORCE, Mode.ZERO);

		assertEquals(1035, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(0, result.getManagedConsumption("ctrlEvseSingle1"));
		assertEquals(2760, result.getManagedConsumption("ctrlEvseSingle2"));
		assertEquals(0, result.getManagedConsumption("ctrlEvseSingle3"));
	}

	@ParameterizedTest
	@EnumSource(value = Mode.class, names = { "SURPLUS", "MINIMUM" })
	void testStoragePriorityDistributesRemainingSurplusAcrossChargePoints(Mode firstMode) {
		var result = simulateStoragePriority(true, new GlobalOptimizationContext.Ess(80000, 100000, 4000, 10000),
				_ -> doNothing(), firstMode, Mode.SURPLUS);

		assertEquals(1375, result.getManagedConsumption("ctrlEvseSingle0"));
		assertEquals(1375, result.getManagedConsumption("ctrlEvseSingle1"));
		assertEquals(-1000, result.getEss());
		assertEquals(0, result.getGrid());
	}

	private static EnergyFlow simulateStoragePriority(boolean priority, GlobalOptimizationContext.Ess ess,
			Consumer<EnergyFlow.Model> beforeEvse, Mode... modes) {
		var clock = TestUtils.createDummyClock();
		var params = ImmutableList.<Params>builder();
		for (var i = 0; i < modes.length; i++) {
			params.add(createSingleCtrl(clock) //
					.setCtrlSingleId("ctrlEvseSingle" + i) //
					.setMode(modes[i]) //
					.setChargePointAbilities(
							cp -> cp.setApplySetPoint(new ApplySetPoint.Ability.Watt(THREE_PHASE, 4140, 11040))) //
					.build().getParams());
		}
		var config = EvseEnergyScheduler.ClusterEshConfig.from(DistributionStrategy.EQUAL_POWER, LogVerbosity.NONE,
				priority, params.build());
		var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, () -> clock, () -> config));
		var esh = ctrl.getEnergyScheduleHandler();
		var base = DummyGlobalOptimizationContext.fromHandlers(esh);
		var goc = new GlobalOptimizationContext(base.clock(), base.environment(), base.startTime(), base.eshs(),
				base.eshsWithDifferentModes(), base.grid(), ess, Periods.builder(base.environment())
						.addPeriodIfValid(base.startTime(), null, 4000, 250, 100.0, null).build());
		esh.initialize(goc);
		var gsc = GlobalScheduleContext.from(goc);
		var period = goc.periods().getFirst();
		var ef = EnergyFlow.Model.from(gsc, period);
		beforeEvse.accept(ef);
		esh.simulate(period, gsc, esh.createScheduleContext(), ef, esh.preProcessPeriod(period, gsc, 0),
				Fitness.builder(), false);
		return ef.solve();
	}

	@Test
	void testExternalLimitsAreIncludedInScheduledConsumption() {
		final var clock = TestUtils.createDummyClock();
		final var capped = createSingleCtrl(clock).setCtrlSingleId("capped").setMode(Mode.FORCE)
				.setExternalMaxChargePower(6_000).build();
		final var fixed = createSingleCtrl(clock).setCtrlSingleId("fixed").setMode(Mode.SURPLUS)
				.setExternalStaticChargePower(8_000).build();
		final var stopped = createSingleCtrl(clock).setCtrlSingleId("stopped").setMode(Mode.FORCE)
				.setExternalMaxChargePower(0).build();
		final var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, () -> clock,
						() -> EvseEnergyScheduler.ClusterEshConfig.from(DistributionStrategy.EQUAL_POWER,
								LogVerbosity.NONE,
								false, // surplusEssHasPriority
								ImmutableList.of(capped.getParams(), fixed.getParams(), stopped.getParams()))));
		final var period = EnergyScheduleTester.from(ctrl.getEnergyScheduleHandler()).simulatePeriodIndex(0, 0);

		assertEquals(1_500, period.ef().getManagedConsumption("capped"));
		assertEquals(2_000, period.ef().getManagedConsumption("fixed"));
		assertEquals(0, period.ef().getManagedConsumption("stopped"));
		assertEquals(3_500, period.ef().getManagedConsumption());
	}

	@Test
	void testEshRun() {
		final var clock = TestUtils.createDummyClock();

		var ctrl0 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_FORCE) //
				.setMode(Mode.FORCE) //
				.setSessionEnergyLimit(10000) //
				.build();
		var ctrl1 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_SURPLUS0) //
				.setMode(Mode.SURPLUS) //
				.build();
		var ctrl2 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_SURPLUS1) //
				.setMode(Mode.SURPLUS) //
				.setChargePointAbilities(cp -> cp //
						.setIsEvConnected(true)) //
				.setTasks(JSCalendar.Tasks.<StoredUserEvent.GenericPayload>create(clock) //
						.add(t -> t //
								.setStart("01:15") //
								.setDuration(Duration.ofMinutes(15)) //
								.addRecurrenceRule(r -> r //
										.setFrequency(DAILY)) //
								.setPayload(StoredUserEvent.GenericPayload.byPayload("Manual",
										new EvseManualUserEventDef.Payload(Mode.FORCE),
										EvseManualUserEventDef.Payload.serializer())) //
						).build()) //
				.build();
		var ctrl3 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_MINIMUM) //
				.setMode(Mode.MINIMUM) //
				.setSessionEnergyLimit(2000) //
				.build();
		var ctrl4 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_NOT_READY) //
				.setMode(Mode.MINIMUM) //
				.setCombinedAbilities(ca -> ca. //
						setIsReadyForCharging(false)) //
				.build();

		var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, //
						() -> clock, //
						() -> EvseEnergyScheduler.ClusterEshConfig.from(//
								DistributionStrategy.EQUAL_POWER, //
								LogVerbosity.TRACE, //
								false, //
								ImmutableList.of(ctrl0.getParams(), ctrl1.getParams(), ctrl2.getParams(),
										ctrl3.getParams(), ctrl4.getParams()))));
		var esh = ctrl.getEnergyScheduleHandler();

		var t = EnergyScheduleTester.from(esh);

		{
			// esh0: FORCE (2760); esh1: SURPLUS (0); esh2: SURPLUS (0);
			// esh3: MINIMUM (1035); esh4: ZERO (not ready)
			var sp = t.simulatePeriodIndex(0, 0);
			assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));
			assertEquals(1035, sp.ef().getManagedConsumption(CTRL_MINIMUM));
			assertEquals(3795, sp.ef().getManagedConsumption());
		}
		{
			// esh0: FORCE (2760); esh1: SURPLUS (0); esh2: SURPLUS (0);
			// esh3: MINIMUM (965, energy limit); esh4: ZERO (not ready)
			var sp = t.simulatePeriodIndex(1, 0);
			assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));
			assertEquals(965, sp.ef().getManagedConsumption(CTRL_MINIMUM));
			assertEquals(3725, sp.ef().getManagedConsumption());
		}
		{
			// esh0: FORCE (2760); esh1: SURPLUS (0); esh2: SURPLUS (0)
			// esh3: MINIMUM (0); esh4: ZERO (not ready)
			var sp = t.simulatePeriodIndex(2, 0);
			assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));
			assertEquals(0, sp.ef().getManagedConsumption(CTRL_MINIMUM));
			assertEquals(2760, sp.ef().getManagedConsumption());
		}
		{
			// esh0: FORCE (1720, energy limit); esh1: SURPLUS (0); esh2: SURPLUS (0)
			var sp = t.simulatePeriodIndex(3, 0);
			assertEquals(1720, sp.ef().getManagedConsumption(CTRL_FORCE));
			assertEquals(1720, sp.ef().getManagedConsumption());
		}
		{
			// esh0: FORCE (0); esh1: SURPLUS (0); esh2: SURPLUS (0)
			var sp = t.simulatePeriodIndex(4, 0);
			assertEquals(0, sp.ef().getManagedConsumption());
		}
		{
			// esh2: Manual Task FORCE
			var sp = t.simulatePeriod(5, 0);
			assertEquals(2760, sp.ef().getManagedConsumption(CTRL_SURPLUS1));
			assertEquals(2760, sp.ef().getManagedConsumption());
		}
		{
			// esh2: No more Manual Task
			var sp = t.simulatePeriod(6, 0);
			assertEquals(0, sp.ef().getManagedConsumption(CTRL_SURPLUS1));
			assertEquals(0, sp.ef().getManagedConsumption());
		}
		// ...
		{
			// esh0: FORCE (0); esh1: SURPLUS (5953); esh2: SURPLUS (5953)
			var sp = t.simulatePeriodIndex(30, 0);
			assertEquals(5953, sp.ef().getManagedConsumption(CTRL_SURPLUS0));
			assertEquals(5953, sp.ef().getManagedConsumption(CTRL_SURPLUS1));
			assertEquals(11906, sp.ef().getManagedConsumption());
		}
	}

	@Test
	void testSmartEvent() {
		final var clock = TestUtils.createDummyClock();
		final var ctrl0 = createSingleCtrl(clock) //
				.setChargePointAbilities(cp -> cp //
						.setIsEvConnected(true)) //
				.setTasks(JSCalendar.Tasks.<StoredUserEvent.GenericPayload>create(clock) //
						.add(t -> t //
								.setStart("00:30") //
								.addRecurrenceRule(r -> r.setFrequency(DAILY)) //
								.setPayload(StoredUserEvent.GenericPayload.byPayload("Smart",
										new EvseSmartUserEventDef.Payload(6000),
										EvseSmartUserEventDef.Payload.serializer())) //
						).build()) //
				.setCtrlSingleId(CTRL_FORCE) //
				.setMode(Mode.ZERO) //
				.build();

		final var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, //
						() -> clock, //
						() -> EvseEnergyScheduler.ClusterEshConfig.from(//
								DistributionStrategy.EQUAL_POWER, //
								LogVerbosity.TRACE, //
								false, //
								ImmutableList.of(ctrl0.getParams()))));
		final var tester = EnergyScheduleTester.from(ctrl.getEnergyScheduleHandler());

		// At 11 kW, 6000 Wh cannot be charged in the 30 minutes until the deadline.
		// The Smart Event therefore overrides SURPLUS and forces charging.
		var sp = tester.simulatePeriodIndex(0, 0);
		assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));

		// The remaining 3240 Wh can still be charged until the deadline, so the Smart
		// Event uses the selected SURPLUS mode. Without surplus, no more is charged.
		sp = tester.simulatePeriodIndex(1, 0);
		assertEquals(0, sp.ef().getManagedConsumption(CTRL_FORCE));

		// After the Smart Event deadline, the base ZERO mode is active.
		sp = tester.simulatePeriodIndex(2, 0);
		assertEquals(0, sp.ef().getManagedConsumption(CTRL_FORCE));
	}

	@Test
	void testSmartEventCompletion() {
		final var clock = TestUtils.createDummyClock();
		final var ctrl0 = createSingleCtrl(clock) //
				.setChargePointAbilities(cp -> cp //
						.setIsEvConnected(true)) //
				.setTasks(JSCalendar.Tasks.<StoredUserEvent.GenericPayload>create(clock) //
						.add(t -> t //
								.setStart("01:00") //
								.addRecurrenceRule(r -> r //
										.setFrequency(DAILY)) //
								.setPayload(StoredUserEvent.GenericPayload.byPayload("Smart",
										new EvseSmartUserEventDef.Payload(5000),
										EvseSmartUserEventDef.Payload.serializer())) //
						).build()) //
				.build();

		final var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, //
						() -> clock, //
						() -> EvseEnergyScheduler.ClusterEshConfig.from(//
								DistributionStrategy.EQUAL_POWER, //
								LogVerbosity.TRACE, //
								false, //
								ImmutableList.of(ctrl0.getParams()))));
		final var tester = EnergyScheduleTester.from(ctrl.getEnergyScheduleHandler());

		// The Smart Event uses FORCE and charges 2760 Wh per period.
		var sp = tester.simulatePeriodIndex(0, 3);
		assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));
		sp = tester.simulatePeriodIndex(1, 3);
		assertEquals(2760, sp.ef().getManagedConsumption(CTRL_FORCE));

		// The target is reached and the event is completed for the next period.
		sp = tester.simulatePeriodIndex(2, 3);
		assertEquals(0, sp.ef().getManagedConsumption(CTRL_FORCE));
	}

	@Test
	void testSessionEnergyLimitAlreadyExceeded() {
		final var clock = TestUtils.createDummyClock();

		var ctrl0 = createSingleCtrl(clock) //
				.setCtrlSingleId(CTRL_FORCE) //
				.setMode(Mode.FORCE) //
				.setSessionEnergy(5000) // already above the limit
				.setSessionEnergyLimit(1000) //
				.build();

		var ctrl = new DummyEnergySchedulable<>("Evse.Controller.Cluster", "ctrlEvseCluster0",
				cmp -> EvseEnergyScheduler.buildEnergyScheduleHandler(cmp, //
						() -> clock, //
						() -> EvseEnergyScheduler.ClusterEshConfig.from(//
								DistributionStrategy.EQUAL_POWER, //
								LogVerbosity.TRACE, //
								false, //
								ImmutableList.of(ctrl0.getParams()))));
		var esh = ctrl.getEnergyScheduleHandler();

		var t = EnergyScheduleTester.from(esh);

		{
			// Session energy limit already exceeded -> no charging, and especially no
			// negative set-points
			var sp = t.simulatePeriodIndex(0, 0);
			assertEquals(0, sp.ef().getManagedConsumption(CTRL_FORCE));
			assertEquals(0, sp.ef().getManagedConsumption());
		}
	}

	@Test
	void testPenalityTracker() {
		final var clock = TestUtils.createDummyClock();
		final var ctrl = createSingleCtrl(clock) //
				.setChargePointAbilities(cp -> cp //
						.setPhaseSwitch(new ApplyPhaseSwitch(TO_SINGLE_PHASE, new Internal()))) //
				.setElectricVehicleAbilities(ev -> ev //
						.setCanInterrupt(true)) //
				.setPhaseSwitching(AUTOMATIC) //
				.build();
		final var tracker = new EvseEnergyScheduler.EvsePenaltyTracker(ctrl.getParams(), clock);
		final var modes = new Mode[] { Mode.FORCE, Mode.MINIMUM, Mode.FORCE, Mode.ZERO, Mode.ZERO, Mode.FORCE,
				Mode.ZERO, Mode.ZERO, Mode.FORCE };
		final var powers = new int[] { 1000, 1000, 1000, 0, 0, 1000, 0, 0, 1000 };

		for (var i = 0; i < modes.length; i++) {
			tracker.onPeriod(//
					new GlobalOptimizationContext.Period.Quarter(i, ZonedDateTime.now(clock), null, null), //
					modes[i], powers[i]);
		}

		assertEquals(3, tracker.amountOfShortChargeOrNotChargeStates);
		assertEquals(2, tracker.amountOfSinglePeriodPhaseSwitches);
	}

}
