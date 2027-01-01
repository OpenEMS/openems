package io.openems.edge.tesla.powerwall2.core;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;

class TeslaPowerwall2CoreImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new TeslaPowerwall2CoreImpl()) //
				.activate(MyConfig.create() //
						.setId("core0") //
						.setIpAddress("127.0.0.1") //
						.setPort(443) //
						.build()) //
				.next(new TestCase()) //
				.deactivate();
	}
}
