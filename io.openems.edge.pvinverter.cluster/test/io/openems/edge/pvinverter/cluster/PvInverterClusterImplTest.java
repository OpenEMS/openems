package io.openems.edge.pvinverter.cluster;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;

class PvInverterClusterImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new PvInverterClusterImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("io0") //
						.setPvInverterIds() //
						.build()) //
				.next(new TestCase()) //
		;
	}

}
