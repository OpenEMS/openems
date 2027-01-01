package io.openems.edge.meter.pqplus.umd97;

import static io.openems.common.types.MeterType.GRID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.meter.test.InvertTest;

class MeterPqplusUmd97ImplTest {

	private ComponentTest test;

	@BeforeEach
	void setup() throws Exception {
		this.test = new ComponentTest(new MeterPqplusUmd97Impl()) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("componentManager", new DummyComponentManager())
				.addReference("setModbus", new DummyModbusBridge("modbus0")//
						.withRegisters(19000,
								// VOLTAGE_L1
								0x3F80, 0x0000,
								// VOLTAGE_L2
								0x3F80, 0x0000,
								// VOLTAGE_L3
								0x3F80, 0x0000,

								// Dummy Registers (19006 - 19011)
								0x0000, 0x0000, 0x0000, 0x0000, 0x0000, 0x0000,

								// CURRENT_L1
								0x3F80, 0x0000,
								// CURRENT_L2
								0x3F80, 0x0000,
								// CURRENT_L3
								0x3F80, 0x0000,
								// CURRENT
								0x4040, 0x0001,

								// ACTIVE_POWER_L1
								0x461C, 0x4000,
								// ACTIVE_POWER_L2
								0x461C, 0x4000,
								// ACTIVE_POWER_L3
								0x461C, 0x4000,
								// ACTIVE_POWER
								0x464B, 0x2000,

								// Dummy Registers (19028 - 19035)
								0x0000, 0x0000, 0x0000, 0x0000, 0x0000, 0x0000, 0x0000, 0x0000,

								// REACTIVE_POWER_L1
								0x45DA, 0xC000,
								// REACTIVE_POWER_L2
								0x45DA, 0xC000,
								// REACTIVE_POWER_L3
								0x45DA, 0xC000,
								// REACTIVE_POWER
								0x45DA, 0xC000,

								// Dummy Registers (19044 - 19049)
								0x0000, 0x0000, 0x0000, 0x0000, 0x0000, 0x0000,

								// FREQUENCY
								0x40A0, 0x0000));
	}

	@Test
	void testInvert() throws Exception {
		this.test.activate(//
				MyConfig.create() //
						.setId("meter0") //
						.setModbusId("modbus0") //
						.setType(GRID) //
						.build()) //
				.next(InvertTest.testInvert(false));//
	}

	@Test
	void testNonInvert() throws Exception {
		this.test.activate(//
				MyConfig.create() //
						.setId("meter0") //
						.setModbusId("modbus0") //
						.setType(GRID) //
						.setInvert(true)//
						.build()) //
				.next(InvertTest.testInvert(true));//
	}

}
