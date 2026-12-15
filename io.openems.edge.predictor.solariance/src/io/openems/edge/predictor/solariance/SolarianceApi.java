package io.openems.edge.predictor.solariance;

import static io.openems.common.utils.JsonUtils.buildJsonArray;
import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static io.openems.common.utils.JsonUtils.getAsOptionalInt;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonArray;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonObject;
import static io.openems.common.utils.JsonUtils.getAsOptionalString;
import static io.openems.common.utils.JsonUtils.parseToJsonObject;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.net.URLEncoder;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.SortedMap;

import com.google.gson.JsonObject;

import io.openems.common.OpenemsConstants;
import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.BridgeHttp.Endpoint;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;

/**
 * The parts of the Solariance REST API this Predictor uses.
 *
 * <p>
 * Every answer is an envelope {@code {"code", "message", "data"}}. See
 * https://developer.solariance.de for the full documentation.
 */
final class SolarianceApi {

	static final String DEFAULT_API_BASE = "https://api.solariance.de/v1";
	static final String MODULE_VERSION = "1.0.0";
	static final String USER_AGENT = "OpenEMS-Solariance/" + MODULE_VERSION + " OpenEMS/" + OpenemsConstants.VERSION;

	/** The HTTP status code used when the API could not be reached at all. */
	static final int NO_HTTP_STATUS = -1;

	private static final String BEARER = "bearer ";
	private static final DateTimeFormatter UTC_WITH_OFFSET = DateTimeFormatter //
			.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx") //
			.withZone(ZoneOffset.UTC);

	private SolarianceApi() {
	}

	/**
	 * Gets the token as solariance.de issued it, without a pasted "Bearer " prefix
	 * and surrounding whitespace.
	 *
	 * @param token the configured token; may be null
	 * @return the token; empty if none is configured
	 */
	static String normaliseToken(String token) {
		if (token == null) {
			return "";
		}
		var result = token.strip();
		if (result.length() >= BEARER.length() && result.substring(0, BEARER.length()).equalsIgnoreCase(BEARER)) {
			result = result.substring(BEARER.length()).strip();
		}
		return result;
	}

	/**
	 * Gets the API base URL without a trailing slash; the default if none is
	 * configured.
	 *
	 * @param apiBase the configured API base URL; may be null
	 * @return the API base URL
	 */
	static String normaliseApiBase(String apiBase) {
		if (apiBase == null || apiBase.isBlank()) {
			return DEFAULT_API_BASE;
		}
		var result = apiBase.strip();
		while (result.endsWith("/")) {
			result = result.substring(0, result.length() - 1);
		}
		return result;
	}

	/**
	 * Builds the request for {@code GET forecast/power} of one system.
	 *
	 * @param apiBase  the API base URL
	 * @param token    the access token
	 * @param systemId the Solariance system ID
	 * @return the {@link Endpoint}
	 */
	static Endpoint forecastEndpoint(String apiBase, String token, String systemId) {
		return withHeaders(apiBase + "/forecast/power?system_id=" + URLEncoder.encode(systemId, UTF_8), token) //
				.build();
	}

	/**
	 * Builds the request for {@code POST measured/production/upload}.
	 *
	 * @param apiBase          the API base URL
	 * @param token            the access token
	 * @param systemId         the Solariance system ID
	 * @param energyPerQuarter the measured energy in Wh per quarter hour, keyed by
	 *                         the start of the quarter
	 * @return the {@link Endpoint}
	 */
	static Endpoint uploadEndpoint(String apiBase, String token, String systemId,
			SortedMap<Instant, Long> energyPerQuarter) {
		return withHeaders(apiBase + "/measured/production/upload", token) //
				.setBodyJson(uploadBody(systemId, energyPerQuarter)) //
				.build();
	}

	/**
	 * Builds the body of {@code POST measured/production/upload}: energy in Wh per
	 * quarter hour, each labelled with the START of its quarter, in UTC with an
	 * offset. The source "openems" is stored fill-only: it never replaces values
	 * the owner uploaded, so sending a quarter again is harmless.
	 *
	 * @param systemId         the Solariance system ID
	 * @param energyPerQuarter the measured energy in Wh per quarter hour
	 * @return the body
	 */
	static JsonObject uploadBody(String systemId, SortedMap<Instant, Long> energyPerQuarter) {
		final var values = buildJsonArray();
		energyPerQuarter.forEach((start, energy) -> values.add(buildJsonArray() //
				.add(UTC_WITH_OFFSET.format(start)) //
				.add(energy.longValue()) //
				.build()));
		return buildJsonObject() //
				.addProperty("quantity", "generation") //
				.addProperty("unit", "Wh") //
				.addProperty("interval_minutes", 15) //
				.addProperty("interval_label", "start") //
				.addProperty("source", "openems") //
				.add("series", buildJsonArray() //
						.add(buildJsonObject() //
								.addProperty("system_id", systemId) //
								.add("values", values.build()) //
								.build()) //
						.build()) //
				.build();
	}

	/**
	 * Gets the first value of a response header, ignoring the case of its name.
	 *
	 * @param response the {@link HttpResponse}
	 * @param name     the header name
	 * @return the value; empty if the header is missing
	 */
	static Optional<String> header(HttpResponse<?> response, String name) {
		for (var entry : response.header().entrySet()) {
			if (name.equalsIgnoreCase(entry.getKey()) && entry.getValue() != null && !entry.getValue().isEmpty()) {
				return Optional.ofNullable(entry.getValue().get(0));
			}
		}
		return Optional.empty();
	}

	/**
	 * Gets the {@code Retry-After} header of a response, in seconds.
	 *
	 * @param response the {@link HttpResponse}
	 * @return the {@link Duration}; empty if missing or not a number of seconds
	 */
	static Optional<Duration> retryAfter(HttpResponse<?> response) {
		return header(response, "Retry-After").flatMap(SolarianceApi::parseSeconds);
	}

	/**
	 * Gets {@code data.retry_after_seconds} of an error body. A 429 sends it in the
	 * body as well as in the {@code Retry-After} header, which the HTTP bridge does
	 * not pass on for errors.
	 *
	 * @param body the error body; may be null
	 * @return the {@link Duration}; empty if missing
	 */
	static Optional<Duration> retryAfterFromBody(String body) {
		return data(body) //
				.flatMap(data -> getAsOptionalInt(data, "retry_after_seconds")) //
				.filter(seconds -> seconds >= 0) //
				.map(Duration::ofSeconds);
	}

	/**
	 * Gets {@code data.reason} of a refusal, e.g. "system_locked" or "not_owner".
	 *
	 * @param body the error body; may be null
	 * @return the reason; empty if the body names none
	 */
	static Optional<String> refusedReason(String body) {
		return data(body).flatMap(data -> getAsOptionalString(data, "reason"));
	}

	/**
	 * Gets the rejection of the uploaded system from an upload answer. The answer
	 * is 200 whenever the request itself is valid; the system then carries
	 * {@code status} "stored" or "rejected".
	 *
	 * @param body the answer body; may be null
	 * @return the reason of the rejection; empty if the values were accepted
	 */
	static Optional<String> uploadRejection(String body) {
		return data(body) //
				.flatMap(data -> getAsOptionalJsonArray(data, "systems")) //
				.filter(systems -> !systems.isEmpty()) //
				.map(systems -> systems.get(0)) //
				.filter(system -> getAsOptionalString(system, "status").filter("rejected"::equals).isPresent()) //
				.map(system -> getAsOptionalString(system, "reason").orElse("rejected"));
	}

	/**
	 * Gets the HTTP status code of an {@link HttpError}.
	 *
	 * @param error the {@link HttpError}
	 * @return the status code; {@link #NO_HTTP_STATUS} if no answer was received
	 */
	static int statusCode(HttpError error) {
		return switch (error) {
		case HttpError.ResponseError re -> re.status.code();
		default -> NO_HTTP_STATUS;
		};
	}

	/**
	 * Gets the body of an {@link HttpError}.
	 *
	 * @param error the {@link HttpError}
	 * @return the body; null if no answer was received
	 */
	static String errorBody(HttpError error) {
		return switch (error) {
		case HttpError.ResponseError re -> re.body;
		default -> null;
		};
	}

	private static BridgeHttp.Endpoint.Builder withHeaders(String url, String token) {
		return BridgeHttp.create(url) //
				.setHeader("Authorization", "Bearer " + token) //
				.setHeader("Accept", "application/json") //
				.setHeader("User-Agent", USER_AGENT);
	}

	private static Optional<JsonObject> data(String body) {
		if (body == null || body.isBlank()) {
			return Optional.empty();
		}
		try {
			return getAsOptionalJsonObject(parseToJsonObject(body), "data");
		} catch (OpenemsNamedException | RuntimeException e) {
			return Optional.empty();
		}
	}

	private static Optional<Duration> parseSeconds(String value) {
		try {
			final var seconds = Long.parseLong(value.strip());
			return seconds >= 0 ? Optional.of(Duration.ofSeconds(seconds)) : Optional.empty();
		} catch (NumberFormatException e) {
			return Optional.empty();
		}
	}
}
