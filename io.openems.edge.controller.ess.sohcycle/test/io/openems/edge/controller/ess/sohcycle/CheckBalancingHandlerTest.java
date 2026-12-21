package io.openems.edge.controller.ess.sohcycle;

import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.BALANCING_DELTA_MV_DEBUG;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.BALANCING_ERROR_DEBUG;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.IS_BATTERY_BALANCED;
import static io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle.ChannelId.STATE_MACHINE;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MAX_CELL_VOLTAGE;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MIN_CELL_VOLTAGE;

import org.junit.jupiter.api.Test;

import io.openems.common.test.TestUtils;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.ess.sohcycle.statemachine.StateMachine;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.ess.test.DummyPower;

class CheckBalancingHandlerTest {

	@Test
	void testBalancingSuccessWhenVoltageDeltaBelowThreshold() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.CHECK_BALANCING))//
				.next(new TestCase("Battery balanced: delta 30mV < threshold 50mV")
						.input("ess0", MIN_CELL_VOLTAGE, 3200) // 3200
																// mV
						.input("ess0", MAX_CELL_VOLTAGE, 3230)) // 3230 mV -> delta = 30 mV
				.next(new TestCase().output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)
						.output(IS_BATTERY_BALANCED, BatteryBalanceStatus.BALANCED)
						.output(BALANCING_DELTA_MV_DEBUG, 30L).output(BALANCING_ERROR_DEBUG, BatteryBalanceError.NONE))
				.deactivate();
	}

	@Test
	void testBalancingWithExactThresholdValue() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.CHECK_BALANCING))//
				.next(new TestCase("Voltage delta exactly at threshold (50mV = 50mV)")
						.input("ess0", MIN_CELL_VOLTAGE, 3200) //
						.input("ess0", MAX_CELL_VOLTAGE, 3250)) // delta = 50 mV
				.next(new TestCase().output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)
						.output(IS_BATTERY_BALANCED, BatteryBalanceStatus.BALANCED)
						.output(BALANCING_DELTA_MV_DEBUG, 50L) //
						.output(BALANCING_ERROR_DEBUG, BatteryBalanceError.NONE))
				.deactivate();
	}

	@Test
	void testBalancingMissingDataDefaultsToNotMeasured() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.CHECK_BALANCING)) //
				.next(new TestCase("Missing cell voltage data yields NOT_MEASURED with MAX_VOLTAGE_UNDEFINED reason"))
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)
						.output(IS_BATTERY_BALANCED, BatteryBalanceStatus.NOT_MEASURED)
						.output(BALANCING_DELTA_MV_DEBUG, null)
						.output(BALANCING_ERROR_DEBUG, BatteryBalanceError.MAX_VOLTAGE_UNDEFINED))
				.deactivate();
	}

	@Test
	void testBalancingMissingBaselineMinVoltage() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.CHECK_BALANCING)) //
				.next(new TestCase(
						"Max voltage available but baseline min voltage not captured -> NOT_MEASURED with BASELINE_MIN_MISSING reason")
						.input("ess0", MAX_CELL_VOLTAGE, 3250)) // Max available
				// MIN_CELL_VOLTAGE not provided, so baseline not captured
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)
						.output(IS_BATTERY_BALANCED, BatteryBalanceStatus.NOT_MEASURED)
						.output(BALANCING_DELTA_MV_DEBUG, null)
						.output(BALANCING_ERROR_DEBUG, BatteryBalanceError.BASELINE_MIN_MISSING))
				.deactivate();
	}

	@Test
	void testBalancingNotBalancedAboveThreshold() throws Exception {
		createControllerTest(ControllerEssSohCycleImpl.startIn(StateMachine.State.CHECK_BALANCING))
				.next(new TestCase("Voltage delta exceeds threshold -> NOT_BALANCED with DELTA_ABOVE_THRESHOLD reason")
						// delta = 110 mV > threshold 100 mV
						.input("ess0", MIN_CELL_VOLTAGE, 3200) //
						.input("ess0", MAX_CELL_VOLTAGE, 3310)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, StateMachine.State.MEASUREMENT_CYCLE_DISCHARGING)
						.output(IS_BATTERY_BALANCED, BatteryBalanceStatus.NOT_BALANCED)
						.output(BALANCING_DELTA_MV_DEBUG, 110L)
						.output(BALANCING_ERROR_DEBUG, BatteryBalanceError.DELTA_ABOVE_THRESHOLD))
				.deactivate();
	}

	private static ControllerTest createControllerTest(ControllerEssSohCycleImpl controller) throws Exception {
		final var clock = TestUtils.createDummyClock();
		final var power = new DummyPower(10_000);
		final var ess = new DummyManagedSymmetricEss("ess0") //
				.withMaxApparentPower(10_000) //
				.withCapacity(10_000);
		power.addEss(ess);

		return new ControllerTest(controller) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("ess", ess) //
				.addReference("sum", new DummySum()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setRunning(true) //
						.build());
	}
}
