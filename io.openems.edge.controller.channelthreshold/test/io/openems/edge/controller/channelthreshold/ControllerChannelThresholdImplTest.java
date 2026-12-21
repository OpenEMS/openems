package io.openems.edge.controller.channelthreshold;

import org.junit.jupiter.api.Test;

import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.test.ControllerTest;

class ControllerChannelThresholdImplTest {

	private static final ChannelAddress IO0_INPUT = new ChannelAddress("io0", "Input0");
	private static final ChannelAddress IO0_OUTPUT = new ChannelAddress("io0", "Output0");

	@Test
	void test() throws Exception {
		new ControllerTest(new ControllerChannelThresholdImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setInputChannelAddress(IO0_INPUT) //
						.setOutputChannelAddress(IO0_OUTPUT) //
						.setLowThreshold(40) //
						.setHighThreshold(80) //
						.build()) //
				.deactivate();
	}
}
