package io.openems.edge.controller.evse.cluster.powerdistribute;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.SINGLE_PHASE;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static io.openems.edge.controller.evse.single.Mode.FORCE;
import static io.openems.edge.controller.evse.single.Mode.MINIMUM;
import static io.openems.edge.controller.evse.single.Mode.SURPLUS;
import static io.openems.edge.controller.evse.single.Mode.ZERO;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;

import io.openems.edge.common.sum.DummySum;
import io.openems.edge.controller.evse.TestUtils;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.cluster.powerdistribute.ramp.LimitIncreaseByPercentageRamp;
import io.openems.edge.controller.evse.single.EvseSingleState;
import io.openems.edge.controller.evse.single.PhaseSwitching;
import io.openems.edge.controller.evse.single.Types;
import io.openems.edge.evse.api.common.ApplyPhaseSwitch.PhaseSwitchDirection;
import io.openems.edge.evse.api.common.ApplySetPoint;

class PowerDistributionTest {

	@Nested
	class ExternalControl {

		@Test
		void testExternalLimitsSurviveSnapshotSerialization() {
			final var clock = createDummyClock();
			final var params = TestUtils.createSingleCtrl(clock).setExternalMinChargePower(6_000)
					.setExternalMaxChargePower(10_000).setExternalStaticChargePower(8_000).build().getParams();
			final var serializer = io.openems.edge.controller.evse.single.Params.serializer(clock);
			final var restored = serializer.deserialize(serializer.serialize(params));

			assertEquals(6_000, restored.externalLimits().minChargePower());
			assertEquals(10_000, restored.externalLimits().maxChargePower());
			assertEquals(8_000, restored.externalLimits().staticChargePower());
		}

		@Test
		void testRampIsSkippedOnlyForExternalStaticSetPoint() {
			final var ability = new ApplySetPoint.Ability.Watt(THREE_PHASE, 4_140, 11_040);
			final var staticEntry = new PowerDistributionEntry(new PowerDistributionKey.Evse("static"),
					PowerDistributionEntry.Status.ACTIVE, FORCE, 0, ability, true);
			final var dynamicEntry = new PowerDistributionEntry(new PowerDistributionKey.Evse("dynamic"),
					PowerDistributionEntry.Status.ACTIVE, FORCE, 0, ability);
			staticEntry.setSetPointInWatt(10_000);
			dynamicEntry.setSetPointInWatt(10_000);
			final var entries = new PowerDistributionEntries(ImmutableList.of(staticEntry, dynamicEntry));
			final var ramp = new LimitIncreaseByPercentageRamp(
					EvsePowerDistributionManager.MAX_PERCENTAGE_CHANGE_PER_SECOND, createDummyClock());

			new PowerDistribution(entries, DistributionStrategy.EQUAL_POWER, 0).applyRamp(ramp);

			assertEquals(10_000, staticEntry.getSetPointInWatt());
			assertEquals(4_140, dynamicEntry.getSetPointInWatt());
		}

		@Test
		void testExternalMaximumChargePowerLimitsForceMode() {
			var sut = CalculateTester.generateControllers(1) //
					.set(0, c -> c //
							.setMode(FORCE) //
							.setExternalMaxChargePower(10_000)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(14493, sut.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void testExternalStaticChargePowerOverridesForceMode() {
			var sut = CalculateTester.generateControllers(1) //
					.set(0, c -> c //
							.setMode(FORCE) //
							.setExternalMinChargePower(6_000) //
							.setExternalMaxChargePower(10_000) //
							.setExternalStaticChargePower(8_000)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(11594, sut.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void testExternalMinimumChargePowerLimitsSurplusMode() {
			var sut = CalculateTester.generateControllers(1) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setExternalMinChargePower(6_000)) //
					.sum(s -> s //
							.withGridActivePower(-6_000)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(8_696, sut.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void testExternalStaticPowerDoesNotEnableZeroMode() {
			var sut = CalculateTester.generateControllers(1) //
					.set(0, c -> c //
							.setMode(ZERO) //
							.setExternalStaticChargePower(8_000)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(0, sut.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void testExternalStaticZeroForcesZeroMode() {
			var sut = CalculateTester.generateControllers(1) //
					.set(0, c -> c //
							.setMode(FORCE) //
							.setExternalMaxChargePower(10_000) //
							.setExternalStaticChargePower(0)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(0, sut.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void testExternalLimitsPreserveCurrentAndIdealPhaseAbilities() {
			final var params = TestUtils.createSingleCtrl(createDummyClock()) //
					.setMode(SURPLUS) //
					.setPhaseSwitching(PhaseSwitching.AUTOMATIC) //
					.setExternalMaxChargePower(8_000) //
					.setChargePointAbilities(cp -> cp //
							.setApplySetPoint(new ApplySetPoint.Ability.Ampere(SINGLE_PHASE, 6, 32)) //
							.setPhaseSwitchManual(PhaseSwitchDirection.TO_THREE_PHASE)) //
					.setElectricVehicleAbilities(ev -> ev //
							.setCanInterrupt(true)) //
					.build().getParams();
			final var manager = new EvsePowerDistributionManager(List.of(RunParams.map(params)),
					DistributionStrategy.EQUAL_POWER, null, io.openems.edge.controller.evse.cluster.LogVerbosity.NONE,
					new EvsePowerDistributionManager.SumExcessPowerSupplier(new DummySum()), createDummyClock());

			final var currentEntry = manager.mapDistributionEntryForSetPoint(RunParams.map(params));
			final var idealEntry = manager.mapDistributionEntryForIdealSetPoint(RunParams.map(params));

			assertEquals(SINGLE_PHASE, currentEntry.applySetPoint.phase());
			assertEquals(7_360, currentEntry.applySetPoint.max());
			assertNull(idealEntry.applySetPoint.phase());
			assertEquals(8_000, idealEntry.applySetPoint.max());
		}
	}

	@Test
	void test1() {
		var ct = CalculateTester.generateControllers(5); //
		ct.clock.leap(500, ChronoUnit.MILLIS);

		ct //
				.set(1, 2, 3, c -> c //
						.setMode(SURPLUS)) //
				.set(1, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Ampere(THREE_PHASE, 6, 16)))) //
				.sum(s -> s //
						.withGridActivePower(-32000)); //
		var sut = ct.execute(DistributionStrategy.EQUAL_POWER);

		assertEquals(0, sut.get(0).getApplySetPointInMilliAmpere());
		assertEquals(15, sut.get(1).getApplySetPointInAmpere());
		assertEquals(15916, sut.get(2).getApplySetPointInMilliAmpere());
		assertEquals(15458, sut.get(3).getApplySetPointInMilliAmpere());
		assertEquals(0, sut.get(4).getApplySetPointInMilliAmpere());

		assertArrayEquals(new int[] { 0, 15, 15916, 15458, 0 }, sut.getApplySetPoints());
	}

	@Test
	void test2() {
		var sut = CalculateTester.generateControllers(5) //
				.set(0, 4, c -> c //
						.setMode(FORCE)) //
				.set(1, 2, 3, c -> c //
						.setMode(SURPLUS)) //
				.sum(s -> s //
						.withGridActivePower(-27000)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 16000, 7130, 0, 0, 16000 }, sut.getApplySetPoints());
	}

	@Test
	void testRamp() {
		var ct = CalculateTester.generateControllers(5);

		ct //
				.set(1, 2, 3, c -> c //
						.setMode(SURPLUS)) //
				.set(1, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Ampere(THREE_PHASE, 6, 16)))) //
				.sum(s -> s //
						.withGridActivePower(-32000)) //
				.setRamp(new LimitIncreaseByPercentageRamp(
						EvsePowerDistributionManager.MAX_PERCENTAGE_CHANGE_PER_SECOND, ct.clock)); //
		var sut = ct.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 0, 6, 6000, 6000, 0 }, sut.getApplySetPoints());

		ct.ramp.setLastSetPoint(new PowerDistributionKey.Evse(sut.get(2).entry().ctrl().id()), 10000);
		ct.clock.leap(1000, ChronoUnit.MILLIS);

		// test initial ramp values

		sut = ct.execute(DistributionStrategy.EQUAL_POWER);
		assertArrayEquals(new int[] { 0, 6, 14928, 6181, 0 }, sut.getApplySetPoints());

		// test finished ramp values

		ct.clock.leap(50, SECONDS);
		sut = ct.execute(DistributionStrategy.EQUAL_POWER);
		assertArrayEquals(new int[] { 0, 15, 15916, 15454, 0 }, sut.getApplySetPoints());
	}

	@Test
	void testMinimumWithSurplus() {
		var sut = CalculateTester.generateControllers(3) //
				.set(0, c -> c //
						.setMode(FORCE)) //
				.set(1, 2, c -> c.setMode(MINIMUM)) //
				.sum(s -> s //
						.withGridActivePower(-27000)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 16000, 11565, 11565 }, sut.getApplySetPoints());
	}

	@Test
	void testMinimumWithoutSurplus() {
		var sut = CalculateTester.generateControllers(4) //
				.set(0, 3, c -> c //
						.setMode(FORCE)) //
				.set(1, 2, c -> c.setMode(MINIMUM)) //
				.sum(s -> s //
						.withGridActivePower(0)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 16000, 6000, 6000, 16000 }, sut.getApplySetPoints());
	}

	@Test
	void test3() {
		var sut = CalculateTester.generateControllers(5) //
				.set(1, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Ampere(THREE_PHASE, 6, 16)))) //
				.set(2, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)))) //
				.set(3, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Watt(SINGLE_PHASE, 1000, 5000)))) //
				.setAll(c -> c //
						.setMode(MINIMUM)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 6000, 6, 6000, 1380, 6000 }, sut.getApplySetPoints());
	}

	@Test
	void test4() {
		var sut = CalculateTester.generateControllers(5) //
				.set(1, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Ampere(THREE_PHASE, 6, 16)))) //
				.set(2, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)))) //
				.set(3, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Watt(SINGLE_PHASE, 1000, 5000)))) //
				.setAll(c -> c //
						.setMode(FORCE)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 16000, 16, 16000, 5000, 16000 }, sut.getApplySetPoints());
	}

	@Test
	void test5() {
		var sut = CalculateTester.generateControllers(5) //
				.set(0, c -> c //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.Ampere(SINGLE_PHASE, 6, 16)) //
								.setPhaseSwitchManual(PhaseSwitchDirection.TO_THREE_PHASE)) //
						.setElectricVehicleAbilities(ev -> ev //
								.setCanInterrupt(true))) //
				.setAll(c -> c //
						.setMode(FORCE) //
						.setPhaseSwitching(PhaseSwitching.FORCE_THREE_PHASE)) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertEquals(PhaseSwitchDirection.TO_THREE_PHASE, sut.get(0).getPhaseSwitchDirection());
		assertNull(sut.get(1).getPhaseSwitchDirection());
	}

	@Test
	void test6() {
		final var history = new Types.History();
		var sut = CalculateTester.generateControllers(5) //
				.set(0, c -> c //
						.setMode(SURPLUS) //
						.setChargePointAbilities(cp -> cp //
								.setIsReadyForCharging(false))) //
				.set(1, c -> c //
						.setMode(FORCE) //
						.setChargePointAbilities(cp -> cp //
								.setIsReadyForCharging(false))) //
				.set(2, c -> c //
						.setMode(ZERO) // zero stays zero
						.setChargePointAbilities(cp -> cp //
								.setIsReadyForCharging(false))) //
				.set(3, c -> c //
						.setMode(MINIMUM) //
						.setHistory(history))
				.set(4, c -> c //
						.setMode(FORCE)) // not-limited
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 0, 0, 0, 6000, 16000 }, sut.getApplySetPoints());
	}

	@Test
	void test7() {
		var sut = CalculateTester.generateControllers(2) //
				.sum(s -> s //
						.withGridActivePower(-29000)) //
				.set(0, c -> c //
						.setMode(SURPLUS) //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
								.setIsReadyForCharging(true)) //
						.setElectricVehicleAbilities(a -> a //
								.setThreePhaseLimitInMilliAmpere(6000, 32000))) //
				.set(1, c -> c //
						.setMode(SURPLUS) //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(SINGLE_PHASE, 6000, 32000)) //
								.setIsReadyForCharging(true))) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 31362, 32000 }, sut.getApplySetPoints());
	}

	@Test
	void test8() {
		var sut = CalculateTester.generateControllers(2) //
				.sum(s -> s //
						.withGridActivePower(-29000)) //
				.set(0, c -> c //
						.setMode(SURPLUS) //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(SINGLE_PHASE, 6000, 32000)) //
								.setIsReadyForCharging(true))) //
				.set(1, c -> c //
						.setMode(SURPLUS) //
						.setChargePointAbilities(cp -> cp //
								.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
								.setIsReadyForCharging(true)) //
						.setElectricVehicleAbilities(a -> a //
								.setThreePhaseLimitInMilliAmpere(6000, 32000))) //
				.execute(DistributionStrategy.EQUAL_POWER);

		assertArrayEquals(new int[] { 32000, 31362 }, sut.getApplySetPoints());
	}

	@Nested
	@DisplayName("testDelays()")
	class TestDelays {

		@Test
		void initialSurplusShouldCharge() {
			final var history = new Types.History();

			var sut = CalculateTester.generateControllers(1) //
					.sum(s -> s //
							.withGridActivePower(-500)) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setState(EvseSingleState.CHARGING) //
							.setHistory(history));

			var execution = sut.execute(DistributionStrategy.EQUAL_POWER);
			assertNotEquals(0, execution.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void shouldNotDirectlyStopSurplusCharge() {
			final var history = new Types.History();

			var sut = CalculateTester.generateControllers(1) //
					.sum(s -> s //
							.withGridActivePower(-500)) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setState(EvseSingleState.CHARGING) //
							.setHistory(history));

			for (int i = 0; i < 30; i++) {
				history.addEntry(sut.clock.instant(), 5000, 5000, 0, true);
				sut.clock.leap(1, SECONDS);
			}

			var execution = sut.execute(DistributionStrategy.EQUAL_POWER);
			assertNotEquals(0, execution.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void shouldStopSurplusChargeAfterOneMinute() {
			final var history = new Types.History();

			var sut = CalculateTester.generateControllers(1) //
					.sum(s -> s //
							.withGridActivePower(-500)) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setState(EvseSingleState.CHARGING) //
							.setHistory(history));

			for (int i = 0; i < 60; i++) {
				history.addEntry(sut.clock.instant(), 5000, 5000, 0, true);
				sut.clock.leap(1, SECONDS);
			}

			var execution = sut.execute(DistributionStrategy.EQUAL_POWER);
			assertEquals(0, execution.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void shouldNotDirectlyStartSurplusCharge() {
			final var history = new Types.History();

			var sut = CalculateTester.generateControllers(1) //
					.sum(s -> s //
							.withGridActivePower(-5000)) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setState(EvseSingleState.CHARGE_PAUSED) //
							.setHistory(history));

			var execution = sut.execute(DistributionStrategy.EQUAL_POWER);
			assertEquals(0, execution.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void shouldStartSurplusChargeAfterSomeTime() {
			final var history = new Types.History();

			var sut = CalculateTester.generateControllers(1) //
					.sum(s -> s //
							.withGridActivePower(-5000)) //
					.set(0, c -> c //
							.setMode(SURPLUS) //
							.setState(EvseSingleState.CHARGE_PAUSED) //
							.setHistory(history));

			for (int i = 0; i < 30; i++) {
				history.addEntry(sut.clock.instant(), 0, 0, 5000, true);
				sut.clock.leap(1, SECONDS);
			}

			var execution = sut.execute(DistributionStrategy.EQUAL_POWER);
			assertNotEquals(0, execution.get(0).getApplySetPointInMilliAmpere());
		}
	}

	@Nested
	@DisplayName("Surplus ESS Priority Tests")
	class SurplusEssPriorityTests {

		@Test
		void shouldCalculateExcessBudgetWithEssChargingAt80PercentSoc() {
			// 15 kW PV surplus, 10 kW ESS charge -> 5 kW grid export; minus 200 W buffer ->
			// 4800 W
			final var sum = new DummySum() //
					.withEssSoc(80) //
					.withEssDischargePower(-10000) //
					.withGridActivePower(-5000);
			final var supplier = new EvsePowerDistributionManager.SumExcessPowerSupplier(sum, true);

			assertEquals(4800, supplier.getTotalExcessPower(0));

			var execution = CalculateTester.generateControllers(1) //
					.setSurplusEssHasPriority(true) //
					.set(0, c -> c.setMode(SURPLUS)) //
					.sum(s -> s //
							.withEssSoc(80) //
							.withEssDischargePower(-10000) //
							.withGridActivePower(-5000)) //
					.execute(DistributionStrategy.EQUAL_POWER);
			assertEquals(6957, execution.get(0).getApplySetPointInMilliAmpere());
		}

		@Test
		void shouldReduceExcessBudgetDuringOngoingEvChargeWithNonFullEssAndZeroGrid() {
			final var sum = new DummySum() //
					.withEssSoc(80) //
					.withEssDischargePower(-4000) //
					.withGridActivePower(0);
			final var supplier = new EvsePowerDistributionManager.SumExcessPowerSupplier(sum, true);

			assertEquals(5800, supplier.getTotalExcessPower(6000));
			assertEquals(0, supplier.getTotalExcessPower(150));
		}

		@Test
		void shouldKeepUnchangedBehaviorWhenEssPriorityIsDisabled() {
			final var sum = new DummySum() //
					.withEssSoc(80) //
					.withEssDischargePower(-10000) //
					.withGridActivePower(-5000);
			final var supplier = new EvsePowerDistributionManager.SumExcessPowerSupplier(sum, false);

			assertEquals(15000, supplier.getTotalExcessPower(0));
		}

		@Test
		void shouldRespectSocBoundaryAndMissingSoc() {
			final var sumAt97 = new DummySum() //
					.withEssSoc(97) //
					.withEssDischargePower(-10000) //
					.withGridActivePower(-5000);
			assertEquals(4800,
					new EvsePowerDistributionManager.SumExcessPowerSupplier(sumAt97, true).getTotalExcessPower(0));

			final var sumAt98 = new DummySum() //
					.withEssSoc(98) //
					.withEssDischargePower(-10000) //
					.withGridActivePower(-5000);
			assertEquals(15000,
					new EvsePowerDistributionManager.SumExcessPowerSupplier(sumAt98, true).getTotalExcessPower(0));

			final var sumMissingSoc = new DummySum() //
					.withEssDischargePower(-10000) //
					.withGridActivePower(-5000);
			assertEquals(15000, new EvsePowerDistributionManager.SumExcessPowerSupplier(sumMissingSoc, true)
					.getTotalExcessPower(0));
		}

		@Test
		void shouldSubtractActiveEssDischargeImmediately() {
			final var sum = new DummySum() //
					.withEssSoc(80) //
					.withEssDischargePower(4000) //
					.withGridActivePower(0);
			final var supplier = new EvsePowerDistributionManager.SumExcessPowerSupplier(sum, true);

			assertEquals(1800, supplier.getTotalExcessPower(6000));
			assertEquals(0, supplier.getTotalExcessPower(4000));
		}

		@Test
		void shouldPreserveExistingModesAndMinimumPowerWithEssPriority() {
			// ESS charging at 10 kW, 0 W grid export -> 0 W excess budget
			var executionWithoutExcess = CalculateTester.generateControllers(4) //
					.setSurplusEssHasPriority(true) //
					.set(0, c -> c.setMode(ZERO)) //
					.set(1, c -> c.setMode(SURPLUS)) //
					.set(2, c -> c.setMode(MINIMUM)) //
					.set(3, c -> c.setMode(FORCE)) //
					.sum(s -> s //
							.withEssSoc(80) //
							.withEssDischargePower(-10000) //
							.withGridActivePower(0)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertArrayEquals(new int[] { 0, 0, 6000, 16000 }, executionWithoutExcess.getApplySetPoints());

			// 10 kW grid export -> 9800 W excess budget; MINIMUM uses remaining excess
			// above
			// guaranteed min
			var executionWithExcess = CalculateTester.generateControllers(1) //
					.setSurplusEssHasPriority(true) //
					.set(0, c -> c.setMode(MINIMUM)) //
					.sum(s -> s //
							.withEssSoc(80) //
							.withEssDischargePower(-10000) //
							.withGridActivePower(-10000)) //
					.execute(DistributionStrategy.EQUAL_POWER);

			assertEquals(14203, executionWithExcess.get(0).getApplySetPointInMilliAmpere());
		}
	}
}
