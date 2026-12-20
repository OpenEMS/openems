package io.openems.backend.b2brest.servlet;

import static io.openems.common.utils.FunctionUtils.doNothing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class PathRequestHandlerTest {

	@Test
	void testDispatchesToMatchingRouteWithPathVariables() {
		var sut = new PathRequestHandler();
		var pathVariables = new AtomicReference<Map<String, String>>();

		sut.addRoute("/{customer_id}/{contract_id}/feed-limitation", (variables, _, _) -> {
			pathVariables.set(variables);
		});

		var wasHandled = sut.handle("/111/222/feed-limitation", null, null);

		assertTrue(wasHandled);
		assertEquals(Map.of("customer_id", "111", "contract_id", "222"), pathVariables.get());
	}

	@Test
	void testReturnsFalseForUnknownRoute() {
		var sut = new PathRequestHandler();
		var calls = new AtomicInteger();

		sut.addRoute("/{customer_id}/{contract_id}/feed-limitation", (_, _, _) -> {
			calls.incrementAndGet();
		});

		var wasHandled = sut.handle("/111/222/other-endpoint", null, null);

		assertFalse(wasHandled);
		assertEquals(0, calls.get());
	}

	@Test
	void testRejectsEmptyPathVariableName() {
		var sut = new PathRequestHandler();

		assertThrows(IllegalArgumentException.class, //
				() -> sut.addRoute("/{}/222/feed-limitation", (_, _, _) -> doNothing()));
	}
}
