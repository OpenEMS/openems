package io.openems.common.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WsDataTest {

	@Test
	void test() {
		var sut = new WsData(null);
		assertEquals("", sut.toLogString());

		sut.dispose();
	}

}
