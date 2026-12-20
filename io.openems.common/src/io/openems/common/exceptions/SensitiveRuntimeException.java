package io.openems.common.exceptions;

import java.io.Serial;

/**
 * A {@link RuntimeException} that is used to indicate that the exception
 * message contains sensitive information and should not be exposed to the user.
 */
public abstract class SensitiveRuntimeException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	protected SensitiveRuntimeException(String message) {
		super(message);
	}

	protected SensitiveRuntimeException(String message, Throwable cause) {
		super(message, cause);
	}

	/**
	 * Returns a sanitized version of this exception that can be safely exposed to
	 * the user.
	 *
	 * @return a sanitized version of this exception
	 */
	public abstract OpenemsError.OpenemsNamedException getSanitizedException();
}
