package io.openems.edge.controller.api.rest;

import static io.openems.common.test.TestUtils.findRandomOpenPortOnAllLocalInterfaces;
import static io.openems.common.utils.JettyUtils.sendOkResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;

import io.openems.common.utils.JsonUtils;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyUser;
import io.openems.edge.common.test.DummyUserService;
import io.openems.edge.common.user.User;
import io.openems.edge.controller.api.rest.api.RestApi;
import io.openems.edge.controller.api.rest.api.RestEndpoint;
import io.openems.edge.controller.api.rest.readonly.ControllerApiRestReadOnlyImpl;
import io.openems.edge.controller.api.rest.readonly.MyConfig;
import io.openems.edge.controller.test.ControllerTest;

public class RestEndpointTest {

	private static final String ADMIN_AUTH = "Basic "
			+ Base64.getEncoder().encodeToString("admin:admin".getBytes(StandardCharsets.UTF_8));

	private ControllerTest test;
	private RestApi restApi;
	private int port;

	@BeforeEach
	void setUp() throws Exception {
		this.port = findRandomOpenPortOnAllLocalInterfaces();
		final var impl = new ControllerApiRestReadOnlyImpl();
		this.restApi = impl;
		this.test = new ControllerTest(impl) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("userService", new DummyUserService(DummyUser.DUMMY_ADMIN)) //
				.addReference("restHandlerFactory", new DummyJsonRpcRestHandlerFactory(JsonRpcRestHandler::new)) //
				.addComponent(new DummySum() //
						.withEssSoc(50)) //
				.activate(MyConfig.create() //
						.setId("ctrlApiRest0") //
						.setEnabled(true) //
						.setConnectionlimit(5) //
						.setDebugMode(false) //
						.setPort(this.port) //
						.build());
	}

	@AfterEach
	void tearDown() throws Exception {
		if (this.test != null) {
			this.test.deactivate();
		}
	}

	@Test
	void testAuthenticatedEndpointRequiresCredentials() throws Exception {
		final var invoked = new AtomicBoolean(false);
		final var endpoint = new RestEndpoint() {

			@Override
			public List<List<String>> endpoints() {
				return List.of(List.of("custom", "ping"));
			}

			@Override
			public boolean handleRest(User user, List<String> targets, Request request, Response response)
					throws IOException {
				invoked.set(true);
				try {
					return sendOkResponse(response,
							new JsonPrimitive("ok:" + user.getName() + ":" + String.join("/", targets)));
				} catch (Exception e) {
					throw new IOException(e);
				}
			}
		};
		this.restApi.addEndpoint(endpoint);

		final var unauth = sendHttpRequest(this.port, "GET", "/rest/custom/ping", null, null);
		assertTrue(unauth.status() >= 400);
		assertFalse(invoked.get());

		final var auth = sendHttpRequest(this.port, "GET", "/rest/custom/ping", ADMIN_AUTH, null);
		assertEquals(200, auth.status());
		assertEquals(new JsonPrimitive("ok:admin:custom/ping"), JsonUtils.parse(auth.body()));
		assertTrue(invoked.get());
	}

	@Test
	void testUnauthenticatedEndpointOptOut() throws Exception {
		final var endpoint = new RestEndpoint() {

			@Override
			public List<List<String>> endpoints() {
				return List.of(List.of("webhook", "ingest"));
			}

			@Override
			public boolean requiresAuthentication() {
				return false;
			}

			@Override
			public boolean handleRest(User user, List<String> targets, Request request, Response response)
					throws IOException {
				final var label = user == null ? "anon:" + String.join("/", targets) : "user:" + user.getName();
				try {
					return sendOkResponse(response, new JsonPrimitive(label));
				} catch (Exception e) {
					throw new IOException(e);
				}
			}
		};
		this.restApi.addEndpoint(endpoint);

		final var anon = sendHttpRequest(this.port, "POST", "/rest/webhook/ingest", null, "payload=1");
		assertEquals(200, anon.status());
		assertEquals(new JsonPrimitive("anon:webhook/ingest"), JsonUtils.parse(anon.body()));

		final var auth = sendHttpRequest(this.port, "POST", "/rest/webhook/ingest", ADMIN_AUTH, "payload=1");
		assertEquals(200, auth.status());
		assertEquals(new JsonPrimitive("user:admin"), JsonUtils.parse(auth.body()));
	}

	@Test
	void testRemoveEndpointStopsRouting() throws Exception {
		final var endpoint = new RestEndpoint() {

			@Override
			public List<List<String>> endpoints() {
				return List.of(List.of("removable", "status"));
			}

			@Override
			public boolean handleRest(User user, List<String> targets, Request request, Response response)
					throws IOException {
				try {
					return sendOkResponse(response, new JsonPrimitive("active"));
				} catch (Exception e) {
					throw new IOException(e);
				}
			}
		};
		this.restApi.addEndpoint(endpoint);

		final var active = sendHttpRequest(this.port, "GET", "/rest/removable/status", ADMIN_AUTH, null);
		assertEquals(200, active.status());

		this.restApi.removeEndpoint(endpoint);

		final var removed = sendHttpRequest(this.port, "GET", "/rest/removable/status", ADMIN_AUTH, null);
		assertTrue(removed.status() >= 400);
	}

	@Test
	void testReservedChannelPathCannotBeOverridden() throws Exception {
		final var invoked = new AtomicBoolean(false);
		final var endpoint = new RestEndpoint() {

			@Override
			public List<List<String>> endpoints() {
				return List.of(List.of("channel", "_sum", "EssSoc"));
			}

			@Override
			public boolean requiresAuthentication() {
				return false;
			}

			@Override
			public boolean handleRest(User user, List<String> targets, Request request, Response response)
					throws IOException {
				invoked.set(true);
				return true;
			}
		};
		this.restApi.addEndpoint(endpoint);

		final var unauth = sendHttpRequest(this.port, "GET", "/rest/channel/_sum/EssSoc", null, null);
		assertTrue(unauth.status() >= 400);
		assertFalse(invoked.get());

		final var auth = sendHttpRequest(this.port, "GET", "/rest/channel/_sum/EssSoc", ADMIN_AUTH, null);
		assertEquals(200, auth.status());
		assertFalse(invoked.get());
		final var json = JsonUtils.getAsJsonObject(JsonUtils.parse(auth.body()));
		assertEquals("_sum/EssSoc", JsonUtils.getAsString(json, "address"));
		assertEquals(50, JsonUtils.getAsInt(json, "value"));
	}

	@Test
	void testUnknownPathStillRequiresAuthentication() throws Exception {
		final var unknownRest = sendHttpRequest(this.port, "GET", "/rest/nonexistent", null, null);
		assertTrue(unknownRest.status() >= 400);

		final var unknownRoot = sendHttpRequest(this.port, "GET", "/unknownroot", null, null);
		assertTrue(unknownRoot.status() >= 400);
	}

	private record HttpResult(int status, String body) {
	}

	private static HttpResult sendHttpRequest(int port, String method, String path, String authHeader, String payload)
			throws IOException {
		final var uri = URI.create("http://localhost:" + port + path);
		final var con = (HttpURLConnection) uri.toURL().openConnection();
		con.setRequestMethod(method);
		con.setConnectTimeout(5000);
		con.setReadTimeout(5000);
		if (authHeader != null) {
			con.setRequestProperty("Authorization", authHeader);
		}
		if (payload != null) {
			con.setDoOutput(true);
			try (var os = con.getOutputStream()) {
				os.write(payload.getBytes(StandardCharsets.UTF_8));
			}
		}
		final var status = con.getResponseCode();
		final var stream = status < 400 ? con.getInputStream() : con.getErrorStream();
		if (stream == null) {
			return new HttpResult(status, "");
		}
		try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
			final var content = new StringBuilder();
			String line;
			while ((line = reader.readLine()) != null) {
				content.append(line);
			}
			return new HttpResult(status, content.toString());
		}
	}
}
