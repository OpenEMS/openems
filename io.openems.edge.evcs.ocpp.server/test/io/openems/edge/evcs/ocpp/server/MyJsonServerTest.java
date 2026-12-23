package io.openems.edge.evcs.ocpp.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.java_websocket.protocols.Protocol;
import org.junit.jupiter.api.Test;

import io.openems.common.test.TestUtils;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;

public class MyJsonServerTest {

	private static class ChargePoint extends WebSocketClient {

		public ChargePoint(String url) {
			super(URI.create(url), new Draft_6455(List.of(), List.of(new Protocol("ocpp1.6"))));
		}

		@Override
		public void onOpen(ServerHandshake handshake) {
		}

		@Override
		public void onMessage(String message) {
		}

		@Override
		public void onClose(int code, String reason, boolean remote) {
		}

		@Override
		public void onError(Exception ex) {
		}
	}

	private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
		for (var i = 0; i < 100 && !condition.getAsBoolean(); i++) {
			Thread.sleep(100);
		}
		assertTrue(condition.getAsBoolean());
	}

	private static ChargePoint connect(String url) throws InterruptedException {
		// The server opens its port asynchronously
		for (var i = 0; i < 50; i++) {
			var chargePoint = new ChargePoint(url);
			if (chargePoint.connectBlocking(2, TimeUnit.SECONDS)) {
				return chargePoint;
			}
			chargePoint.close();
			Thread.sleep(100);
		}
		throw new AssertionError("Unable to connect to " + url);
	}

	@Test
	public void testReconnectBeforeOldConnectionIsClosed() throws Exception {
		final var port = TestUtils.findRandomOpenPortOnAllLocalInterfaces();
		final var sut = new EvcsOcppServer();
		final var test = new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("ocppServer0") //
						.setIp("127.0.0.1") //
						.setPort(port) //
						.build());
		final var evcs = new DummyOcppEvcs("cp0", Set.of());
		sut.addEvcs(evcs);
		final var url = "ws://127.0.0.1:" + port + "/cp0";

		ChargePoint oldConnection = null;
		ChargePoint newConnection = null;
		try {
			oldConnection = connect(url);
			waitUntil(() -> evcs.getSessionId() != null);
			final var oldSession = evcs.getSessionId();

			// e.g. after a WiFi dropout the charge point connects again before the old
			// connection times out
			newConnection = connect(url);
			waitUntil(() -> !oldSession.equals(evcs.getSessionId()));
			final var newSession = evcs.getSessionId();

			oldConnection.closeBlocking();
			waitUntil(() -> !sut.activeEvcsSessions.containsKey(oldSession));

			assertEquals(newSession, evcs.getSessionId());
			assertEquals(newSession, sut.ocppSessions.get("cp0"));
			assertEquals(List.of(evcs), sut.activeEvcsSessions.get(newSession));

			newConnection.closeBlocking();
			waitUntil(() -> !sut.activeEvcsSessions.containsKey(newSession));

			assertNull(evcs.getSessionId());
			assertNull(sut.ocppSessions.get("cp0"));
		} finally {
			if (oldConnection != null) {
				oldConnection.close();
			}
			if (newConnection != null) {
				newConnection.close();
			}
			test.deactivate();
		}
	}

}
