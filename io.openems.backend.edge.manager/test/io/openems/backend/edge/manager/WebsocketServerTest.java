package io.openems.backend.edge.manager;

import static io.openems.backend.common.authentication.SecretTokenGenerator.generateAuthToken;
import static io.openems.common.test.TestUtils.findRandomOpenPortOnAllLocalInterfaces;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Stream;

import org.java_websocket.WebSocket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.google.common.collect.ImmutableList;

import io.openems.backend.common.authentication.SecretTokenVerifier;
import io.openems.backend.common.jsonrpc.syncable.SyncableRepository;
import io.openems.backend.common.test.DummyMetadata;
import io.openems.backend.edge.manager.requesthandler.OnRequestHandler;
import io.openems.common.jsonrpc.base.JsonrpcNotification;

class WebsocketServerTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef";
	private static final String OTHER_SECRET = "fedcba9876543210fedcba9876543210";
	private static final int NUMBER_OF_MESSAGES = 100;

	@Test
	void testMessagesSentTogetherWithValidHandshakeAreHandled() throws Exception {
		final var handled = new LinkedBlockingQueue<Handled>();
		final var server = createServer(handled);
		try (var socket = connect(server)) {
			sendHandshakeAndMessages(socket, "Bearer " + generateAuthToken("edges0", SECRET));

			for (var i = 0; i < NUMBER_OF_MESSAGES; i++) {
				assertEquals(new Handled("edges0", "connectedEdges"), handled.poll(5, SECONDS));
			}
		} finally {
			server.stop();
		}
	}

	private static Stream<String> invalidAuthorizations() {
		return Stream.of(//
				null, //
				"Bearer ", //
				"Bearer invalid", //
				"Basic " + generateAuthToken("edges0", SECRET), //
				"Bearer " + generateAuthToken("edges0", OTHER_SECRET), //
				"Bearer " + JWT.create() //
						.withSubject("edges0") //
						.withExpiresAt(Instant.now().minus(Duration.ofHours(1))) //
						.sign(Algorithm.HMAC256(SECRET)), //
				"Bearer " + JWT.create() // no subject
						.sign(Algorithm.HMAC256(SECRET)));
	}

	@ParameterizedTest
	@MethodSource("invalidAuthorizations")
	void testMessagesSentTogetherWithInvalidHandshakeAreNotHandled(String authorization) throws Exception {
		final var handled = new LinkedBlockingQueue<Handled>();
		final var server = createServer(handled);
		try (var socket = connect(server)) {
			sendHandshakeAndMessages(socket, authorization);

			assertNull(handled.poll(500, MILLISECONDS), "Handled a message of a refused client");
			final String statusLine;
			try (var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), UTF_8))) {
				statusLine = reader.readLine();
			}
			assertEquals("HTTP/1.1 404 WebSocket Upgrade Failure", statusLine);
		} finally {
			server.stop();
		}
	}

	private record Handled(String clientId, String method) {
	}

	private static WebsocketServer createServer(BlockingQueue<Handled> handled) {
		try {
			final var syncableRepository = mock(SyncableRepository.class);
			doReturn(ImmutableList.of()).when(syncableRepository).getAllStaticEntries();

			final var parent = new EdgeManagerImpl();
			parent.metadata = new DummyMetadata();
			parent.subscriptionManager = mock();
			parent.syncableRepository = syncableRepository;
			parent.onRequestHandler = new OnRequestHandler();
			parent.tokenVerifier = new SecretTokenVerifier(SECRET);

			// Record handled Notifications, as Prometheus metrics are not available in unit
			// tests
			final var onNotification = new OnNotification("test", () -> null, () -> null, () -> null, mock(), _ -> null,
					null, null) {
				@Override
				public void accept(WebSocket ws, JsonrpcNotification notification) {
					final WsData wsData = ws.getAttachment();
					handled.add(new Handled(wsData.getId(), notification.getMethod()));
				}
			};
			final var server = new WebsocketServer(parent, "test", findRandomOpenPortOnAllLocalInterfaces(), 10) {
				@Override
				public OnNotification getOnNotification() {
					return onNotification;
				}
			};
			server.start();
			return server;
		} catch (IOException e) {
			throw new IllegalStateException("Unable to create WebsocketServer", e);
		}
	}

	private static Socket connect(WebsocketServer server) throws Exception {
		for (var i = 0;; i++) {
			try {
				final var socket = new Socket(InetAddress.getLoopbackAddress(), server.getPort());
				socket.setSoTimeout(5_000);
				return socket;
			} catch (IOException e) {
				// Server is started asynchronously
				if (i == 50) {
					throw e;
				}
				Thread.sleep(100);
			}
		}
	}

	/**
	 * Sends the handshake and {@link #NUMBER_OF_MESSAGES} Notifications at once,
	 * i.e. without waiting for the reply to the handshake.
	 *
	 * @param socket        the {@link Socket}
	 * @param authorization the value of the "Authorization" header, or null
	 * @throws IOException on error
	 */
	private static void sendHandshakeAndMessages(Socket socket, String authorization) throws IOException {
		final var out = new ByteArrayOutputStream();
		out.write(("""
				GET / HTTP/1.1\r
				Host: localhost\r
				Upgrade: websocket\r
				Connection: Upgrade\r
				Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r
				Sec-WebSocket-Version: 13\r
				""" //
				+ (authorization == null ? "" : "Authorization: " + authorization + "\r\n") //
				+ "\r\n").getBytes(UTF_8));

		final var message = """
				{"jsonrpc":"2.0","method":"connectedEdges","params":{"edgeIds":["edge0"],"metrics":{}}}"""
				.getBytes(UTF_8);
		for (var i = 0; i < NUMBER_OF_MESSAGES; i++) {
			out.write(0x81); // final text frame
			out.write(0x80 | message.length); // masked
			out.write(new byte[4]); // masking key: all zero, i.e. payload stays as it is
			out.write(message);
		}
		socket.getOutputStream().write(out.toByteArray());
		socket.getOutputStream().flush();
	}
}
