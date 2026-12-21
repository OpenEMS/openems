package io.openems.edge.evse.chargepoint.keba.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import io.openems.edge.evse.chargepoint.keba.common.enums.CableState;

class AbstractUdpReadHandlerTest {

	@Test
	void testEnergySessionHandler() {
		var sut = new AbstractUdpReadHandler.EnergySessionHandler();
		sut.updateCableState(CableState.UNDEFINED);
		assertNull(sut.updateFromReport3(null));

		assertEquals(990, sut.updateFromReport3(990).intValue());

		sut.updateCableState(CableState.PLUGGED_EV_NOT_LOCKED);
		assertEquals(1000, sut.updateFromReport3(1000).intValue());

		sut.updateCableState(CableState.UNPLUGGED);
		assertNull(sut.updateFromReport3(1010));

		sut.updateCableState(CableState.PLUGGED_EV_NOT_LOCKED);
		assertNull(sut.updateFromReport3(1020));

		sut.updateCableState(CableState.PLUGGED_AND_LOCKED);
		assertEquals(500, sut.updateFromReport3(500).intValue());

		sut.updateCableState(CableState.UNPLUGGED);
		assertNull(sut.updateFromReport3(510));

		sut.updateCableState(CableState.PLUGGED_AND_LOCKED);
		assertNull(sut.updateFromReport3(510));

		sut.updateCableState(CableState.PLUGGED_AND_LOCKED);
		assertEquals(20, sut.updateFromReport3(20).intValue());
	}

}
