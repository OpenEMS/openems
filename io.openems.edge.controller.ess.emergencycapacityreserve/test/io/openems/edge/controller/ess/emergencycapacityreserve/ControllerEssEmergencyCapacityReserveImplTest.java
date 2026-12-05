package io.openems.edge.controller.ess.emergencycapacityreserve;

import static io.openems.edge.common.sum.Sum.ChannelId.PRODUCTION_AC_ACTIVE_POWER;
import static io.openems.edge.common.sum.Sum.ChannelId.PRODUCTION_DC_ACTUAL_POWER;
import static io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_RAMP_POWER;
import static io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS;
import static io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_TARGET_POWER;
import static io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve.ChannelId.RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE;
import static io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve.ChannelId.STATE_MACHINE;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static io.openems.edge.ess.api.ManagedSymmetricEss.ChannelId.SET_ACTIVE_POWER_LESS_OR_EQUALS;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MAX_APPARENT_POWER;
import static io.openems.edge.ess.api.SymmetricEss.ChannelId.SOC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.openems.common.function.ThrowingRunnable;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;
import io.openems.edge.controller.ess.emergencycapacityreserve.statemachine.StateMachine.State;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.energy.api.handler.AbstractEnergyScheduleHandler;
import io.openems.edge.energy.api.test.EnergyScheduleTester;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.test.EssControllerTestContext;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ControllerEssEmergencyCapacityReserveImplTest {

	@Test
	void testReserveSocRange() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE, false)) //
				.deactivate();

		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("sum", new DummySum()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(5) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE, false)) //
				.deactivate();

		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("sum", new DummySum()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(4) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE, true)) //
				.deactivate();

		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(100) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE, false)) //
				.deactivate();

		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(101) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(RANGE_OF_RESERVE_SOC_OUTSIDE_ALLOWED_VALUE, true)) //
				.deactivate();
	}

	@Test
	void testReachTargetPower() throws Exception {
		var controllerTest = new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.NO_LIMIT)); //

		var maxApparentPower = 10000;
		Integer targetPower = maxApparentPower / 2;
		var rampPower = maxApparentPower * 0.01;

		var result = maxApparentPower;
		for (var i = 0; i < 100; i++) {
			if (result > targetPower) {
				result -= rampPower;
			}

			controllerTest.next(new TestCase().input("ess0", SOC, 21) //
					.input(PRODUCTION_DC_ACTUAL_POWER, 0) //
					.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC) //
					.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, result) //
					.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, result) //
					.output(DEBUG_TARGET_POWER, targetPower.floatValue()) //
			);
		}

		controllerTest.deactivate();
	}

	@Test
	void testAllStates() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build())
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.NO_LIMIT)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.output(STATE_MACHINE, State.BELOW_RESERVE_SOC)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.FORCE_CHARGE_PV)) //
				.next(new TestCase() // overcharges by 1%
						.input("ess0", SOC, 22) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.output(STATE_MACHINE, State.NO_LIMIT)) //
				.deactivate();
	}

	@Test
	void testIncreaseRampByNoLimitState() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 80)) //
				.next(new TestCase() //
						.input("ess0", SOC, 80) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f)) //
				.deactivate();
	}

	@Test
	void testDecreaseRampByAboveReserveSocState() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.NO_LIMIT)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //

				// to reach 50% of maxApparentPower
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 0) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)) //

				// to reach is DC-PV
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 6000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600))
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 10000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700))
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 10000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800))
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 6000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700))
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 6000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600)) //
				.deactivate();
	}

	@Test
	void testDecreaseRampByAtReserveSocState() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.output(STATE_MACHINE, State.NO_LIMIT)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.input(PRODUCTION_DC_ACTUAL_POWER, 0) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)) //
				.next(new TestCase() //
						.input("ess0", SOC, 20) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9600)) //
				.deactivate();
	}

	@Test
	void testDecreaseRampByUnderReserveSocState() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.NO_LIMIT)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.BELOW_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.FORCE_CHARGE_PV)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9100)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9100)) //
				.deactivate();
	}

	@Test
	void testDecreaseRampByForceStartChargeState() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.output(STATE_MACHINE, State.NO_LIMIT)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.output(STATE_MACHINE, State.BELOW_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)) //
				.next(new TestCase() //
						.input("ess0", SOC, 16) //
						.input(PRODUCTION_AC_ACTIVE_POWER, 100) //
						.output(STATE_MACHINE, State.FORCE_CHARGE_PV)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9100)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9100)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.FORCE_CHARGE_PV) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9000) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9000)) //
				.next(new TestCase() // has to overcharge by 2%
						.input("ess0", SOC, 22) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 8900) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 8900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 8800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 8800)) //
				.deactivate();
	}

	@Test
	void testUndefinedSoc() throws Exception {
		// Sleep between every TestCase to make sure that the Channel Values are added
		// to the pastValues Map. This is required because the Channel Value timestamp
		// does not consider the mocked Clock.
		final ThrowingRunnable<Exception> sleep = () -> Thread.sleep(10);

		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0") //
						.withMaxApparentPower(10000)) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.onAfterProcessImage(sleep) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.onAfterProcessImage(sleep) //
						.input("ess0", SOC, 16)) //
				.next(new TestCase() //
						.onAfterProcessImage(sleep) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC))//
				.next(new TestCase() //
						.onAfterProcessImage(sleep) //
						.input("ess0", SOC, null)) //
				.next(new TestCase() //
						.onAfterProcessImage(sleep) //
						.output(STATE_MACHINE, State.BELOW_RESERVE_SOC)) //
				.deactivate();
	}

	@Test
	void testIncreaseRampToMaxApparentPower() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0") //
						.withMaxApparentPower(10000)) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 21)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC) //
						.output(DEBUG_TARGET_POWER, 5000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC) //
						.output(DEBUG_TARGET_POWER, 5000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC) //
						.output(DEBUG_TARGET_POWER, 5000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)) //
				.next(new TestCase() //
						.input("ess0", SOC, 22)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9700)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.next(new TestCase() //
						.output(STATE_MACHINE, State.NO_LIMIT) //
						.output(DEBUG_TARGET_POWER, 10000f) //
						.output(DEBUG_RAMP_POWER, 100f) //
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.deactivate();
	}

	@Test
	void testGridChargingOn() throws Exception {
		new ControllerTest(new ControllerEssEmergencyCapacityReserveImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta() //
						.withGridLimit(l -> l //
								.setEssChargeFromGridAllowed(true))) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0") //
						.withMaxApparentPower(10000)) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build()) //
				// From Above
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000) //
						.output(STATE_MACHINE, State.UNDEFINED)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.NO_LIMIT)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, null)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.ABOVE_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9900)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.AT_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9800)) //
				.next(new TestCase() //
						.input("ess0", SOC, 19) //
						.output(STATE_MACHINE, State.BELOW_RESERVE_SOC)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9300)) //
				.next(new TestCase() //
						.input("ess0", SOC, 18).output(STATE_MACHINE, State.FORCE_CHARGE_PV)
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, 9200) //
				)//
				.next(new TestCase()//
						.input("ess0", SOC, 18).output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000) //
				)//
				.next(new TestCase()//
						.input("ess0", SOC, 18)//
						.output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000) //
				)
				// From Below
				.next(new TestCase()//
						.input("ess0", SOC, 15).output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -1100)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -1100) //
				)
				// let ramp run its course
				.next(new TestCase()//
						.input("ess0", SOC, 14), //
						200)
				// active power now 50% of max
				.next(new TestCase()//
						.input("ess0", SOC, 14).output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -5000)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -5000) //
				)//
				.next(new TestCase()//
						.input("ess0", SOC, 17)//
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -4900)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -4900) //
				)
				// let ramp run its course
				.next(new TestCase()//
						.input("ess0", SOC, 17), //
						100)
				// active power now 10% of max
				.next(new TestCase()//
						.input("ess0", SOC, 17).output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000)//
						.output(DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS, -1000) //
				)
				// Still in Force Charge Grid (PV only form above)
				.next(new TestCase()//
						.input("ess0", SOC, 19)//
						.output(STATE_MACHINE, State.FORCE_CHARGE_GRID) //
				);
	}

	@ParameterizedTest
	@EnumSource(Environment.class)
	void shouldScheduleIndependentlyUntilSingleControllerTakesOver(Environment environment) throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta().withEnvironment(environment)) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		final var handler = sut.getEnergyScheduleHandler();
		final var reschedules = new AtomicInteger();
		((AbstractEnergyScheduleHandler<?, ?>) handler).setOnRescheduleCallback((_, mode) -> {
			assertSame(OPTIMIZE_CURRENT_PERIOD, mode);
			reschedules.incrementAndGet();
		});

		assertTrue(sut.isEnergySchedulingEnabled());
		assertEquals(600, EnergyScheduleTester.from(handler).simulatePeriod().ef().commitEss(4000));

		sut.disableRun();
		assertFalse(sut.isEnergySchedulingEnabled());
		assertSame(handler, sut.getEnergyScheduleHandler());
		assertEquals(0, reschedules.get());

		test.modified(MyConfig.create() //
				.setId("ctrl0") //
				.setEssId("ess0") //
				.setReserveSoc(20) //
				.setReserveSocEnabled(true) //
				.build());
		assertEquals(0, reschedules.get());

		sut.enableRun();
		assertTrue(sut.isEnergySchedulingEnabled());
		assertEquals(600, EnergyScheduleTester.from(handler).simulatePeriod().ef().commitEss(4000));
		assertEquals(0, reschedules.get());

		test.modified(MyConfig.create() //
				.setId("ctrl0") //
				.setEssId("ess0") //
				.setReserveSoc(20) //
				.setReserveSocEnabled(false) //
				.build());

		assertSame(handler, sut.getEnergyScheduleHandler());
		assertEquals(4000, EnergyScheduleTester.from(handler).simulatePeriod().ef().commitEss(4000));
		assertEquals(1, reschedules.get());
		test.deactivate();
	}

	@ParameterizedTest
	@CsvSource({ "true, -1600", "false, 0" })
	void shouldUseMetaPermission_whenBuildingReserveScheduleHandlers(boolean chargeFromGridAllowed, int expectedEss)
			throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		final var meta = new DummyMeta().withGridLimit(l -> l.setEssChargeFromGridAllowed(chargeFromGridAllowed));
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", meta) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(30) //
						.setReserveSocEnabled(true) //
						.build());

		final var standalone = EnergyScheduleTester.from(sut.getEnergyScheduleHandler());
		final var context = EssControllerTestContext.builder(0, 0).withEssEnergy(5000, 22000).build();
		final var single = sut
				.buildLimitControllerEnergyScheduleHandler(EssControllerOptimizationContext.from(context.goc()));

		single.simulate(context.period(), context.gsc(), single.createScheduleContext(), context.ef(),
				EssMode.UNDEFINED);

		assertEquals(expectedEss, standalone.simulatePeriod().ef().solve().getEss());
		assertEquals(expectedEss, context.ef().solve().getEss());

		final var reschedules = new AtomicInteger();
		((AbstractEnergyScheduleHandler<?, ?>) sut.getEnergyScheduleHandler())
				.setOnRescheduleCallback((_, _) -> reschedules.incrementAndGet());
		test.addReference("updatedMeta",
				meta.withGridLimit(l -> l.setEssChargeFromGridAllowed(!chargeFromGridAllowed)));
		assertEquals(1, reschedules.get());
		test.deactivate();
	}

	@Test
	public void testGetLimit_shouldReturnNull_whenReserveSocDisabled() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(false) //
						.build()) //
				.next(new TestCase() //
						.input("ess0", SOC, 22) //
						.input("ess0", MAX_APPARENT_POWER, 10000));

		assertNull(sut.getLimit());
	}

	@Test
	public void testGetLimit_shouldDecreaseRampByAboveReserveSocState() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		test.next(new TestCase() //
				.input("ess0", SOC, 22) //
				.input("ess0", MAX_APPARENT_POWER, 10000));
		sut.getLimit(); // UNDEFINED -> initialize ramp

		test.next(new TestCase().input("ess0", SOC, 21));
		assertNull(sut.getLimit()); // NO_LIMIT

		test.next(new TestCase().input("ess0", SOC, 21).input(PRODUCTION_DC_ACTUAL_POWER, 0));
		assertEquals(9900, activePowerValue(sut.getLimit())); // ABOVE_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 21));
		assertEquals(9800, activePowerValue(sut.getLimit()));

		test.next(new TestCase().input("ess0", SOC, 21));
		assertEquals(9700, activePowerValue(sut.getLimit()));
	}

	@Test
	public void testGetLimit_shouldDecreaseRampByAtReserveSocState() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		test.next(new TestCase() //
				.input("ess0", SOC, 22) //
				.input("ess0", MAX_APPARENT_POWER, 10000));
		sut.getLimit(); // UNDEFINED

		test.next(new TestCase().input("ess0", SOC, 20));
		assertNull(sut.getLimit()); // NO_LIMIT

		test.next(new TestCase().input("ess0", SOC, 20));
		assertEquals(9900, activePowerValue(sut.getLimit())); // ABOVE_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 20).input(PRODUCTION_DC_ACTUAL_POWER, 0));
		assertEquals(9800, activePowerValue(sut.getLimit())); // AT_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 20));
		assertEquals(9700, activePowerValue(sut.getLimit()));

		test.next(new TestCase().input("ess0", SOC, 20));
		assertEquals(9600, activePowerValue(sut.getLimit()));
	}

	@Test
	public void testGetLimit_shouldDecreaseRampByUnderReserveSocState() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		test.next(new TestCase() //
				.input("ess0", SOC, 22) //
				.input("ess0", MAX_APPARENT_POWER, 10000));
		sut.getLimit(); // UNDEFINED

		test.next(new TestCase().input("ess0", SOC, 19));
		assertNull(sut.getLimit()); // NO_LIMIT

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9900, activePowerValue(sut.getLimit())); // ABOVE_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9800, activePowerValue(sut.getLimit())); // AT_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9300, activePowerValue(sut.getLimit())); // BELOW_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9200, activePowerValue(sut.getLimit())); // FORCE_CHARGE_PV

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9100, activePowerValue(sut.getLimit()));
	}

	@Test
	public void testGetLimit_shouldReachTargetPower() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0")) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		test.next(new TestCase() //
				.input("ess0", SOC, 22) //
				.input("ess0", MAX_APPARENT_POWER, 10000));
		sut.getLimit(); // UNDEFINED

		test.next(new TestCase().input("ess0", SOC, 21));
		assertNull(sut.getLimit()); // NO_LIMIT

		final var maxApparentPower = 10000;
		final Integer targetPower = maxApparentPower / 2;
		final var rampPower = maxApparentPower * 0.01;

		var result = (double) maxApparentPower;
		for (var i = 0; i < 100; i++) {
			if (result > targetPower) {
				result -= rampPower;
			}

			test.next(new TestCase().input("ess0", SOC, 21).input(PRODUCTION_DC_ACTUAL_POWER, 0));
			assertEquals((int) result, activePowerValue(sut.getLimit()));
		}
	}

	@Test
	public void testGetLimit_shouldGridChargingOn() throws Exception {
		final var sut = new ControllerEssEmergencyCapacityReserveImpl();
		sut.disableRun();
		final var test = new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta() //
						.withGridLimit(l -> l.setEssChargeFromGridAllowed(true))) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0") //
						.withMaxApparentPower(10000)) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setReserveSoc(20) //
						.setReserveSocEnabled(true) //
						.build());

		// From Above
		test.next(new TestCase() //
				.input("ess0", SOC, 22) //
				.input("ess0", MAX_APPARENT_POWER, 10000));
		sut.getLimit(); // UNDEFINED

		test.next(new TestCase().input("ess0", SOC, 19));
		assertNull(sut.getLimit()); // NO_LIMIT

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9900, activePowerValue(sut.getLimit())); // ABOVE_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9800, activePowerValue(sut.getLimit())); // AT_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 19));
		assertEquals(9300, activePowerValue(sut.getLimit())); // BELOW_RESERVE_SOC

		test.next(new TestCase().input("ess0", SOC, 18));
		assertEquals(9200, activePowerValue(sut.getLimit())); // FORCE_CHARGE_PV

		test.next(new TestCase().input("ess0", SOC, 18));
		assertEquals(-1000, activePowerValue(sut.getLimit())); // FORCE_CHARGE_GRID

		test.next(new TestCase().input("ess0", SOC, 18));
		assertEquals(-1000, activePowerValue(sut.getLimit()));

		// From Below
		test.next(new TestCase().input("ess0", SOC, 15));
		assertEquals(-1100, activePowerValue(sut.getLimit()));
	}

	private static int activePowerValue(EssController.Limit limit) {
		return ((EssController.Limit.LessOrEquals) limit).value();
	}
}
