package io.openems.edge.kaco.blueplanet.hybrid10.pvinverter;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;

class KacoBlueplanetHybrid10PvInverterImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new KacoBlueplanetHybrid10PvInverterImpl()) //
				.activate(MyConfig.create() //
						.setId("pvInverter0") //
						.setCoreId("kacoCore0") //
						.build()) //
		;
	}
}
