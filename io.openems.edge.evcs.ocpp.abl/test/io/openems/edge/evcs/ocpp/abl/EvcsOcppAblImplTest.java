package io.openems.edge.evcs.ocpp.abl;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.evcs.test.DummyEvcsPower;

class EvcsOcppAblImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new EvcsOcppAblImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("evcsPower", new DummyEvcsPower()) //
				.activate(MyConfig.create() //
						.setId("evcs0") //
						.setConnectorId(0) //
						.setOcppId("") //
						.setLogicalId("") //
						.setLimitId("") //
						.setMaxHwCurrent(32000) //
						.setMinHwCurrent(6000) //
						.build()) //
		;
	}

}
