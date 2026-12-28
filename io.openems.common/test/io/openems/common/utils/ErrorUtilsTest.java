package io.openems.common.utils;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorUtilsTest {

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 3 })
	void testUnpackException(int depth) {
		var cause = new IllegalArgumentException("Original cause");
		Throwable throwable = cause;
		for (var i = 0; i < depth; i++) {
			throwable = new CompletionException(throwable);
		}

		assertSame(cause, ErrorUtils.unpackException(throwable));
	}

	@Test
	void testUnpackExceptionStopsAtNonCompletionException() {
		var cause = new IllegalStateException(new CompletionException(new IllegalArgumentException("Original cause")));
		var throwable = new CompletionException(cause);

		assertSame(cause, ErrorUtils.unpackException(throwable));
	}

}
