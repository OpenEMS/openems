package io.openems.backend.rabotcharge.api;

import java.util.concurrent.CompletableFuture;

public interface RabotChargeBackendApi {

	/**
	 * Registers the rabot customer for the given edge. An empty customerNumber and
	 * no customerToken removes the mapping.
	 *
	 * @param customerNumber the rabot customer number; empty to unregister or when
	 *                       a customerToken is given. A non-blank value only
	 *                       triggers a registration — the registered number is the
	 *                       one rabot reports for the link consent of this edge
	 * @param customerToken  a backend-issued customer token; if valid, the customer
	 *                       number is taken from the token
	 * @param edgeId         the edge id
	 * @return a future with the backend-issued customer token when one was minted
	 *         (after a consent-verified registration); null otherwise
	 */
	CompletableFuture<String> registerCustomer(String customerNumber, String customerToken, String edgeId);

	/**
	 * Creates a rabot customer link (authorization url) using the backend-held
	 * partner credentials.
	 *
	 * @param redirectUrl the OpenEMS redirect url
	 * @param edgeId      the edge id that starts the link flow
	 * @return future with the authorization url
	 */
	CompletableFuture<String> getCustomerLink(String redirectUrl, String edgeId);

}
