package io.openems.backend.edge.manager.requesthandler;

import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;

import io.openems.backend.edge.manager.EdgeManagerImpl;
import io.openems.backend.oauthregistry.OAuthRegistry;
import io.openems.backend.rabotcharge.api.RabotChargeBackendApi;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.request.RabotCustomerLinkRequest;
import io.openems.common.jsonrpc.request.RabotRegisterCustomerRequest;
import io.openems.common.jsonrpc.response.RabotCustomerLinkResponse;
import io.openems.common.jsonrpc.response.RabotRegisterCustomerResponse;
import io.openems.common.logger.ContextLogger;

@Component
public class RabotEdgeRpcRequestHandler implements EdgeRpcRequestHandler {

	private final Logger log = new ContextLogger(RabotEdgeRpcRequestHandler.class, "RabotCharge");

	@Reference(cardinality = OPTIONAL, policy = DYNAMIC, policyOption = GREEDY)
	private volatile RabotChargeBackendApi rabotChargeBackendApi;

	@Reference
	private OAuthRegistry oAuthRegistry;

	@Override
	public CompletableFuture<? extends JsonrpcResponseSuccess> handleEdgeRpcRequest(EdgeManagerImpl edgeManager,
			EdgeRpcRequest edgeRpcRequest) throws OpenemsError.OpenemsNamedException {

		final var edgeId = edgeRpcRequest.getEdgeId();
		final var request = edgeRpcRequest.getPayload();
		return switch (request.getMethod()) {
		case RabotCustomerLinkRequest.METHOD -> //
			this.handleRabotCustomerLink(RabotCustomerLinkRequest.from(request), edgeId);
		case RabotRegisterCustomerRequest.METHOD -> //
			this.handleRegisterRabotCustomer(RabotRegisterCustomerRequest.from(request), edgeId);
		default -> null;
		};
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleRabotCustomerLink(
			RabotCustomerLinkRequest request, String edgeId) throws OpenemsException {
		final var rabotBackend = this.rabotChargeBackendApi;
		if (rabotBackend == null) {
			throw new OpenemsException("Rabot backend is not configured");
		}
		final var redirectUrl = request.getRedirectUrl();
		if (!isAllowedRedirectUrl(redirectUrl, this.oAuthRegistry.getRedirectUris())) {
			this.log.warn("Rejected rabot customer link for edge {}: redirectUrl is not a registered redirect uri: {}",
					edgeId, redirectUrl);
			throw new OpenemsException("redirectUrl is not an allowed redirect uri");
		}
		this.log.info("Rabot customer link requested for edge {}", edgeId);
		return rabotBackend.getCustomerLink(redirectUrl, edgeId)
				.thenApply(url -> new RabotCustomerLinkResponse(request.getId(), url));
	}

	/**
	 * Checks a redirect url against the registered OAuth redirect uris. An exact
	 * match is allowed, optionally with a single appended {@code state} query
	 * parameter (used for the OAuth state check on the callback).
	 *
	 * @param redirectUrl         the redirect url to check
	 * @param allowedRedirectUrls the registered redirect uris
	 * @return true if the redirect url is allowed
	 */
	static boolean isAllowedRedirectUrl(String redirectUrl, Set<String> allowedRedirectUrls) {
		for (var allowed : allowedRedirectUrls) {
			if (allowed == null || allowed.isBlank()) {
				// a misconfigured client must not widen the allow-list
				continue;
			}
			if (redirectUrl.equals(allowed)) {
				return true;
			}
			final var separator = allowed.contains("?") ? "&" : "?";
			final var stateParam = separator + "state=";
			if (redirectUrl.startsWith(allowed + stateParam)) {
				final var stateValue = redirectUrl.substring(allowed.length() + stateParam.length());
				if (!stateValue.isEmpty() && !stateValue.contains("&")) {
					return true;
				}
			}
		}
		return false;
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleRegisterRabotCustomer(
			RabotRegisterCustomerRequest request, String edgeId) throws OpenemsException {
		final var rabotBackend = this.rabotChargeBackendApi;
		if (rabotBackend == null) {
			throw new OpenemsException("Rabot backend is not configured");
		}
		// the customer number is not used as sent: a non-blank value only triggers the
		// registration, the number itself is the one rabot reports for the link consent
		final var customerNumber = request.getCustomerNumber();
		final var customerToken = request.getCustomerToken();
		return rabotBackend.registerCustomer(customerNumber, customerToken, edgeId)
				.thenApply(token -> new RabotRegisterCustomerResponse(request.getId(), token));
	}

}
