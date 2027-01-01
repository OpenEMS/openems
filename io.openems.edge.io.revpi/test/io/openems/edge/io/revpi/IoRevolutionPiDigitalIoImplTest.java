package io.openems.edge.io.revpi;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;

class IoRevolutionPiDigitalIoImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new IoRevolutionPiDigitalIoImpl()) //
		// .activate(MyConfig.create() //
		// .setId(COMPONENT_ID) //
		// .setInitOutputFromHardware(false) //
		// .build()) //
		;
	}

}
