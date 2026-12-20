package io.openems.common.utils;

import static io.openems.common.utils.DateUtils.roundDownToQuarter;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.test.TestUtils;

public class DateUtilsTest {

	@Test
	void testIsBetween() {
		final var from = Instant.parse("2025-02-03T01:00:00Z");
		final var to = Instant.parse("2025-02-03T02:00:00Z");

		assertTrue(DateUtils.isBetween(from, from, to));
		assertTrue(DateUtils.isBetween(Instant.parse("2025-02-03T01:30:00Z"), from, to));
		assertTrue(DateUtils.isBetween(to.minusNanos(1), from, to));

		assertFalse(DateUtils.isBetween(to, from, to));
		assertFalse(DateUtils.isBetween(from.minusNanos(1), from, to));
		assertFalse(DateUtils.isBetween(Instant.parse("2025-02-03T03:00:00Z"), from, to));

		assertFalse(DateUtils.isBetween(from, from, from));
		assertFalse(DateUtils.isBetween(Instant.parse("2025-02-03T01:30:00Z"), to, from));
	}

	@Test
	void testIsBetweenZonedDateTime() {
		final var from = ZonedDateTime.parse("2025-02-03T01:00:00+01:00[Europe/Berlin]");
		final var to = ZonedDateTime.parse("2025-02-03T02:00:00+01:00[Europe/Berlin]");

		assertTrue(DateUtils.isBetween(from, from, to));
		assertTrue(DateUtils.isBetween(ZonedDateTime.parse("2025-02-03T01:30:00+01:00[Europe/Berlin]"), from, to));
		assertTrue(DateUtils.isBetween(to.minusNanos(1), from, to));
		// same instant in a different zone is still inside the range
		assertTrue(DateUtils.isBetween(ZonedDateTime.parse("2025-02-03T00:30:00Z"), from, to));

		assertFalse(DateUtils.isBetween(to, from, to));
		assertFalse(DateUtils.isBetween(from.minusNanos(1), from, to));
		assertFalse(DateUtils.isBetween(ZonedDateTime.parse("2025-02-03T03:00:00+01:00[Europe/Berlin]"), from, to));
	}

	@Test
	void testIsBetweenLocalTime() {
		final var from = LocalTime.parse("01:00");
		final var to = LocalTime.parse("02:00");

		assertTrue(DateUtils.isBetween(from, from, to));
		assertTrue(DateUtils.isBetween(LocalTime.parse("01:30"), from, to));
		assertTrue(DateUtils.isBetween(to.minusNanos(1), from, to));

		assertFalse(DateUtils.isBetween(to, from, to));
		assertFalse(DateUtils.isBetween(from.minusNanos(1), from, to));
		assertFalse(DateUtils.isBetween(LocalTime.parse("03:00"), from, to));
	}

	@Test
	void testRoundDownToQuarter() {
		{
			var expected = ZonedDateTime.of(2023, 1, 2, 3, 0, 0, 0, ZoneId.of("UTC"));
			var source = ZonedDateTime.of(2023, 1, 2, 3, 4, 5, 6, ZoneId.of("UTC"));
			assertEquals(expected, roundDownToQuarter(source));
			assertEquals(expected.toInstant(), roundDownToQuarter(source.toInstant()));
		}
		{
			var expected = ZonedDateTime.of(2023, 1, 2, 3, 15, 0, 0, ZoneId.of("UTC"));
			var source = ZonedDateTime.of(2023, 1, 2, 3, 16, 17, 18, ZoneId.of("UTC"));
			assertEquals(expected, roundDownToQuarter(source));
			assertEquals(expected.toInstant(), roundDownToQuarter(source.toInstant()));
		}
	}

	@Test
	void testParseDateWithDmyFormat() throws Exception {
		var dateString = "11.11.2018";
		var expectedDate = LocalDate.of(2018, 11, 11);
		assertEquals(expectedDate, DateUtils.parseLocalDateOrError(dateString, DateUtils.DMY_FORMATTER));

		dateString = "31.02.2018";
		expectedDate = LocalDate.of(2018, 2, 28);
		assertEquals(expectedDate, DateUtils.parseLocalDateOrError(dateString, DateUtils.DMY_FORMATTER));
	}

	@Test
	void testParseDateWithDmyFormatMissingLeadingZeros() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError("1.1.2018", DateUtils.DMY_FORMATTER);
		});
	}

	@Test
	void testParseDateWithDmyFormatInvalidDate() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError("32.12.2018", DateUtils.DMY_FORMATTER);
		});
	}

	@Test
	void testParseZonedDateTimeOrNull() {
		assertNull(DateUtils.parseZonedDateTimeOrNull(null));
		assertNull(DateUtils.parseZonedDateTimeOrNull(""));
		assertNull(DateUtils.parseZonedDateTimeOrNull("    "));
		assertNull(DateUtils.parseZonedDateTimeOrNull("abcde"));
		assertNotNull(DateUtils.parseZonedDateTimeOrNull("2007-12-03T10:15:30+01:00[Europe/Paris]"));
	}

	@Test
	void testParseZonedDateTimeOrErrorNull() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseZonedDateTimeOrError(null);
		});
	}

	@Test
	void testParseZonedDateTimeOrErrorEmpty() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseZonedDateTimeOrError("");
		});
	}

	@Test
	void testParseZonedDateTimeOrErrorBlank() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseZonedDateTimeOrError("      ");
		});
	}

	@Test
	void testParseZonedDateTimeOrErrorLetters() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseZonedDateTimeOrError("abc");
		});
	}

	@Test
	void testParseZonedDateTimeOrErrorSuccess() throws OpenemsException {
		final ZonedDateTime datetime = DateUtils.parseZonedDateTimeOrError("2007-12-03T10:15:30+01:00[Europe/Paris]");
		assertEquals(2007, datetime.getYear());
		assertEquals(12, datetime.getMonthValue());
		assertEquals(3, datetime.getDayOfMonth());
	}

	@Test
	void testParseLocalDateOrNull() {
		assertNull(DateUtils.parseLocalDateOrNull(null));
		assertNull(DateUtils.parseLocalDateOrNull(""));
		assertNull(DateUtils.parseLocalDateOrNull("    "));
		assertNull(DateUtils.parseLocalDateOrNull("abcde"));
		assertNotNull(DateUtils.parseLocalDateOrNull("2007-12-03"));
	}

	@Test
	void testParseLocalDateOrErrorNull() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError(null);
		});
	}

	@Test
	void testParseLocalDateOrErrorEmpty() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError("");
		});
	}

	@Test
	void testParseLocalDateOrErrorBlank() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError("      ");
		});
	}

	@Test
	void testParseLocalDateOrErrorLetters() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalDateOrError("abc");
		});
	}

	@Test
	void testParseLocalDateOrErrorSuccess() throws OpenemsException {
		final LocalDate date = DateUtils.parseLocalDateOrError("2007-12-03");
		assertEquals(2007, date.getYear());
		assertEquals(12, date.getMonthValue());
		assertEquals(3, date.getDayOfMonth());
	}

	@Test
	void testParseLocalTimeOrNull() {
		assertNull(DateUtils.parseLocalTimeOrNull(null));
		assertNull(DateUtils.parseLocalTimeOrNull(""));
		assertNull(DateUtils.parseLocalTimeOrNull("    "));
		assertNull(DateUtils.parseLocalTimeOrNull("abcde"));
		assertNotNull(DateUtils.parseLocalTimeOrNull("10:15"));
	}

	@Test
	void testParseLocalTimeOrErrorNull() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError(null);
		});
	}

	@Test
	void testParseLocalTimeOrErrorEmpty() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("");
		});
	}

	@Test
	void testParseLocalTimeOrErrorBlank() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("      ");
		});
	}

	@Test
	void testParseLocalTimeOrErrorLetters() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("abc");
		});
	}

	@Test
	void testParseLocalTimeOrErrorSuccess() throws Exception {
		var timeString = "10:15";
		var expectedTime = LocalTime.of(10, 15);
		assertEquals(expectedTime, DateUtils.parseLocalTimeOrError(timeString));

		timeString = "23:13";
		expectedTime = LocalTime.of(23, 13);
		assertEquals(expectedTime, DateUtils.parseLocalTimeOrError(timeString));

		timeString = "00:13";
		expectedTime = LocalTime.of(0, 13);
		assertEquals(expectedTime, DateUtils.parseLocalTimeOrError(timeString));
	}

	@Test
	void testParseLocalTimeOrErrorSuccess24Hour() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("24:00");
		});
	}

	@Test
	void testParseLocalTimeOrErrorSuccess24HourWithTimeFormatter() throws Exception {
		assertEquals(LocalTime.of(0, 0), DateUtils.parseLocalTimeOrError("24:00", DateUtils.TIME_FORMATTER));
	}

	@Test
	void testParseLocalTimeOrErrorSuccessInvalidTime() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("25:21");
		});
	}

	@Test
	void testParseLocalTimeOrErrorSuccessInvalidTime2() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("24:13");
		});
	}

	@Test
	void testParseLocalTimeOrErrorSuccessMissingLeadingZero() {
		assertThrows(OpenemsException.class, () -> {
			DateUtils.parseLocalTimeOrError("0:13");
		});
	}

	@Test
	void testMin() {
		final var now0 = ZonedDateTime.now(TestUtils.createDummyClock());
		final var now1 = now0.plusDays(1);
		assertEquals(now0, DateUtils.min(null, now1, null, now0));
	}

	@Test
	void testMax() {
		final var now0 = Instant.now(TestUtils.createDummyClock());
		final var now1 = now0.plus(Duration.ofDays(1));
		assertEquals(now1, DateUtils.max(null, now1, null, now0));
	}

	@Test
	void testDurationUntilNextQuarter() {
		// 10:07:30
		var fixedTime = ZonedDateTime.of(2026, 1, 2, 10, 7, 30, 0, ZoneId.of("UTC"));
		var clock = Clock.fixed(fixedTime.toInstant(), fixedTime.getZone());

		var duration = DateUtils.durationUntilNextQuarter(clock);

		var expected = Duration.ofMinutes(7).plusSeconds(30);
		assertEquals(expected, duration);
	}

	@Test
	void testNthWeekdayOfMonth() {
		var now = ZonedDateTime.now(TestUtils.createDummyClock());
		assertEquals(DayOfWeek.WEDNESDAY, now.getDayOfWeek());
		assertEquals("2020-01-01T00:00Z", now.toString());
		assertEquals(1, DateUtils.nthWeekdayOfMonth(now));
		now = now.plusWeeks(1);
		assertEquals("2020-01-08T00:00Z", now.toString());
		assertEquals(2, DateUtils.nthWeekdayOfMonth(now));
		now = now.plusWeeks(1);
		assertEquals("2020-01-15T00:00Z", now.toString());
		assertEquals(3, DateUtils.nthWeekdayOfMonth(now));
		now = now.plusWeeks(1);
		assertEquals("2020-01-22T00:00Z", now.toString());
		assertEquals(4, DateUtils.nthWeekdayOfMonth(now));
		now = now.plusWeeks(1);
		assertEquals("2020-01-29T00:00Z", now.toString());
		assertEquals(5, DateUtils.nthWeekdayOfMonth(now));
		now = now.plusWeeks(1);
		assertEquals("2020-02-05T00:00Z", now.toString());
		assertEquals(1, DateUtils.nthWeekdayOfMonth(now));
	}

	@Test
	void testTime() {
		assertTrue(DateUtils.isAfterOrEquals(Instant.parse("2025-02-03T02:00:00Z"),
				Instant.parse("2025-02-03T01:00:00Z")));
		assertTrue(DateUtils.isAfterOrEquals(Instant.parse("2025-02-03T02:00:00Z"),
				Instant.parse("2025-02-03T02:00:00Z")));
		assertFalse(DateUtils.isAfterOrEquals(Instant.parse("2025-02-03T00:00:00Z"),
				Instant.parse("2025-02-03T02:00:00Z")));

		assertTrue(DateUtils.isBeforeOrEquals(Instant.parse("2025-02-03T00:00:00Z"),
				Instant.parse("2025-02-03T01:00:00Z")));
		assertTrue(DateUtils.isBeforeOrEquals(Instant.parse("2025-02-03T02:00:00Z"),
				Instant.parse("2025-02-03T02:00:00Z")));
		assertFalse(DateUtils.isBeforeOrEquals(Instant.parse("2025-02-03T03:00:00Z"),
				Instant.parse("2025-02-03T02:00:00Z")));
	}
}
