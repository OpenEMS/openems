package io.openems.edge.bridge.http;

import static java.util.Collections.emptyMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.osgi.service.event.Event;

import io.openems.common.bridge.http.BridgeHttpImpl;
import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.BridgeHttp.Endpoint;
import io.openems.common.bridge.http.api.HttpMethod;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpExecutor;
import io.openems.common.bridge.http.dummy.DummyEndpointFetcher;
import io.openems.common.utils.FunctionUtils;
import io.openems.edge.bridge.http.cycle.CycleSubscriber;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleService;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleService.CycleEndpoint;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleServiceDefinition;
import io.openems.edge.common.event.EdgeEventConstants;

class BridgeHttpCycleTest {

	private DummyEndpointFetcher fetcher;
	private CycleSubscriber cycleSubscriber;
	private DummyBridgeHttpExecutor pool;
	private BridgeHttp bridgeHttp;
	private HttpBridgeCycleService cycleService;

	@BeforeEach
	void before() throws Exception {
		this.cycleSubscriber = new CycleSubscriber();
		this.fetcher = new DummyEndpointFetcher();
		this.pool = new DummyBridgeHttpExecutor();
		this.bridgeHttp = new BridgeHttpImpl(//
				this.fetcher, //
				this.pool //
		);

		this.fetcher.addEndpointHandler(endpoint -> {
			return switch (endpoint.url()) {
			case "dummy" -> HttpResponse.ok("success");
			case "error" -> throw new RuntimeException();
			default -> null;
			};
		});
		this.cycleService = this.bridgeHttp.createService(new HttpBridgeCycleServiceDefinition(this.cycleSubscriber));
	}

	@AfterEach
	void after() throws Exception {
		((BridgeHttpImpl) this.bridgeHttp).deactivate();
	}

	@Test
	void test() throws Exception {
		final var callCount = new AtomicInteger(0);
		this.cycleService.subscribeCycle(3, "dummy", t -> {
			assertEquals("success", t.data());
			callCount.incrementAndGet();
		});

		assertEquals(0, callCount.get());
		this.nextCycle();
		this.pool.update();
		assertEquals(0, callCount.get());
		this.nextCycle();
		this.pool.update();
		assertEquals(0, callCount.get());
		this.nextCycle();
		this.pool.update();

		assertEquals(1, callCount.get());
	}

	@Test
	void testNotRunningMultipleTimes() throws Exception {
		final var callCount = new AtomicInteger(0);

		this.cycleService.subscribeEveryCycle("dummy", t -> {
			assertEquals("success", t.data());
			callCount.incrementAndGet();
		});

		assertEquals(0, callCount.get());
		this.nextCycle();
		this.pool.update();

		assertEquals(1, callCount.get());
		this.nextCycle();
		assertEquals(1, callCount.get());
		this.nextCycle();
		assertEquals(1, callCount.get());
		this.nextCycle();

		this.pool.update();

		assertEquals(2, callCount.get());
		this.nextCycle();
		this.pool.update();
		assertEquals(3, callCount.get());
		this.nextCycle();
		this.pool.update();
	}

	@Test
	void testRequestFail() throws Exception {
		final var error = new CompletableFuture<Throwable>();
		this.cycleService.subscribeEveryCycle("error", FunctionUtils::doNothing, error::complete);

		this.nextCycle();
		this.pool.update();
		assertNotNull(error.get());
	}

	@Test
	void testCreateCycleEndpointWithZeroCycle() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> {
			new CycleEndpoint(//
					0, //
					() -> new Endpoint("url", HttpMethod.GET, BridgeHttp.DEFAULT_CONNECT_TIMEOUT,
							BridgeHttp.DEFAULT_READ_TIMEOUT, null, emptyMap()), //
					FunctionUtils::doNothing, //
					FunctionUtils::doNothing //
			);
		});
	}

	private void nextCycle() {
		this.cycleSubscriber
				.handleEvent(new Event(EdgeEventConstants.TOPIC_CYCLE_BEFORE_PROCESS_IMAGE, new HashMap<>()));
	}

}
