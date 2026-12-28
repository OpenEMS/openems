package io.openems.edge.bridge.mbus;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;

class BridgeMbusImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new BridgeMbusImpl()) //
				.activate(MyConfig.create() //
						.setId("mbus0") //
						.setPortName("/dev/ttyUSB0") //
						.setBaudrate(2400) //
						.build()); //
	}

}
