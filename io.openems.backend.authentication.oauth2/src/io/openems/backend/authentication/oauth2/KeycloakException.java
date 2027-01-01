package io.openems.backend.authentication.oauth2;

import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.SensitiveRuntimeException;
import io.openems.common.types.HttpStatus;

public class KeycloakException extends SensitiveRuntimeException {

	private static final long serialVersionUID = 1L;

	public KeycloakException(Throwable cause) {
		super("A keycloak exception occurred: " + cause.getMessage(), cause);
	}

	public KeycloakException(String message, Throwable cause) {
		super(message, cause);
	}

	@Override
	public OpenemsError.OpenemsNamedException getSanitizedException() {
		return OpenemsError.BACKEND_AUTH_SERVICE_ERROR.exception();
	}

	/**
	 * Converts a {@link HttpError.ResponseError} to a {@link KeycloakException}.
	 *
	 * @param responseException the {@link HttpError.ResponseError} to convert
	 * @return a {@link KeycloakException} representing the error
	 */
	public static KeycloakException from(HttpError.ResponseError responseException) {
		return new KeycloakResponseException(responseException.status, responseException.body);
	}

	public static class KeycloakResponseException extends KeycloakException {
		private static final long serialVersionUID = 1L;

		public final HttpStatus statusCode;
		public final String responseBody;

		public KeycloakResponseException(HttpStatus statusCode, String responseBody) {
			super("Keycloak error: Status code " + statusCode + " and body: " + responseBody, null);
			this.statusCode = statusCode;
			this.responseBody = responseBody;
		}
	}
}
