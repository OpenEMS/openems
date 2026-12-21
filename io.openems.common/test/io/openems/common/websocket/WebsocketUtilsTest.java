package io.openems.common.websocket;

import static io.openems.common.websocket.WebsocketUtils.generateWsDataString;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WebsocketUtilsTest {

	@Test
	void test() {
		assertEquals("", generateWsDataString(null));
	}

}
