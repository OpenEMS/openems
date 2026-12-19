package io.openems.backend.edge.manager.requesthandler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class RabotEdgeRpcRequestHandlerTest {

	private static final String ALLOWED = "https://fems.example.com/device/edge0/settings/app/oauth";

	@Test
	void exactMatchIsAllowed() {
		assertTrue(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(ALLOWED, Set.of(ALLOWED)));
	}

	@Test
	void stateQueryParamIsAllowed() {
		assertTrue(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(ALLOWED + "?state=abc123", Set.of(ALLOWED)));
	}

	@Test
	void otherHostIsRejected() {
		assertFalse(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(//
				"https://evil.example.com/callback?state=abc", Set.of(ALLOWED)));
	}

	@Test
	void otherQueryParamIsRejected() {
		assertFalse(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(ALLOWED + "?code=abc", Set.of(ALLOWED)));
	}

	@Test
	void blankRedirectUriInRegistryDoesNotMatchRelativeUrl() {
		// a client misconfigured with redirectUri="" must not turn the allow-list into
		// a prefix match for relative urls
		assertFalse(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl("?state=abc", Set.of("", ALLOWED)));
	}

	@Test
	void nullRedirectUriInRegistryIsIgnored() {
		final var onlyNull = new HashSet<String>();
		onlyNull.add(null);
		assertFalse(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(ALLOWED, onlyNull));

		final var mixed = new HashSet<String>();
		mixed.add(null);
		mixed.add(ALLOWED);
		assertTrue(RabotEdgeRpcRequestHandler.isAllowedRedirectUrl(ALLOWED + "?state=abc", mixed));
	}
}
