package io.openems.edge.predictor.solariance;

import static io.openems.common.utils.JsonUtils.getAsOptionalDouble;
import static io.openems.common.utils.JsonUtils.getAsOptionalInt;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonArray;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonObject;
import static io.openems.common.utils.JsonUtils.getAsOptionalString;
import static io.openems.common.utils.JsonUtils.parseToJsonObject;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.TreeMap;

import com.google.common.collect.ImmutableSortedMap;
import com.google.gson.JsonElement;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;

/**
 * Parses the answer of {@code GET forecast/power} into watts per quarter hour.
 *
 * <p>
 * {@code data.forecast} is a list of days, each a list of rows. A row is
 * labelled with the START of its interval ({@code utc_time}, UTC), lasts
 * {@code step} minutes (15 on days 0 and 1, 60 or 180 on later days) and
 * carries the mean AC power over the interval in W
 * ({@code ac_output_of_system}). A coarse row is split into quarters of the
 * same mean power, so each value maps one to one onto a quarter of a
 * {@link io.openems.edge.predictor.api.prediction.Prediction}.
 */
final class ForecastParser {

	static final int MINUTES_PER_QUARTER = 15;

	private ForecastParser() {
	}

	/**
	 * Parses the body of a {@code GET forecast/power} answer.
	 *
	 * @param body the body
	 * @return the forecast in W per quarter hour, keyed by the start of the quarter
	 * @throws OpenemsNamedException if the body is not a forecast
	 */
	static ImmutableSortedMap<Instant, Integer> parse(String body) throws OpenemsNamedException {
		if (body == null || body.isBlank()) {
			throw new OpenemsException("Forecast answer is empty");
		}
		final var days = getAsOptionalJsonObject(parseToJsonObject(body), "data") //
				.flatMap(data -> getAsOptionalJsonArray(data, "forecast")) //
				.orElseThrow(() -> new OpenemsException("Forecast answer has no 'data.forecast' list"));
		final var result = new TreeMap<Instant, Integer>();
		for (var day : days) {
			if (!day.isJsonArray()) {
				continue;
			}
			for (var row : day.getAsJsonArray()) {
				addRow(result, row);
			}
		}
		return ImmutableSortedMap.copyOfSorted(result);
	}

	private static void addRow(TreeMap<Instant, Integer> result, JsonElement row) {
		final var start = getAsOptionalString(row, "utc_time").map(ForecastParser::parseUtc).orElse(null);
		final var step = getAsOptionalInt(row, "step").orElse(MINUTES_PER_QUARTER);
		final var watts = getAsOptionalDouble(row, "ac_output_of_system").orElse(null);
		if (start == null || watts == null || !Double.isFinite(watts) //
				|| step <= 0 || step % MINUTES_PER_QUARTER != 0 || !isQuarterStart(start)) {
			return;
		}
		// Negative means are standby consumption: no production
		final var value = (int) Math.round(Math.max(0., watts));
		for (var i = 0; i < step / MINUTES_PER_QUARTER; i++) {
			result.putIfAbsent(start.plus(Duration.ofMinutes((long) MINUTES_PER_QUARTER * i)), value);
		}
	}

	/**
	 * Parses a {@code utc_time}: naive UTC ("2026-12-02T10:15:00"), or with an
	 * offset or "Z".
	 *
	 * @param text the text
	 * @return the {@link Instant}; null if unreadable
	 */
	private static Instant parseUtc(String text) {
		try {
			return OffsetDateTime.parse(text).toInstant();
		} catch (DateTimeParseException e) {
			// no offset: naive UTC
		}
		try {
			return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	private static boolean isQuarterStart(Instant time) {
		return time.getEpochSecond() % (MINUTES_PER_QUARTER * 60) == 0 && time.getNano() == 0;
	}
}
