package io.openems.edge.evcs.keba.udp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.edge.evcs.api.Status;
import io.openems.edge.evse.chargepoint.keba.common.enums.ChargingState;

class ReadHandlerTest {

	@Test
	void testGetStatus() {
		assertEquals(Status.READY_FOR_CHARGING, //
				ReadHandler.getStatus(ChargingState.READY_FOR_CHARGING, 0, 0));
	}
}
