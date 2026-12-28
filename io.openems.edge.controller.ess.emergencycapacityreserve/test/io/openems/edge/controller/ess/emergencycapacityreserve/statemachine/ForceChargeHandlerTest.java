package io.openems.edge.controller.ess.emergencycapacityreserve.statemachine;

import static io.openems.edge.controller.ess.emergencycapacityreserve.statemachine.ForceChargePvHandler.getAcPvProduction;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.sum.DummySum;

class ForceChargeHandlerTest {

	@Test
	void testGetAcPvProduction() {
		var sum = new DummySum();

		// Fallback to 'zero' for null
		assertEquals(0, getAcPvProduction(sum));

		// Guarantee positive values
		assertEquals(0, getAcPvProduction(sum.withProductionAcActivePower(-100)));

		// Get positive values
		assertEquals(1234, getAcPvProduction(sum.withProductionAcActivePower(1234)));
	}

}
