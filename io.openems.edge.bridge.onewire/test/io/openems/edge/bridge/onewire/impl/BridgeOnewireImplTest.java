package io.openems.edge.bridge.onewire.impl;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;

class BridgeOnewireImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new BridgeOnewireImpl()) //
				.activate(MyConfig.create() //
						.setId("onewire0") //
						.setPort("USB1") //
						.build()) //
		;
	}

}
