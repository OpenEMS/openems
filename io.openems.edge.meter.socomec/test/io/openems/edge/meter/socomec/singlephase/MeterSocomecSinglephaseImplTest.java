package io.openems.edge.meter.socomec.singlephase;

import static io.openems.common.types.MeterType.GRID;
import static io.openems.edge.common.type.Phase.SinglePhase.L1;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.ComponentTest;

class MeterSocomecSinglephaseImplTest {

	private static MeterSocomecSinglephaseImpl meter;

	@BeforeEach
	void setup() throws Exception {
		meter = new MeterSocomecSinglephaseImpl();
		new ComponentTest(meter) //
				.addReference("setModbus", new DummyModbusBridge("modbus0")) //
				.activate(MyConfig.create() //
						.setId("meter0") //
						.setModbusId("modbus0") //
						.setType(GRID) //
						.setInvert(false) //
						.setPhase(L1) //
						.build()); //
	}

	@Test
	void testCountisE14() throws Exception {
		meter.identifiedCountisE14();
	}

	@Test
	void testCountisE23_E24_E27_E28() throws Exception {
		meter.identifiedCountisE23_E24_E27_E28();
	}

	@Test
	void testCountisE34_E44() throws Exception {
		meter.identifiedCountisE34_E44();
	}

	@Test
	void testDirisA10() throws Exception {
		meter.identifiedDirisA10();
	}

	@Test
	void testDirisA14() throws Exception {
		meter.identifiedDirisA14();
	}

	@Test
	void testDirisB30() throws Exception {
		meter.identifiedDirisB30();
	}

}
