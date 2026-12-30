package io.openems.edge.controller.api.rest.api;

import java.io.IOException;
import java.util.List;

import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.osgi.annotation.versioning.ConsumerType;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.edge.common.user.User;

@ConsumerType
public interface RestEndpoint {

	/**
	 * Gets the path segment lists handled by this endpoint below {@code /rest/}.
	 *
	 * @return list of path segment lists (for example {@code List.of("data", "report")})
	 */
	public List<List<String>> endpoints();

	/**
	 * Checks whether this endpoint handles the given request path segments below
	 * {@code /rest/}.
	 *
	 * @param targets path segments below {@code /rest/}
	 * @return {@code true} if this endpoint handles the request
	 */
	public default boolean matches(List<String> targets) {
		return this.endpoints().contains(targets);
	}

	/**
	 * Returns whether incoming requests to this endpoint require HTTP Basic
	 * authentication.
	 *
	 * @return {@code true} if a valid OpenEMS {@link User} is required (default),
	 *         or {@code false} for unauthenticated endpoints such as webhook push
	 *         receivers
	 */
	public default boolean requiresAuthentication() {
		return true;
	}

	/**
	 * Handles a matched REST request below {@code /rest/}.
	 *
	 * @param user     the authenticated {@link User}, or {@code null} if
	 *                 {@link #requiresAuthentication()} returned {@code false} and
	 *                 no credentials were sent
	 * @param targets  path segments below {@code /rest/}
	 * @param request  the Jetty {@link Request}
	 * @param response the Jetty {@link Response}
	 * @return {@code true} if the response has been handled
	 * @throws IOException           on I/O error
	 * @throws OpenemsNamedException on OpenEMS error
	 */
	public boolean handleRest(User user, List<String> targets, Request request, Response response)
			throws IOException, OpenemsNamedException;

}
