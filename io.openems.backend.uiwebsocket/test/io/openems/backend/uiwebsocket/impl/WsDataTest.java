package io.openems.backend.uiwebsocket.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.openems.backend.common.test.DummyUser;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;

public class WsDataTest {

	private static final String TOKEN = "token";

	@Test
	public void test() throws OpenemsNamedException {
		var sut = new WsData(null, 10);
		assertEquals(Optional.empty(), sut.getUser(null));
		assertThrows(OpenemsNamedException.class, () -> sut.assertToken());

		sut.setToken(TOKEN);
		sut.setUser(DummyUser.DUMMY_GUEST);

		assertEquals(Optional.of("guest"), sut.getUserId());
		assertEquals(Optional.of(TOKEN), sut.getToken());
		assertEquals(TOKEN, sut.assertToken());

		sut.logout();
	}

}
