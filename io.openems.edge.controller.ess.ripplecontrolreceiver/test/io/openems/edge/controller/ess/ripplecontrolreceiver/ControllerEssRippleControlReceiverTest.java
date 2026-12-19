package io.openems.edge.controller.ess.ripplecontrolreceiver;

import static io.openems.edge.common.sum.Sum.ChannelId.GRID_MODE;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.ESS_ACTIVE_POWER_LIMIT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.GRID_FEED_IN_LIMIT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.RESTRICTION_MODE;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.NO_RESTRICTION;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.SIXTY_PERCENT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.THIRTY_PERCENT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.ZERO_PERCENT;
import static io.openems.edge.ess.api.ManagedSymmetricEss.ChannelId.SET_ACTIVE_POWER_LESS_OR_EQUALS;
import static io.openems.edge.io.test.DummyInputOutput.ChannelId.INPUT_OUTPUT0;
import static io.openems.edge.io.test.DummyInputOutput.ChannelId.INPUT_OUTPUT1;
import static io.openems.edge.io.test.DummyInputOutput.ChannelId.INPUT_OUTPUT2;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.sum.GridMode;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.ess.api.SymmetricEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.io.test.DummyInputOutput;
import io.openems.edge.meter.api.ElectricityMeter;
import io.openems.edge.meter.test.DummyElectricityMeter;

class ControllerEssRippleControlReceiverTest {

	@Test
	void testController() throws Exception {
		var sut = new ControllerEssRippleControlReceiverImpl();
		new ControllerTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta()) //
				.addComponent(new DummyInputOutput("io0")) //
				.activate(MyConfig.create() //
						.setId("ctrlEssRippleControlReceiver0") //
						.setInputChannelAddress1("io0/InputOutput0")//
						.setInputChannelAddress2("io0/InputOutput1")//
						.setInputChannelAddress3("io0/InputOutput2")//
						.build())
				.next(new TestCase() //
						.input(GRID_MODE, GridMode.ON_GRID) //
						.input("io0", INPUT_OUTPUT0, true) //
						.input("io0", INPUT_OUTPUT1, true) //
						.input("io0", INPUT_OUTPUT2, true) //
						.output(RESTRICTION_MODE, NO_RESTRICTION)) //
				.next(new TestCase() //
						.input("io0", INPUT_OUTPUT0, false) //
						.input("io0", INPUT_OUTPUT1, true) //
						.input("io0", INPUT_OUTPUT2, true) //
						.output(RESTRICTION_MODE, ZERO_PERCENT)) //
				.next(new TestCase() //
						.input("io0", INPUT_OUTPUT0, true) //
						.input("io0", INPUT_OUTPUT1, false) //
						.input("io0", INPUT_OUTPUT2, true) //
						.output(RESTRICTION_MODE, THIRTY_PERCENT)) //
				.next(new TestCase() //
						.input("io0", INPUT_OUTPUT0, true) //
						.input("io0", INPUT_OUTPUT1, true) //
						.input("io0", INPUT_OUTPUT2, false) //
						.output(RESTRICTION_MODE, SIXTY_PERCENT)) //
				.next(new TestCase() //
						// "strongest" restriction should be applied
						.input("io0", INPUT_OUTPUT0, false) //
						.input("io0", INPUT_OUTPUT1, false) //
						.input("io0", INPUT_OUTPUT2, false) //
						.output(RESTRICTION_MODE, ZERO_PERCENT)) //
				.next(new TestCase() //
						// undefined grid mode keeps the restriction
						.input(GRID_MODE, GridMode.UNDEFINED) //
						.output(RESTRICTION_MODE, ZERO_PERCENT)) //
				.next(new TestCase() //
						// off-grid lifts the restriction
						.input(GRID_MODE, GridMode.OFF_GRID) //
						.output(RESTRICTION_MODE, NO_RESTRICTION)) //
				.deactivate();
	}

	@Test
	void testGridFeedInLimitFromMeta() throws Exception {
		new ControllerTest(new ControllerEssRippleControlReceiverImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta() //
						.withInstalledPvPeakPower(120_000)) //
				.addComponent(new DummyInputOutput("io0")) //
				.activate(MyConfig.create() //
						.setId("ctrlEssRippleControlReceiver0") //
						.setInputChannelAddress1("io0/InputOutput0") //
						.setInputChannelAddress2("io0/InputOutput1") //
						.setInputChannelAddress3("io0/InputOutput2") //
						.build()) //
				.next(new TestCase() //
						.input(GRID_MODE, GridMode.ON_GRID) //
						.input("io0", INPUT_OUTPUT0, true) //
						.input("io0", INPUT_OUTPUT1, true) //
						.input("io0", INPUT_OUTPUT2, false) //
						.output(RESTRICTION_MODE, SIXTY_PERCENT) //
						// No Ess configured: only provides the limit
						.output(GRID_FEED_IN_LIMIT, 72_000) //
						.output(ESS_ACTIVE_POWER_LIMIT, null)) //
				.next(new TestCase() //
						.input("io0", INPUT_OUTPUT2, true) //
						.output(RESTRICTION_MODE, NO_RESTRICTION) //
						.output(GRID_FEED_IN_LIMIT, null)) //
				.deactivate();
	}

	@Test
	void testEssLimitAtGridConnectionPoint() throws Exception {
		new ControllerTest(new ControllerEssRippleControlReceiverImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("sum", new DummySum()) //
				.addReference("meta", new DummyMeta() //
						.withInstalledPvPeakPower(120_000)) //
				.addComponent(new DummyInputOutput("io0")) //
				.addReference("ess", new DummyManagedSymmetricEss("ess0") //
						.withMaxApparentPower(100_000)) //
				.addReference("meter", new DummyElectricityMeter("meter0")) //
				.activate(MyConfig.create() //
						.setId("ctrlEssRippleControlReceiver0") //
						.setInputChannelAddress1("io0/InputOutput0") //
						.setInputChannelAddress2("io0/InputOutput1") //
						.setInputChannelAddress3("io0/InputOutput2") //
						.setEssId("ess0") //
						.setMeterId("meter0") //
						.build()) //
				.next(new TestCase() //
						.input(GRID_MODE, GridMode.ON_GRID) //
						.input("io0", INPUT_OUTPUT0, true) //
						.input("io0", INPUT_OUTPUT1, true) //
						.input("io0", INPUT_OUTPUT2, true) //
						.input("ess0", SymmetricEss.ChannelId.ACTIVE_POWER, 50_000) //
						.input("meter0", ElectricityMeter.ChannelId.ACTIVE_POWER, -20_000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output(ESS_ACTIVE_POWER_LIMIT, null)) //
				.next(new TestCase() //
						// 30 % of 120 kWp may be fed in: consumption 30 kW + 36 kW
						.input("io0", INPUT_OUTPUT1, false) //
						.output(GRID_FEED_IN_LIMIT, 36_000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 66_000) //
						.output(ESS_ACTIVE_POWER_LIMIT, 66_000)) //
				.next(new TestCase() //
						.input("ess0", SymmetricEss.ChannelId.ACTIVE_POWER, 66_000) //
						.input("meter0", ElectricityMeter.ChannelId.ACTIVE_POWER, -46_000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 56_000)) //
				.next(new TestCase() //
						// Weaker limit (96 kW) is only relaxed by 2 % of MaxApparentPower per Cycle
						.input("ess0", SymmetricEss.ChannelId.ACTIVE_POWER, 50_000) //
						.input("meter0", ElectricityMeter.ChannelId.ACTIVE_POWER, 10_000) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, 58_000)) //
				.next(new TestCase() //
						.input("io0", INPUT_OUTPUT1, true) //
						.output("ess0", SET_ACTIVE_POWER_LESS_OR_EQUALS, null) //
						.output(ESS_ACTIVE_POWER_LIMIT, null)) //
				.deactivate();
	}
}
