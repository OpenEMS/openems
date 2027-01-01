package io.openems.edge.evse.api.chargepoint.dummy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.common.types.MeterType;

class DummyEvseChargePointTest {

	@Test
	void test() {
		var sut = new DummyEvseChargePoint("evseChargePoint0") //
				.withIsReadOnly(true);
		assertEquals(MeterType.CONSUMPTION_METERED, sut.getMeterType());

		sut.withIsReadOnly(false);
		assertEquals(MeterType.MANAGED_CONSUMPTION_METERED, sut.getMeterType());
	}
}
