package io.openems.common.timedata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

import io.openems.common.test.TimeLeapClock;

class TimeoutTest {

	@Test
	void test() {
		final var timeout = Timeout.ofSeconds(120);
		final var timeLeap = new TimeLeapClock();
		timeout.start(timeLeap);

		timeLeap.leap(20, ChronoUnit.SECONDS);
		assertFalse(timeout.elapsed(timeLeap));

		timeLeap.leap(121, ChronoUnit.SECONDS);
		assertTrue(timeout.elapsed(timeLeap));
	}

}
