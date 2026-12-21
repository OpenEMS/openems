package io.openems.edge.evcs.webasto.unite;

import org.junit.jupiter.api.Test;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.ComponentTest;

class EvcsWebastoUniteImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new EvcsWebastoUniteImpl()) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("setModbus", new DummyModbusBridge("modbus0")) //
				.activate(MyConfig.create() //
						.setModbusId("modbus0") //
						.setId("evcs0") //
						.setModbusUnitId(255) //
						.setMaxHwCurrent(32_000) //
						.setMinHwCurrent(6_000) //
						.build()) //
		;
	}
}
