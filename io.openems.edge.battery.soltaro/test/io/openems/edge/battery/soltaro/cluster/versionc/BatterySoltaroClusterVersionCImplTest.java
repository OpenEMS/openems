package io.openems.edge.battery.soltaro.cluster.versionc;

import org.junit.jupiter.api.Test;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.startstop.StartStopConfig;
import io.openems.edge.common.test.ComponentTest;

class BatterySoltaroClusterVersionCImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new BatterySoltaroClusterVersionCImpl()) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("setModbus", new DummyModbusBridge("modbus0")) //
				.activate(MyConfig.create() //
						.setId("battery0") //
						.setModbusId("modbus0") //
						.setStartStop(StartStopConfig.AUTO) //
						.build()) //
		;
	}
}
