package io.openems.common.utils;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

public class ErrorUtils {

	private ErrorUtils() {
	}

	/**
	 * Unpacks a {@link CompletionException} to get the original cause of the
	 * exception.
	 *
	 * @param throwable the {@link Throwable} to unpack
	 * @return the original cause of the exception, or the input {@link Throwable}
	 *         if it is not a {@link CompletionException}
	 */
	public static Throwable unpackException(Throwable throwable) {
		if (throwable instanceof CompletionException || throwable instanceof ExecutionException) {
			if (throwable.getCause() != null) {
				return unpackException(throwable.getCause());
			}
		}

		return throwable;
	}

}
