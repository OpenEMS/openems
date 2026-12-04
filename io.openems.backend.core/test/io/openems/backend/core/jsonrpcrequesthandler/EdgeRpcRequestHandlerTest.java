package io.openems.backend.core.jsonrpcrequesthandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.openems.backend.common.metadata.Edge;
import io.openems.backend.common.metadata.EdgeHandler;
import io.openems.backend.common.metadata.SimpleEdgeHandler;
import io.openems.backend.common.metadata.User;
import io.openems.backend.common.test.DummyEdge;
import io.openems.backend.common.test.DummyEdgeManager;
import io.openems.backend.common.test.DummyMetadata;
import io.openems.backend.common.test.DummyUser;
import io.openems.common.event.EventReader;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.request.GetEdgeConfigRequest;
import io.openems.common.jsonrpc.response.GetEdgeConfigResponse;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;

public class EdgeRpcRequestHandlerTest {

	private static final String EDGE_ID = "edge0";
	private static final DummyUser USER = DummyUser.DUMMY_GUEST;

	/**
	 * Cached config with factories → served directly, no Edge contact.
	 */
	@Test
	public void testGetEdgeConfig_returnsCache_whenFactoriesPresent()
			throws OpenemsNamedException, ExecutionException, InterruptedException {
		final var cachedConfig = buildConfigWithFactory();
		final var calls = new AtomicInteger();
		final var handler = buildHandler(cachedConfig, false, EdgeConfig.empty(), calls);

		final var result = invokeGetEdgeConfig(handler);

		assertFalse(result.getFactories().isEmpty(), "cached config must have factories");
		assertEquals(0, calls.get());
	}

	/**
	 * Empty cached config + Edge online → live config fetched from Edge.
	 */
	@Test
	public void testGetEdgeConfig_fetchesLive_whenFactoriesEmptyAndOnline()
			throws OpenemsNamedException, ExecutionException, InterruptedException {
		final var liveConfig = buildConfigWithFactory();
		final var calls = new AtomicInteger();
		final var handler = buildHandler(EdgeConfig.empty(), true, liveConfig, calls);

		final var result = invokeGetEdgeConfig(handler);

		assertFalse(result.getFactories().isEmpty(), "live config must have factories");
		assertFalse(invokeGetEdgeConfig(handler).getFactories().isEmpty(), "cache must contain live config");
		assertEquals(1, calls.get(), "second request must use refreshed cache");
	}

	/**
	 * Empty cached config + Edge offline → empty cache returned, no live fetch.
	 */
	@Test
	public void testGetEdgeConfig_returnsEmptyCache_whenFactoriesEmptyAndOffline()
			throws OpenemsNamedException, ExecutionException, InterruptedException {
		final var calls = new AtomicInteger();
		final var handler = buildHandler(EdgeConfig.empty(), false, buildConfigWithFactory(), calls);

		final var result = invokeGetEdgeConfig(handler);

		assertTrue(result.getFactories().isEmpty(), "offline: empty cache must be returned");
		assertEquals(0, calls.get());
	}

	@Test
	public void testGetEdgeConfig_returnsCache_whenLiveFetchFails()
			throws OpenemsNamedException, ExecutionException, InterruptedException {
		final var calls = new AtomicInteger();
		final var handler = buildHandler(EdgeConfig.empty(), true, null, calls);

		assertTrue(invokeGetEdgeConfig(handler).getFactories().isEmpty(), "failed fetch must return cached config");
		assertEquals(1, calls.get());
	}

	// --- helpers ---

	private static EdgeConfig invokeGetEdgeConfig(EdgeRpcRequestHandler handler)
			throws OpenemsNamedException, ExecutionException, InterruptedException {
		final var request = new GetEdgeConfigRequest();
		final var edgeRpcRequest = new EdgeRpcRequest(EDGE_ID, request);
		final var edgeRpcResponse = handler.handleRequest(USER, UUID.randomUUID(), edgeRpcRequest).get();
		// EdgeRpcResponse.getResult() = { "payload": { "jsonrpc", "id", "result": <EdgeConfig json> } }
		final var configJson = edgeRpcResponse.getResult()
				.get("payload").getAsJsonObject()
				.get("result").getAsJsonObject();
		return EdgeConfig.fromJson(configJson);
	}

	private static EdgeRpcRequestHandler buildHandler(EdgeConfig cachedConfig, boolean edgeOnline,
			EdgeConfig liveConfig, AtomicInteger calls) {
		final var parent = new CoreJsonRpcRequestHandlerImpl();
		final var cache = new SimpleEdgeHandler();
		final var refreshed = new AtomicBoolean();
		parent.metadata = new DummyMetadata(e -> {
			if (Edge.Events.ON_SET_CONFIG.equals(e.getTopic())) {
				cache.setEdgeConfigFromEvent(new EventReader(e), (edge, oldConfig, newConfig) -> { });
				refreshed.set(true);
			}
		}) {
			@Override
			public Optional<Edge> getEdge(String edgeId) {
				final var edge = new DummyEdge(this, EDGE_ID, "", "", "", ZonedDateTime.now());
				edge.setOnline(edgeOnline);
				return Optional.of(edge);
			}

			@Override
			public EdgeHandler edge() {
				return edgeId -> refreshed.get() ? cache.getEdgeConfig(edgeId) : cachedConfig;
			}

			@Override
			public Role getUserRole(User user, String edgeId) {
				return Role.GUEST;
			}
		};

		parent.edgeManager = new DummyEdgeManager(Collections.emptyMap()) {
			@Override
			public CompletableFuture<JsonrpcResponseSuccess> send(String edgeId, User user, Role role,
					JsonrpcRequest request) {
				calls.incrementAndGet();
				if (liveConfig == null) {
					return CompletableFuture.failedFuture(new OpenemsException("Live config unavailable"));
				}
				return CompletableFuture.completedFuture(new GetEdgeConfigResponse(request.getId(), liveConfig));
			}
		};

		return new EdgeRpcRequestHandler(parent);
	}

	private static EdgeConfig buildConfigWithFactory() {
		return EdgeConfig.fromJson(JsonUtils.buildJsonObject()
				.add("components", JsonUtils.buildJsonObject()
						.add("ctrlApiWebsocket0", JsonUtils.buildJsonObject()
								.addProperty("factoryId",
										"io.openems.impl.controller.api.websocket.WebsocketApiController")
								.build())
						.build())
				.add("factories", JsonUtils.buildJsonObject()
						.add("io.openems.impl.controller.api.websocket.WebsocketApiController",
								JsonUtils.buildJsonObject()
										.addProperty("id",
												"io.openems.impl.controller.api.websocket.WebsocketApiController")
										.add("properties", JsonUtils.buildJsonArray().build())
										.add("natureIds", JsonUtils.buildJsonArray().build())
										.build())
						.build())
				.build());
	}
}
