package io.openems.edge.controller.debug.detailedlog;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.controller.test.ControllerTest;

class ControllerDebugDetailedLogImplTest {

	@Test
	void test() throws Exception {
		new ControllerTest(new ControllerDebugDetailedLogImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setComponentIds() //
						.build()) //
				.deactivate();
	}

}
