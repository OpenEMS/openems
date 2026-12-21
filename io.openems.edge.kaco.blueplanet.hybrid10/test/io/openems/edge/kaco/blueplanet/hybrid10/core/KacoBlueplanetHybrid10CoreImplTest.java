package io.openems.edge.kaco.blueplanet.hybrid10.core;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;

class KacoBlueplanetHybrid10CoreImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new KacoBlueplanetHybrid10CoreImpl()) //
				.activate(MyConfig.create() //
						.setId("kacoCore0") //
						.setIdentkey("") //
						.setIp("192.168.0.1") //
						.setSerialnumber("123456") //
						.setUserkey("user") //
						.build()) //
		;
	}
}
