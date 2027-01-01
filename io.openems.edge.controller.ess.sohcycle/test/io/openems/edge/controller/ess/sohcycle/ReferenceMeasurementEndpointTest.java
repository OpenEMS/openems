package io.openems.edge.controller.ess.sohcycle;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.common.utils.FunctionUtils.doNothing;
import static io.openems.edge.common.sum.Sum.ChannelId.PRODUCTION_DC_ACTUAL_POWER;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.IS_MEASURED;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.MEASURED_CAPACITY;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.SOH_PERCENT;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.STATE_MACHINE;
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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.common.test.TimeLeapClock;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.ess.sohcycle.statemachine.StateMachine.State;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.ess.test.DummyPower;

class ReferenceMeasurementEndpointTest {

	private static Stream<Arguments> phases() {
		return Stream.of(//
				Arguments.of(State.REFERENCE_CYCLE_CHARGING, State.REFERENCE_CYCLE_CHARGING_WAIT, true),
				Arguments.of(State.REFERENCE_CYCLE_DISCHARGING, State.REFERENCE_CYCLE_DISCHARGING_WAIT, false),
				Arguments.of(State.MEASUREMENT_CYCLE_CHARGING, State.MEASUREMENT_CYCLE_CHARGING_WAIT, true),
				Arguments.of(State.MEASUREMENT_CYCLE_DISCHARGING, State.MEASUREMENT_CYCLE_DISCHARGING_WAIT, false));
	}

	private static Stream<Arguments> representativeTimerResetPhases() {
		return Stream.of(//
				Arguments.of(State.REFERENCE_CYCLE_CHARGING, State.REFERENCE_CYCLE_CHARGING_WAIT, true, false), //
				Arguments.of(State.REFERENCE_CYCLE_CHARGING, State.REFERENCE_CYCLE_CHARGING_WAIT, true, true), //
				Arguments.of(State.MEASUREMENT_CYCLE_DISCHARGING, State.MEASUREMENT_CYCLE_DISCHARGING_WAIT, false,
						false), //
				Arguments.of(State.MEASUREMENT_CYCLE_DISCHARGING, State.MEASUREMENT_CYCLE_DISCHARGING_WAIT, false,
						true));
	}

	@ParameterizedTest
	@CsvSource({ //
			"true, false", //
			"false, false", //
			"true, true", //
			"false, true" //
	})
	void oppositeDirectionRampsFromZeroAfterWait(boolean charging, boolean earlyEndpoint) throws Exception {
		var active = charging ? State.REFERENCE_CYCLE_CHARGING : State.REFERENCE_CYCLE_DISCHARGING;
		var wait = charging ? State.REFERENCE_CYCLE_CHARGING_WAIT : State.REFERENCE_CYCLE_DISCHARGING_WAIT;
		var next = charging ? State.REFERENCE_CYCLE_DISCHARGING : State.MEASUREMENT_CYCLE_CHARGING;
		int sign = charging ? -1 : 1;
		int initialSoc = charging ? 97 : 7;
		int endpointSoc = charging ? 100 : 0;

		final var clock = createDummyClock();
		createTest(clock, active) //
				.next(new TestCase("Establish ramp in the original direction") //
						.input("ess0", SOC, initialSoc) //
						.input("ess0", //
								charging ? ALLOWED_CHARGE_POWER : ALLOWED_DISCHARGE_POWER,
								earlyEndpoint ? 0 : sign * 1000) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, sign * 100)) //
				.next(new TestCase("Continue ramp before endpoint") //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, sign * 200)) //
				.next(new TestCase("Accept nominal or early endpoint") //
						.timeleap(clock, 5, ChronoUnit.MINUTES) //
						.input("ess0", SOC, earlyEndpoint ? initialSoc : endpointSoc) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0)) //
				.next(new TestCase("WAIT holds neutral battery power") //
						.output(STATE_MACHINE, wait) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0)) //
				.next(new TestCase("Finish WAIT with neutral battery power") //
						.timeleap(clock, 30, ChronoUnit.MINUTES) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0)) //
				.next(new TestCase("First opposite-direction ramp step starts at zero") //
						.output(STATE_MACHINE, next) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, -sign * 100)) //
				.next(new TestCase("Normal ramp continues in the new direction") //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, -sign * 200)) //
				.deactivate();
	}

	@ParameterizedTest
	@MethodSource("phases")
	void nominalEndpointHasPriorityOverBlocking(State initialState, State wait, boolean charging) throws Exception {
		final var clock = createDummyClock();
		createTest(clock, initialState) //
				.next(new TestCase("Start blocked below nominal endpoint") //
						.input("ess0", SOC, charging ? 97 : 7) //
						.input("ess0", charging ? ALLOWED_CHARGE_POWER : ALLOWED_DISCHARGE_POWER, 0) //
						.output(STATE_MACHINE, initialState)) //
				.next(new TestCase("Nominal endpoint completes without waiting five minutes") //
						.timeleap(clock, 1, ChronoUnit.MINUTES) //
						.input("ess0", SOC, charging ? 100 : 0)) //
				.next(new TestCase("Normal WAIT state") //
						.output(STATE_MACHINE, wait) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0)) //
				.deactivate();
	}

	@ParameterizedTest
	@MethodSource("phases")
	void continuousBlockingCompletesAtExactlyFiveMinutes(State initialState, State wait, boolean charging)
			throws Exception {
		final var clock = createDummyClock();
		final var ctrl = ControllerEssSohCycleImpl.startIn(initialState);
		createTest(ctrl, clock) //
				.next(new TestCase("Start blocked without initial onEntry") //
						.input("_sum", PRODUCTION_DC_ACTUAL_POWER, 1000) //
						.input("ess0", SOC, charging ? 97 : 7) //
						.input("ess0", charging ? ALLOWED_CHARGE_POWER : ALLOWED_DISCHARGE_POWER, 0) //
						.input("ess0", MIN_CELL_VOLTAGE, 3200) //
						.input("ess0", MAX_CELL_VOLTAGE, 3300) //
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, 12_000L) //
						.output(STATE_MACHINE, initialState) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, charging ? 900 : 1100)) //
				.next(new TestCase("Still active just before five minutes") //
						.timeleap(clock, 299, ChronoUnit.SECONDS) //
						.output(STATE_MACHINE, initialState) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, charging ? 800 : 1200)) //
				.next(new TestCase("Accepted endpoint requests zero battery power with DC production") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 1000) //
						.onAfterControllersCallbacks(() -> {
							switch (initialState) {
							case State.MEASUREMENT_CYCLE_CHARGING -> {
								assertEquals(3200, ctrl.getMeasurementChargingMinVoltage());
								assertEquals(3300, ctrl.getMeasurementChargingMaxVoltage());
							}
							case MEASUREMENT_CYCLE_DISCHARGING //
								-> assertEquals(12_000L, ctrl.getMeasurementStartEnergyWh());
							default -> doNothing();
							}
						})) //
				.next(new TestCase("Same successful WAIT path") //
						.output(STATE_MACHINE, wait) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 1000)) //
				.deactivate();
	}

	@ParameterizedTest(name = "{0} charging={2} undefined={3}")
	@MethodSource("representativeTimerResetPhases")
	void interruptedBlockingResetsTimer(State initialState, State wait, boolean charging, boolean undefined)
			throws Exception {
		var allowedPower = charging ? ALLOWED_CHARGE_POWER : ALLOWED_DISCHARGE_POWER;
		final var clock = createDummyClock();
		createTest(clock, initialState) //
				.next(new TestCase("Start blocked") //
						.input("ess0", SOC, charging ? 97 : 7) //
						.input("ess0", allowedPower, 0)) //
				.next(new TestCase("Interruption clears timer and preserves normal power request") //
						.timeleap(clock, 299, ChronoUnit.SECONDS) //
						.input("ess0", allowedPower, undefined ? null : charging ? -1000 : 1000) //
						.output(STATE_MACHINE, initialState) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, charging ? -200 : 200)) //
				.next(new TestCase("Undefined or recovered capability cannot confirm endpoint") //
						.timeleap(clock, 5, ChronoUnit.MINUTES) //
						.output(STATE_MACHINE, initialState)) //
				.next(new TestCase("New explicit block starts a fresh interval") //
						.input("ess0", allowedPower, 0) //
						.output(STATE_MACHINE, initialState)) //
				.next(new TestCase("Still blocked for less than five new minutes") //
						.timeleap(clock, 299, ChronoUnit.SECONDS) //
						.output(STATE_MACHINE, initialState)) //
				.next(new TestCase("Five new minutes completes with zero power") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0)) //
				.next(new TestCase("Successful WAIT") //
						.output(STATE_MACHINE, wait)) //
				.deactivate();
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void measurementDischargePreservesEnergyThroughEvaluation(boolean earlyEndpoint) throws Exception {
		final var clock = createDummyClock();
		final var ctrl = ControllerEssSohCycleImpl.startIn(State.MEASUREMENT_CYCLE_DISCHARGING);
		createTest(ctrl, clock) //
				.next(new TestCase("Capture discharge baseline") //
						.input("ess0", SOC, 7) //
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, 12_000L) //
						.input("ess0", ALLOWED_DISCHARGE_POWER, earlyEndpoint ? 0 : 1000)) //
				.next(new TestCase("Complete at nominal or physical endpoint") //
						.timeleap(clock, 5, ChronoUnit.MINUTES) //
						.input("ess0", SOC, earlyEndpoint ? 7 : 0) //
						.input("ess0", ACTIVE_DISCHARGE_ENERGY, 17_000L)) //
				.next(new TestCase("Same discharge WAIT") //
						.output(STATE_MACHINE, State.MEASUREMENT_CYCLE_DISCHARGING_WAIT) //
						.output("ess0", SET_ACTIVE_POWER_EQUALS, 0) //
						.onAfterControllersCallbacks(() -> assertEquals(12_000L, ctrl.getMeasurementStartEnergyWh()))) //
				.next(new TestCase("Complete rest") //
						.timeleap(clock, 30, ChronoUnit.MINUTES)) //
				.next(new TestCase("Same downstream evaluation and unchanged baseline") //
						.output(STATE_MACHINE, State.EVALUATE_RESULT) //
						.output(MEASURED_CAPACITY, 5_000L) //
						.output(SOH_PERCENT, 50) //
						.output(IS_MEASURED, true) //
						.onAfterControllersCallbacks(() -> assertEquals(12_000L, ctrl.getMeasurementStartEnergyWh()))) //
				.next(new TestCase("Successful completion") //
						.output(STATE_MACHINE, State.DONE) //
						.output(MEASURED_CAPACITY, 5_000L)) //
				.deactivate();
	}

	private static ControllerTest createTest(TimeLeapClock clock, State initialState) throws Exception {
		final var ctrl = ControllerEssSohCycleImpl.startIn(initialState);
		return createTest(ctrl, clock);
	}

	private static ControllerTest createTest(ControllerEssSohCycleImpl ctrl, TimeLeapClock clock) throws Exception {
		final var ess = new DummyManagedSymmetricEss("ess0") //
				.withCapacity(10_000) //
				.withMaxApparentPower(10_000);
		new DummyPower(10_000) //
				.addEss(ess);
		return new ControllerTest(ctrl) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("ess", ess) //
				.addReference("sum", new DummySum()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setRunning(true) //
						.build());
	}
}
