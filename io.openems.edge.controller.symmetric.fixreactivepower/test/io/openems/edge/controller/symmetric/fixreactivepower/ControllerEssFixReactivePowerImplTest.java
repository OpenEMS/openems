package io.openems.edge.controller.symmetric.fixreactivepower;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.test.ControllerTest;

class ControllerEssFixReactivePowerImplTest {

	@Test
	void test() throws Exception {
		new ControllerTest(new ControllerEssFixReactivePowerImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEssId("ess0") //
						.setMode(Mode.MANUAL_ON) //
						.setPower(1000) //
						.build()) //
				.deactivate();
	}

}
