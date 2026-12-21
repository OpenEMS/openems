package io.openems.edge.goodwe.genset;

import static io.openems.edge.goodwe.genset.GoodWeStsBoxGensetMeterImpl.calculatePower;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.sum.DummySum;

class GoodWeStsBoxGensetMeterImplTest {

	@Test
	void testCalculatePower() {
		assertEquals(0, calculatePower(//
				new DummySum(), //
				null));

		assertEquals(100, calculatePower(//
				new DummySum(), //
				100L));

		assertEquals(300, calculatePower(//
				new DummySum() //
						.withEssDischargePower(-200) //
						.withProductionAcActivePower(400), //
				100L));
	}

}
