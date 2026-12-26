package io.openems.edge.controller.ess.sohcycle;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.sum.Sum.ChannelId.PRODUCTION_DC_ACTUAL_POWER;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.MEASURED_CAPACITY;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.STATE_MACHINE;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycleImpl.ZERO_WATT_POWER;
import static io.openems.edge.ess.api.ManagedSymmetricEss.ChannelId.ALLOWED_CHARGE_POWER;
import static io.openems.edge.ess.api.ManagedSymmetricEss.ChannelId.ALLOWED_DISCHARGE_POWER;
import static io.openems.edge.ess.api.ManagedSymmetricEss.ChannelId.SET_ACTIVE_POWER_EQUALS;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MAX_CELL_VOLTAGE;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MIN_CELL_VOLTAGE;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.SOC;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.common.test.TimeLeapClock;
import io.openems.common.utils.ReflectionUtils;
import io.openems.edge.common.channel.ChannelUtils;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.ess.sohcycle.statemachine.StateMachine;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.ess.test.DummyPower;

class ControllerEssSohCycleTest {

	private static final int DEFAULT_MAX_APPARENT_POWER = 10_000;
	private static final int WAIT_TIME_MINUTES = 30;

	@Test
	void testCompleteSohCycleFromIdleToDone() throws Exception {
		final var clock = createDummyClock();
		final var controller = new ControllerEssSohCycleImpl();
		createControllerTest(clock, controller, true) //
				.next(new TestCase() //
						.input(STATE_MACHINE, StateMachine.State.IDLE) //
						.input("ess0", SOC, 50)) //
				.next(new TestCase("Preparing Reference") //
						.output(STATE_MACHINE, StateMachine.State.PREPARE)) //
				.next(new TestCase() //
						.input("ess0", SOC, 0)) //
				.next(new TestCase("Reference: start charging") //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING)) //
				.next(new TestCase() //
						.input("ess0", SOC, 100)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT)) //
				.next(new TestCase("Waiting 30 minutes")//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_DISCHARGING)) //
				.next(new TestCase() //
						.input("ess0", SOC, 0)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_DISCHARGING_WAIT)) //
				.next(new TestCase("Waiting 30 minutes")//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase() //
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, 50_000L) //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING)) //
				.next(new TestCase() //
						.input("ess0", SOC, 100)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING_WAIT)) //
				.next(new TestCase("Waiting 30 minutes")//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase() //
						.input("ess0", MIN_CELL_VOLTAGE, 3200) //
						.input("ess0", MAX_CELL_VOLTAGE, 3250) //
						.output(STATE_MACHINE, StateMachine.State.CHECK_BALANCING)) //
				.next(new TestCase("Measurement discharge ongoing") //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)) //
				.next(new TestCase() //
						.input("ess0", SOC, 0)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING_WAIT)) //
				.next(new TestCase("Waiting 30 minutes")//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase()//
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, 65_000L)//
						.output(STATE_MACHINE, StateMachine.State.EVALUATE_RESULT)) //
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.DONE)//
						.outputReadValue(MEASURED_CAPACITY, 15_000L)) //
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.IDLE)//
						.outputReadValue(MEASURED_CAPACITY, 15_000L)//
						.onAfterControllersCallbacks(() -> {
							DummyConfigurationAdmin cm = ReflectionUtils.getValueViaReflection(controller, "cm");
							var isRunning = cm.getOrCreateEmptyConfiguration(controller.servicePid())
									.getProperty("isRunning");
							assertEquals(Boolean.FALSE, isRunning, "Running should switch to false after DONE->IDLE");
						})) //
				.deactivate();

	}

	@ParameterizedTest(name = "maxApparentPower={0}, capacity={1}")
	@CsvSource({ //
			"10000, 5000", //
			"1000, 10000" //
	})
	void testPrepareForReferenceCycle(int maxApparentPower, int capacity) throws Exception {
		createControllerTest(new ControllerEssSohCycleImpl(), false, maxApparentPower, capacity) //
				.next(new TestCase() //
						.input(STATE_MACHINE, StateMachine.State.IDLE) //
						.input("ess0", SOC, 50)) //
				.next(new TestCase("Preparing Reference") //
						.output(STATE_MACHINE, StateMachine.State.PREPARE)) //
				.next(new TestCase("Verify power is being set while discharging") //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 1000)) //
				.next(new TestCase() //
						.input("ess0", SOC, 0)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING)) //
				.deactivate();
	}

	@Test
	void testWaitResetsRampAndPreservesDcCompensation() throws Exception {
		final var clock = createDummyClock();
		final var controller = new ControllerEssSohCycleImpl(StateMachine.State.REFERENCE_CYCLE_CHARGING, null);
		createControllerTest(clock, controller) //
				.next(new TestCase("Charging before WAIT") //
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, 1000) //
						.input("ess0", SOC, 50) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, -1000)) //
				.next(new TestCase("Reach charging endpoint") //
						.input("ess0", SOC, 100) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 1000)) //
				.next(new TestCase("First WAIT cycle requests neutral battery power with DC production") //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 1000)) //
				.next(new TestCase("WAIT requests zero ESS power without DC production") //
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, 0) //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER)) //
				.next(new TestCase("Still resting just before 30 minutes") //
						.timeleap(clock, WAIT_TIME_MINUTES * 60 - 1, ChronoUnit.SECONDS) //
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, 2000) //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 2000)) //
				.next(new TestCase("Last WAIT cycle at 30 minutes") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 2000)) //
				.next(new TestCase("Normal transition after WAIT") //
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, 2000) //
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_DISCHARGING) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 2100)) //
				.next(new TestCase("Continue ramping with DC compensation") //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 2200)) //
				.deactivate();
	}

	@ParameterizedTest(name = "{0} ramps until {1}")
	@MethodSource("rampCases")
	void testCycleWithPowerRampUp(StateMachine.State activeState, StateMachine.State waitState, int[] socSamples,
			int powerSign) throws Exception {
		final var rampStep = (int) (DEFAULT_MAX_APPARENT_POWER * 0.01);
		final var test = createControllerTest(ControllerEssSohCycleImpl.startIn(activeState));

		for (int i = 0; i < socSamples.length; i++) {
			final var description = i == socSamples.length - 1 ? "Enter WAIT at SoC endpoint"
					: i < 5 ? "Cycle " + (i + 1) + ": Ramp step" : "Continue at SoC";
			final var testCase = new TestCase(description) //
					.input("ess0", SOC, socSamples[i]);

			if (i < socSamples.length - 1) {
				testCase.output(STATE_MACHINE, activeState);
			}

			if (i == socSamples.length - 1) {
				testCase.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER);
			} else {
				testCase.output("ess0", SET_ACTIVE_POWER_EQUALS, powerSign * rampStep * (i + 1));
			}

			test.next(testCase);
		}

		test //
				.next(new TestCase("WAIT requests zero power without resetting the ramp")//
						.output(STATE_MACHINE, waitState)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER))//
				.deactivate();
	}

	static Stream<Arguments> rampCases() {
		return Stream.of(//
				Arguments.of(StateMachine.State.REFERENCE_CYCLE_CHARGING,
						StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT, new int[] { 0, 10, 20, 30, 40, 80, 100 }, -1), //
				Arguments.of(StateMachine.State.REFERENCE_CYCLE_DISCHARGING,
						StateMachine.State.REFERENCE_CYCLE_DISCHARGING_WAIT, new int[] { 100, 90, 80, 70, 60, 20, 0 },
						1), //
				Arguments.of(StateMachine.State.MEASUREMENT_CYCLE_CHARGING,
						StateMachine.State.MEASUREMENT_CYCLE_CHARGING_WAIT, new int[] { 0, 10, 20, 30, 40, 80, 100 },
						-1), //
				Arguments.of(StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING,
						StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING_WAIT, new int[] { 100, 90, 80, 70, 60, 20, 0 },
						1));
	}

	@Test
	void testMeasurementBaselineCapturedAndAvailableAtEvaluate() throws Exception {
		final var clock = createDummyClock();
		final var controller = new ControllerEssSohCycleImpl();
		final var test = this.setupTestAndRunToMeasurementCycleDischarging(clock, controller);
		final long baselineWh = 12_345L;
		test.next(new TestCase()//
				.input("ess0", MIN_CELL_VOLTAGE, 3200)//
				.input("ess0", MAX_CELL_VOLTAGE, 3250)//
				.output(STATE_MACHINE, StateMachine.State.CHECK_BALANCING))//
				.next(new TestCase()//
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, baselineWh)//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING))
				.next(new TestCase()//
						.input("ess0", SOC, 0))
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING_WAIT))//
				.next(new TestCase()//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				// TEST: Baseline still available at EvaluateResult
				.next(new TestCase("Baseline persists at EvaluateResult")//
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, baselineWh + 5_000L)//
						.output(STATE_MACHINE, StateMachine.State.EVALUATE_RESULT)//
						.onAfterControllersCallbacks(() -> this.assertBaseline(controller, baselineWh)))
				.next(new TestCase("Baseline persists at DONE")//
						.output(STATE_MACHINE, StateMachine.State.DONE)//
						.onAfterControllersCallbacks(() -> this.assertBaseline(controller, baselineWh)))
				.next(new TestCase("Baseline persists in IDLE")//
						.output(STATE_MACHINE, StateMachine.State.IDLE))
				.deactivate();
	}

	@Test
	void testMeasuredCapacityClearedWhenStartingNewCycle() throws Exception {
		final var controller = new ControllerEssSohCycleImpl();
		final var test = createControllerTest(controller);

		// Manually set a measured capacity value to simulate a completed cycle
		ChannelUtils.setValue(controller, ControllerEssSohCycle.ChannelId.MEASURED_CAPACITY, 15_000L);

		test.next(//
				new TestCase("IDLE state with previous measured capacity")//
						.input(STATE_MACHINE, StateMachine.State.IDLE)//
						.input("ess0", SOC, 50)//
						.outputReadValue(MEASURED_CAPACITY, 15_000L))//
				.next(new TestCase("Starting a new run clears previous measured capacity")//
						.output(STATE_MACHINE, StateMachine.State.PREPARE)//
						.outputReadValue(MEASURED_CAPACITY, null)) //
				.deactivate();
	}

	@Test
	void testPrepareReferenceSkipsReferenceCycleWhenDisabled() throws Exception {
		createControllerTest() //
				.next(new TestCase()//
						.input(STATE_MACHINE, StateMachine.State.IDLE)//
						.input("ess0", SOC, 50))//
				.next(new TestCase("Preparing Reference")//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase()//
						.input("ess0", SOC, 0))//
				.next(new TestCase("Should skip Reference Cycle and go directly to Measurement Cycle")//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING))//
				.deactivate();
	}

	@Test
	void testPrepareSkipsPrechargeWhenTargetSocAlreadyReached() throws Exception {
		createControllerTest() //
				.next(new TestCase()//
						.input(STATE_MACHINE, StateMachine.State.IDLE)//
						.input("ess0", SOC, 0)//
						// Even with discharge unavailable, target SoC is already reached, so no
						// precharge is required.
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0))//
				.next(new TestCase("Preparing Reference")//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Target SoC already reached: no precharge, proceed with existing flow")//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING))//
				.deactivate();
	}

	@Test
	void testPrepareContinuesNormalDischargeWithoutPrecharge() throws Exception {
		createControllerTest() //
				.next(new TestCase()//
						.input(STATE_MACHINE, StateMachine.State.IDLE)//
						.input("ess0", SOC, 100)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000))//
				.next(new TestCase("Undefined discharge capability: keeps normal PREPARE power request")//
						.input("ess0", SOC, 100)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, null)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 2000)) //
				.next(new TestCase("SoC is low but above 0%: stays in PREPARE")//
						.input("ess0", SOC, 50)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE)) //
				.next(new TestCase("SoC reaches 0%: remains in PREPARE for this cycle")//
						.input("ess0", SOC, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Reached 0%: proceeds with existing flow")//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING))//
				.deactivate();
	}

	@Test
	void testPreparePrechargeResetsDischargeRampBeforeCharging() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.PREPARE)) //
				.next(new TestCase("PREPARE establishes a positive discharge ramp") //
						.input("ess0", SOC, 50) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 100) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE)) //
				.next(new TestCase("Entering PREPARE_PRECHARGE requests neutral battery power") //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE)) //
				.next(new TestCase("PREPARE_PRECHARGE ramps into negative charging power") //
						.input("ess0", SOC, 50) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, -100) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE)) //
				.next(new TestCase("Charging ramp continues from zero") //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, -200) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE)) //
				.deactivate();
	}

	@Test
	void testPrepareRecoveryIsSingleUseAndSecondBlockMustBeContinuousForFiveMinutes() throws Exception {
		final var clock = createDummyClock();
		createControllerTest(clock, new ControllerEssSohCycleImpl()) //
				.next(new TestCase()//
						.input(STATE_MACHINE, StateMachine.State.IDLE)//
						.input("ess0", SOC, 50) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0))//
				.next(new TestCase("Preparing Reference")//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("First discharge block: enters PREPARE_PRECHARGE")//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("Discharge becomes available: returns to PREPARE")//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("PREPARE resumes normal discharging")//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Second block starts endpoint timer")//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Recovery within five minutes resets the blocking interval")//
						.timeleap(clock, 299, ChronoUnit.SECONDS)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("A new block starts a fresh interval")//
						.timeleap(clock, 1, ChronoUnit.SECONDS)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Undefined capability clears the blocking interval")//
						.timeleap(clock, 299, ChronoUnit.SECONDS)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, null)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Undefined capability is not endpoint confirmation")//
						.timeleap(clock, 1, ChronoUnit.SECONDS)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Still blocked before a continuous five minutes")//
						.timeleap(clock, 299, ChronoUnit.SECONDS)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Continuous second block accepts lower endpoint")//
						.timeleap(clock, 1, ChronoUnit.SECONDS)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER))//
				.next(new TestCase("Continue through PREPARE's normal next state")//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING))//
				.deactivate();
	}

	@ParameterizedTest
	@CsvSource({ //
			"0, 1799", //
			"1000, 1799", //
			"0, 1800", //
			"1000, 1800" //
	})
	void testPreparePrechargeReturnsToPrepareWhenDischargeRestoredBeforeOrAtTimeout(int dcProduction,
			int recoveryAfterSeconds) throws Exception {
		final var clock = createDummyClock();
		createControllerTest(clock, new ControllerEssSohCycleImpl(StateMachine.State.PREPARE_PRECHARGE, null)) //
				.next(new TestCase("PREPARE_PRECHARGE charges while waiting")//
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, dcProduction)//
						.input("ess0", SOC, 50)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, dcProduction - 2000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("Still charging after the former five-minute timeout")//
						.timeleap(clock, 5, ChronoUnit.MINUTES)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, dcProduction - 2000)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("Discharge recovery wins before or exactly at timeout")//
						.timeleap(clock, recoveryAfterSeconds - 300, ChronoUnit.SECONDS)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 1000)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, dcProduction)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("PREPARE discharge ramps from zero")//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, dcProduction + 100)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.next(new TestCase("Continue ramping in the discharge direction")//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, dcProduction + 200)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))//
				.deactivate();
	}

	@Test
	void testPreparePrechargeAbortsAfterThirtyMinutesWithoutRecovery() throws Exception {
		final var clock = createDummyClock();
		createControllerTest(clock, new ControllerEssSohCycleImpl(StateMachine.State.PREPARE_PRECHARGE, null)) //
				.next(new TestCase("PREPARE_PRECHARGE waits when charge is unavailable") //
						.input("ess0", SOC, 50)//
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)//
						.input("ess0", ALLOWED_CHARGE_POWER, 0)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("Discharge remains blocked before timeout")//
						.timeleap(clock, 1799, ChronoUnit.SECONDS)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("No recovery at timeout aborts the cycle")//
						.timeleap(clock, 1, ChronoUnit.SECONDS)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE)//
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER))//
				.next(new TestCase("Timeout does not continue into a charging cycle")//
						.output(STATE_MACHINE, StateMachine.State.ERROR_ABORT))//
				.deactivate();
	}

	@Test
	void testPreparePrechargeAbortsWhenRequiredPowerDetailsAreMissing() throws Exception {
		final var controller = new ControllerEssSohCycleImpl(StateMachine.State.PREPARE_PRECHARGE, null);
		createControllerTest(controller, false, DEFAULT_MAX_APPARENT_POWER, null) //
				.next(new TestCase("Missing capacity prevents a valid PREPARE_PRECHARGE power request") //
						.input("ess0", SOC, 50) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE)) //
				.next(new TestCase("Missing required power details abort the run") //
						.output(STATE_MACHINE, StateMachine.State.ERROR_ABORT)) //
				.deactivate();
	}

	@Test
	void testPreparePrechargeDoesNotTreatUndefinedDischargeAsRecovery() throws Exception {
		final var clock = createDummyClock();
		createControllerTest(clock, new ControllerEssSohCycleImpl(StateMachine.State.PREPARE_PRECHARGE, null)) //
				.next(new TestCase("Undefined discharge capability is not recovery")//
						.input("ess0", SOC, 50)//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.next(new TestCase("Remain in recovery while discharge availability is undefined")//
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE))//
				.deactivate();
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void testPreparePrechargeTimeoutAtNominalSocAborts(boolean referenceCycleEnabled) throws Exception {
		final var clock = createDummyClock();
		final var controller = new ControllerEssSohCycleImpl(StateMachine.State.PREPARE_PRECHARGE, null);
		createControllerTest(clock, controller, referenceCycleEnabled) //
				.next(new TestCase("Start recovery") //
						.input("ess0", SOC, 50) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, 0)) //
				.next(new TestCase("Remain in recovery just before timeout") //
						.timeleap(clock, 1799, ChronoUnit.SECONDS) //
						.output(STATE_MACHINE, StateMachine.State.PREPARE_PRECHARGE)) //
				.next(new TestCase("Abort at timeout even at nominal lower endpoint") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.input("ess0", SOC, 0) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, ZERO_WATT_POWER)) //
				.next(new TestCase("Neither reference nor measurement charging follows timeout") //
						.output(STATE_MACHINE, StateMachine.State.ERROR_ABORT))//
				.deactivate();
	}

	// Helper methods for baseline tests

	/**
	 * Sets up test controller and runs through IDLE -> PREPARE_REFERENCE ->
	 * REFERENCE cycles to reach MEASUREMENT_CYCLE_DICHARGING state.
	 *
	 * @param clock      the clock to use for time leaps
	 * @param controller the controller instance to test
	 * @return the controller test instance at MEASUREMENT_CYCLE_CHARGING state
	 */
	private ControllerTest setupTestAndRunToMeasurementCycleDischarging(TimeLeapClock clock,
			ControllerEssSohCycleImpl controller) throws Exception {
		return createControllerTest(clock, controller, true) //
				.next(new TestCase()//
						.input(STATE_MACHINE, StateMachine.State.IDLE) //
						.input("ess0", SOC, 50))//
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.PREPARE))
				.next(new TestCase()//
						.input("ess0", SOC, 0))
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING))
				.next(new TestCase()//
						.input("ess0", SOC, 100))
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_CHARGING_WAIT))
				.next(new TestCase() //
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_DISCHARGING))
				.next(new TestCase()//
						.input("ess0", SOC, 0))
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.REFERENCE_CYCLE_DISCHARGING_WAIT))
				.next(new TestCase() //
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES))//
				.next(new TestCase()//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING))
				// Complete measurement charging
				.next(new TestCase()//
						.input("ess0", SOC, 100))
				.next(new TestCase("Wait completes, still in WAIT")//
						.timeleap(clock, WAIT_TIME_MINUTES, ChronoUnit.MINUTES)//
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_CHARGING_WAIT));
	}

	private void assertBaseline(ControllerEssSohCycleImpl controller, long expected) {
		assertEquals(Long.valueOf(expected), controller.getMeasurementStartEnergyWh());
	}

	private static ControllerTest createControllerTest() throws Exception {
		return createControllerTest(new ControllerEssSohCycleImpl());
	}

	private static ControllerTest createControllerTest(ControllerEssSohCycleImpl controller) throws Exception {
		final var clock = createDummyClock();
		return createControllerTest(clock, controller);
	}

	private static ControllerTest createControllerTest(TimeLeapClock clock, ControllerEssSohCycleImpl controller)
			throws Exception {
		return createControllerTest(clock, controller, false);
	}

	private static ControllerTest createControllerTest(TimeLeapClock clock, ControllerEssSohCycleImpl controller,
			boolean referenceCycleEnabled) throws Exception {
		return createControllerTest(clock, controller, referenceCycleEnabled, DEFAULT_MAX_APPARENT_POWER, 10_000);
	}

	private static ControllerTest createControllerTest(ControllerEssSohCycleImpl controller,
			boolean referenceCycleEnabled, int maxApparentPower, Integer capacity) throws Exception {
		final var clock = createDummyClock();
		return createControllerTest(clock, controller, referenceCycleEnabled, maxApparentPower, capacity);
	}

	private static ControllerTest createControllerTest(TimeLeapClock clock, ControllerEssSohCycleImpl controller,
			boolean referenceCycleEnabled, int maxApparentPower, Integer capacity) throws Exception {
		final var ess = new DummyManagedSymmetricEss("ess0") //
				.withMaxApparentPower(maxApparentPower) //
				.withCapacity(capacity);
		new DummyPower(maxApparentPower) //
				.addEss(ess);
		return new ControllerTest(controller) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("ess", ess) //
				.addReference("sum", new DummySum()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setRunning(true) //
						.setReferenceCycleEnabled(referenceCycleEnabled) //
						.build());
	}
}
