package io.openems.common.utils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.timedata.DurationUnit;

public class DateUtils {

	/**
	 * Day-Month-Year with dots separated {@link DateTimeFormatter}.
	 */
	public static final DateTimeFormatter DMY_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");

	/**
	 * {@link DateTimeFormatter} with inclusively 24:00 which is converted to 00:00.
	 */
	public static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

	/**
	 * Total number of 15-minute intervals (quarter-hours) in a day (96).
	 */
	public static final int QUARTERS_PER_DAY = 96;

	private DateUtils() {
	}

	/**
	 * Checks if an {@link Instant} is between two other {@link Instant Instants},
	 * inclusive of the start and exclusive of the end.
	 * 
	 * @param instant       the {@link Instant} to check
	 * @param fromInclusive the start {@link Instant}, inclusive
	 * @param toExclusive   the end {@link Instant}, exclusive
	 * @return true if the instant is between fromInclusive and toExclusive, false
	 *         otherwise
	 */
	public static boolean isBetween(Instant instant, Instant fromInclusive, Instant toExclusive) {
		return !instant.isBefore(fromInclusive) && instant.isBefore(toExclusive);
	}

	/**
	 * Checks if a {@link ZonedDateTime} is between two other {@link ZonedDateTime
	 * ZonedDateTimes}, inclusive of the start and exclusive of the end.
	 *
	 * @param dateTime      the {@link ZonedDateTime} to check
	 * @param fromInclusive the start {@link ZonedDateTime}, inclusive
	 * @param toExclusive   the end {@link ZonedDateTime}, exclusive
	 * @return true if the dateTime is between fromInclusive and toExclusive, false
	 *         otherwise
	 */
	public static boolean isBetween(ZonedDateTime dateTime, ZonedDateTime fromInclusive, ZonedDateTime toExclusive) {
		return isBetween(dateTime.toInstant(), fromInclusive.toInstant(), toExclusive.toInstant());
	}

	/**
	 * Checks if a {@link LocalTime} is between two other {@link LocalTime
	 * LocalTimes}, inclusive of the start and exclusive of the end.
	 *
	 * @param time          the {@link LocalTime} to check
	 * @param fromInclusive the start {@link LocalTime}, inclusive
	 * @param toExclusive   the end {@link LocalTime}, exclusive
	 * @return true if the time is between fromInclusive and toExclusive, false
	 *         otherwise
	 */
	public static boolean isBetween(LocalTime time, LocalTime fromInclusive, LocalTime toExclusive) {
		return !time.isBefore(fromInclusive) && time.isBefore(toExclusive);
	}

	/**
	 * Rounds a {@link ZonedDateTime} down to given minutes.
	 *
	 * @param d       the {@link ZonedDateTime}
	 * @param minutes the minutes to round down to; max 59
	 * @return the rounded result
	 */
	public static ZonedDateTime roundDownToMinutes(ZonedDateTime d, int minutes) {
		return d.truncatedTo(DurationUnit.ofMinutes(minutes));
	}

	/**
	 * Rounds a {@link Instant} down to given minutes.
	 *
	 * @param d       the {@link Instant}
	 * @param minutes the minutes to round down to; max 59
	 * @return the rounded result
	 */
	public static Instant roundDownToMinutes(Instant d, int minutes) {
		return d.truncatedTo(DurationUnit.ofMinutes(minutes));
	}

	/**
	 * Rounds a {@link ZonedDateTime} down to next quarter (15 minutes).
	 *
	 * @param d the {@link ZonedDateTime}
	 * @return the rounded result
	 */
	public static ZonedDateTime roundDownToQuarter(ZonedDateTime d) {
		return roundDownToMinutes(d, 15);
	}

	/**
	 * Rounds a {@link Instant} down to next quarter (15 minutes).
	 *
	 * @param d the {@link Instant}
	 * @return the rounded result
	 */
	public static Instant roundDownToQuarter(Instant d) {
		return roundDownToMinutes(d, 15);
	}

	/**
	 * Asserts that both dates are in the same timezone.
	 *
	 * @param date1 the first Date
	 * @param date2 the second Date
	 * @throws OpenemsException if dates are not in the same timezone
	 */
	public static void assertSameTimezone(ZonedDateTime date1, ZonedDateTime date2) throws OpenemsException {
		if (ZoneOffset.from(date1).getTotalSeconds() != ZoneOffset.from(date2).getTotalSeconds()) {
			throw new OpenemsException("FromDate and ToDate need to be in the same timezone!");
		}
	}

	/**
	 * Parses a string to an {@link ZonedDateTime} or returns null.
	 * 
	 * <p>
	 * See {@link ZonedDateTime#parse(CharSequence)}
	 * 
	 * @param date the string value
	 * @return a {@link ZonedDateTime} or null
	 */
	public static ZonedDateTime parseZonedDateTimeOrNull(String date) {
		return parseZonedDateTimeOrNull(date, DateTimeFormatter.ISO_ZONED_DATE_TIME);
	}

	/**
	 * Parses a string to an {@link ZonedDateTime} or returns null.
	 * 
	 * <p>
	 * See {@link ZonedDateTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param date      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link ZonedDateTime} or null
	 */
	public static ZonedDateTime parseZonedDateTimeOrNull(String date, DateTimeFormatter formatter) {
		return parseDateOrNull(ZonedDateTime::parse, date, formatter);
	}

	/**
	 * Parses a string to an {@link ZonedDateTime} or throws an error.
	 * 
	 * <p>
	 * See {@link ZonedDateTime#parse(CharSequence)}
	 * 
	 * @param date the string value
	 * @return a {@link ZonedDateTime}
	 * @throws OpenemsException on error
	 */
	public static ZonedDateTime parseZonedDateTimeOrError(String date) throws OpenemsException {
		return parseZonedDateTimeOrError(date, DateTimeFormatter.ISO_ZONED_DATE_TIME);
	}

	/**
	 * Parses a string to an {@link ZonedDateTime} or throws an error.
	 * 
	 * <p>
	 * See {@link ZonedDateTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param date      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link ZonedDateTime}
	 * @throws OpenemsException on error
	 */
	public static ZonedDateTime parseZonedDateTimeOrError(String date, DateTimeFormatter formatter)
			throws OpenemsException {
		return parseDateOrError(ZonedDateTime.class, ZonedDateTime::parse, date, formatter);
	}

	/**
	 * Parses a string to an {@link LocalDate} or returns null.
	 * 
	 * <p>
	 * See {@link LocalDate#parse(CharSequence)}
	 * 
	 * @param date the string value
	 * @return a {@link LocalDate} or null
	 */
	public static LocalDate parseLocalDateOrNull(String date) {
		return parseLocalDateOrNull(date, DateTimeFormatter.ISO_LOCAL_DATE);
	}

	/**
	 * Parses a string to an {@link LocalDate} or returns null.
	 * 
	 * <p>
	 * See {@link LocalDate#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param date      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalDate} or null
	 */
	public static LocalDate parseLocalDateOrNull(String date, DateTimeFormatter formatter) {
		return parseDateOrNull(LocalDate::parse, date, formatter);
	}

	/**
	 * Parses a string to an {@link LocalDate} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalDate#parse(CharSequence)}
	 * 
	 * @param date the string value
	 * @return a {@link LocalDate}
	 * @throws OpenemsException on error
	 */
	public static LocalDate parseLocalDateOrError(String date) throws OpenemsException {
		return parseLocalDateOrError(date, DateTimeFormatter.ISO_LOCAL_DATE);
	}

	/**
	 * Parses a string to an {@link LocalDate} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalDate#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param date      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalDate}
	 * @throws OpenemsException on error
	 */
	public static LocalDate parseLocalDateOrError(String date, DateTimeFormatter formatter) throws OpenemsException {
		return parseDateOrError(LocalDate.class, LocalDate::parse, date, formatter);
	}

	/**
	 * Parses a string to an {@link LocalDateTime} or returns null.
	 * 
	 * <p>
	 * See {@link LocalDateTime#parse(CharSequence)}
	 * 
	 * @param dateTime date the string value
	 * @return a {@link LocalDateTime} or null
	 */
	public static LocalDateTime parseLocalDateTimeOrNull(String dateTime) {
		return parseDateOrNull(LocalDateTime::parse, dateTime, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
	}

	/**
	 * Parses a string to an {@link LocalDateTime} or returns null.
	 * 
	 * <p>
	 * See {@link LocalDateTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param dateTime  date the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalDateTime} or null
	 */
	public static LocalDateTime parseLocalDateTimeOrNull(String dateTime, DateTimeFormatter formatter) {
		return parseDateOrNull(LocalDateTime::parse, dateTime, formatter);
	}

	/**
	 * Parses a string to an {@link LocalDateTime} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalDateTime#parse(CharSequence)}
	 * 
	 * @param dateTime date the string value
	 * @return a {@link LocalDateTime}
	 * @throws OpenemsException on error
	 */
	public static LocalDateTime parseLocalDateTimeOrError(String dateTime) throws OpenemsException {
		return parseDateOrError(LocalDateTime.class, LocalDateTime::parse, dateTime,
				DateTimeFormatter.ISO_LOCAL_DATE_TIME);
	}

	/**
	 * Parses a string to an {@link LocalDateTime} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalDateTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param dateTime  date the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalDateTime}
	 * @throws OpenemsException on error
	 */
	public static LocalDateTime parseLocalDateTimeOrError(String dateTime, DateTimeFormatter formatter)
			throws OpenemsException {
		return parseDateOrError(LocalDateTime.class, LocalDateTime::parse, dateTime, formatter);
	}

	/**
	 * Parses a string to an {@link LocalTime} or returns null.
	 * 
	 * <p>
	 * See {@link LocalTime#parse(CharSequence)}
	 * 
	 * @param time the string value
	 * @return a {@link LocalTime} or null
	 */
	public static LocalTime parseLocalTimeOrNull(String time) {
		return parseLocalTimeOrNull(time, DateTimeFormatter.ISO_LOCAL_TIME);
	}

	/**
	 * Parses a string to an {@link LocalTime} or returns null.
	 * 
	 * <p>
	 * See {@link LocalTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param time      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalTime} or null
	 */
	public static LocalTime parseLocalTimeOrNull(String time, DateTimeFormatter formatter) {
		return parseDateOrNull(LocalTime::parse, time, formatter);
	}

	/**
	 * Parses a string to an {@link LocalTime} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalTime#parse(CharSequence)}
	 * 
	 * @param time the string value
	 * @return a {@link LocalTime}
	 * @throws OpenemsException on error
	 */
	public static LocalTime parseLocalTimeOrError(String time) throws OpenemsException {
		return parseLocalTimeOrError(time, DateTimeFormatter.ISO_LOCAL_TIME);
	}

	/**
	 * Parses a string to an {@link LocalTime} or throws an error.
	 * 
	 * <p>
	 * See {@link LocalTime#parse(CharSequence, DateTimeFormatter)}
	 * 
	 * @param time      the string value
	 * @param formatter the formatter to use, not null
	 * @return a {@link LocalTime}
	 * @throws OpenemsException on error
	 */
	public static LocalTime parseLocalTimeOrError(String time, DateTimeFormatter formatter) throws OpenemsException {
		return parseDateOrError(LocalTime.class, LocalTime::parse, time, formatter);
	}

	/**
	 * Safely finds the min value of all values.
	 *
	 * @param values the {@link ZonedDateTime} values
	 * @return the min value; or null if all values are null
	 */
	public static ZonedDateTime min(ZonedDateTime... values) {
		ZonedDateTime result = null;
		for (var value : values) {
			if (result != null && value != null) {
				if (value.isBefore(result)) {
					result = value;
				}
			} else if (value != null) {
				result = value;
			}
		}
		return result;
	}

	/**
	 * Safely finds the min value of all values.
	 *
	 * @param values the {@link Instant} values
	 * @return the min value; or null if all values are null
	 */
	public static Instant min(Instant... values) {
		Instant result = null;
		for (var value : values) {
			if (result != null && value != null) {
				if (value.isBefore(result)) {
					result = value;
				}
			} else if (value != null) {
				result = value;
			}
		}
		return result;
	}

	/**
	 * Safely finds the max value of all values.
	 *
	 * @param values the {@link Instant} values
	 * @return the max value; or null if all values are null
	 */
	public static Instant max(Instant... values) {
		return Stream.of(values) //
				.filter(Objects::nonNull) //
				.max(Comparator.naturalOrder()) //
				.orElse(null);
	}

	/**
	 * Calculates the duration from the current time until the next quarter hour.
	 *
	 * @param clock the Clock to use for the current time
	 * @return a Duration representing the time until the next quarter hour
	 */
	public static Duration durationUntilNextQuarter(Clock clock) {
		var now = ZonedDateTime.now(clock);
		var nextQuarter = roundDownToQuarter(now).plusMinutes(15);
		return Duration.between(now, nextQuarter);
	}

	// TODO: Unit-Tests
	/**
	 * Returns the index of the quarter-hour slot in which the given
	 * {@link LocalTime} falls within a day.
	 *
	 * @param time the {@link LocalTime} to convert
	 * @return the quarter-hour index (0-95)
	 */
	public static int toQuarterIndex(LocalTime time) {
		return time.getHour() * 4 + Math.floorDiv(time.getMinute(), 15);
	}

	/**
	 * Determines the ordinal position (1-based) of the given date's weekday within
	 * its month.
	 * 
	 * <p>
	 * For example:
	 * <ul>
	 * <li>If the date is the first Monday of the month, the method returns 1.</li>
	 * <li>If the date is the third Friday of the month, the method returns 3.</li>
	 * </ul>
	 * 
	 * <p>
	 * The calculation is based on the number of full weeks between the first
	 * occurrence of the same weekday in the month and the given date.
	 *
	 * @param date the {@link ZonedDateTime} whose weekday position in the month is
	 *             to be determined; must not be {@code null}
	 * @return an integer representing the nth occurrence of the date's weekday in
	 *         its month (starting at 1 for the first occurrence)
	 */
	public static int nthWeekdayOfMonth(ZonedDateTime date) {
		var dow = date.getDayOfWeek();
		var firstDowInMonth = date.with(TemporalAdjusters.firstInMonth(dow));
		long weeksBetween = ChronoUnit.WEEKS.between(firstDowInMonth, date);
		return (int) weeksBetween + 1;
	}

	/**
	 * Checks if the given Time is after or equals the other time.
	 * 
	 * @param valueThatShouldBeAfter Value that must be greater or equals
	 * @param valueToCheckAgainst    Value to check against
	 * @return Check result
	 */
	public static boolean isAfterOrEquals(Instant valueThatShouldBeAfter, Instant valueToCheckAgainst) {
		return !valueThatShouldBeAfter.isBefore(valueToCheckAgainst);
	}

	/**
	 * Checks if the given Time is before or equals the other time.
	 *
	 * @param valueThatShouldBeBefore Value that must be lower or equals
	 * @param valueToCheckAgainst     Value to check against
	 * @return Check result
	 */
	public static boolean isBeforeOrEquals(Instant valueThatShouldBeBefore, Instant valueToCheckAgainst) {
		return !valueThatShouldBeBefore.isAfter(valueToCheckAgainst);
	}

	private static final <T> T parseDateOrNull(//
			BiFunction<String, DateTimeFormatter, T> parser, //
			String value, //
			DateTimeFormatter formatter //
	) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return parser.apply(value, formatter);
		} catch (DateTimeParseException e) {
			// unable to parse date
		} catch (RuntimeException e) {
			// unexpected error
			e.printStackTrace();
		}
		return null;
	}

	private static final <T> T parseDateOrError(//
			Class<?> clazz, //
			BiFunction<String, DateTimeFormatter, T> parser, //
			String value, //
			DateTimeFormatter formatter //
	) throws OpenemsException {
		if (value == null) {
			throw new OpenemsException(clazz.getSimpleName() + " is null");
		}
		if (value.isBlank()) {
			throw new OpenemsException(clazz.getSimpleName() + " is blank");
		}
		try {
			return parser.apply(value, formatter);
		} catch (DateTimeParseException e) {
			// unable to parse date
			throw new OpenemsException(
					"Unable to parse " + clazz.getSimpleName() + " [" + value + "] " + e.getMessage());
		} catch (RuntimeException e) {
			// unexpected error
			throw new OpenemsException("Unexpected error while trying to parse " + clazz.getSimpleName() //
					+ " [" + value + "] " + e.getMessage());
		}
	}
}
