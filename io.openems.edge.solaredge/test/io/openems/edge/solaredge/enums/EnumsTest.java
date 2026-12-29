package io.openems.edge.solaredge.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EnumsTest {

	@Test
	void test() {
		assertEquals("Undefined", AcChargePolicy.UNDEFINED.getName());
		assertEquals("Undefined", BatteryStatus.UNDEFINED.getName());
		assertEquals("Undefined", CommandMode.UNDEFINED.getName());
		assertEquals("Undefined", MeterCommunicateStatus.UNDEFINED.getName());
		assertEquals("Undefined", SeControlMode.UNDEFINED.getName());
	}
}
