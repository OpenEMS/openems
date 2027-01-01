package io.openems.edge.timeofusetariff.octopus.dynamic.gridbuy;

import static io.openems.common.utils.DateUtils.parseZonedDateTimeOrError;
import static io.openems.common.utils.DateUtils.roundDownToQuarter;
import static io.openems.common.utils.JsonUtils.getAsDouble;
import static io.openems.common.utils.JsonUtils.getAsJsonObject;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonArray;
import static io.openems.common.utils.JsonUtils.getAsOptionalJsonObject;
import static io.openems.common.utils.JsonUtils.getAsOptionalString;
import static io.openems.common.utils.JsonUtils.getAsString;
import static io.openems.common.utils.JsonUtils.parseToJsonObject;
import static java.time.temporal.ChronoUnit.SECONDS;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.google.common.collect.ImmutableSortedMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.time.DelayTimeProvider;
import io.openems.common.bridge.http.time.DelayTimeProviderChain;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.types.HttpStatus;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.timeofusetariff.api.TimeOfUsePrices;

final class Utils {

	private static final String TOKEN_MUTATION = """
			mutation Authentication($email: String!, $password: String!) {
				obtainKrakenToken(input: {email: $email, password: $password}) { token }
			}""";

	private static final String PRICE_QUERY = """
			query Prices($accountNumber: String!) {
				account(accountNumber: $accountNumber) {
					properties { electricityMalos { agreements {
						unitRateForecast { validFrom validTo unitRateInformation {
							... on TimeOfUseProductUnitRateInformation { rates { latestGrossUnitRateCentsPerKwh } }
						} }
					} } }
				}
			}""";

	private static final int CONNECT_TIMEOUT_MS = 10_000;
	private static final int READ_TIMEOUT_MS = 20_000;
	private static final int QUARTER_SECONDS = 900;
	private static final int MIN_REFRESH_MINUTES = 15;

	private static final String TOO_MANY_REQUESTS = "KT-CT-1199";
	private static final String TOKEN_EXPIRED = "KT-CT-1124";
	private static final Set<String> AUTHENTICATION_ERRORS = Set.of("AUTHORIZATION", "AUTHENTICATION");

	private Utils() {
	}

	enum UpdateResult {
		SUCCESS, RATE_LIMITED, AUTHENTICATION_FAILED, FAILED;
	}

	static final class KrakenApiException extends Exception {

		private static final long serialVersionUID = 1L;

		private final UpdateResult result;

		KrakenApiException(UpdateResult result) {
			super("Kraken API returned GraphQL errors: " + result);
			this.result = result;
		}

		UpdateResult getResult() {
			return this.result;
		}
	}

	static class OctopusDelayTimeProvider implements DelayTimeProvider<UpdateResult> {

		private final Duration refreshInterval;

		OctopusDelayTimeProvider(int refreshMinutes) {
			this.refreshInterval = Duration.ofMinutes(Math.max(MIN_REFRESH_MINUTES, refreshMinutes));
		}

		@Override
		public Delay onFirstRunDelay() {
			return Delay.immediate();
		}

		@Override
		public Delay onErrorRunDelay(HttpError error) {
			return this.onSuccessRunDelay(classify(error));
		}

		@Override
		public Delay onSuccessRunDelay(UpdateResult result) {
			final var delay = switch (result) {
			case SUCCESS -> this.refreshInterval;
			case RATE_LIMITED -> Duration.ofHours(1);
			case AUTHENTICATION_FAILED -> Duration.ofHours(12);
			case FAILED -> Duration.ofMinutes(5);
			};
			return DelayTimeProviderChain.fixedDelay(delay) //
					.plusRandomDelay(60, SECONDS) //
					.getDelay();
		}
	}

	static UpdateResult classify(Throwable error) {
		// Errors of the token request are wrapped
		for (var t = error; t != null; t = t.getCause()) {
			if (t instanceof KrakenApiException e) {
				return e.getResult();
			}
		}
		final var code = getHttpStatusCode(error);
		if (code == HttpStatus.TOO_MANY_REQUESTS.code()) {
			return UpdateResult.RATE_LIMITED;
		}
		if (code == HttpStatus.UNAUTHORIZED.code() || code == HttpStatus.FORBIDDEN.code()) {
			return UpdateResult.AUTHENTICATION_FAILED;
		}
		return UpdateResult.FAILED;
	}

	static int getHttpStatusCode(Throwable error) {
		for (var t = error; t != null; t = t.getCause()) {
			if (t instanceof HttpError.ResponseError re) {
				return re.status.code();
			}
		}
		return -1;
	}

	static BridgeHttp.Endpoint createTokenEndpoint(Country country, String email, String password) {
		return createGraphQlEndpoint(country, TOKEN_MUTATION, JsonUtils.buildJsonObject() //
				.addProperty("email", email) //
				.addProperty("password", password) //
				.build());
	}

	static BridgeHttp.Endpoint createPriceEndpoint(Country country, String accountNumber) {
		return createGraphQlEndpoint(country, PRICE_QUERY, JsonUtils.buildJsonObject() //
				.addProperty("accountNumber", accountNumber) //
				.build());
	}

	private static BridgeHttp.Endpoint createGraphQlEndpoint(Country country, String query, JsonObject variables) {
		return BridgeHttp.create(country.getApiUrl()) //
				.setConnectTimeout(CONNECT_TIMEOUT_MS) //
				.setReadTimeout(READ_TIMEOUT_MS) //
				.setBodyJson(JsonUtils.buildJsonObject() //
						.addProperty("query", query) //
						.add("variables", variables) //
						.build()) //
				.build();
	}

	// Kraken reports errors in the body of an HTTP 200 response
	private static Optional<UpdateResult> classifyGraphQlErrors(JsonObject json) {
		var result = Optional.<UpdateResult>empty();
		for (var error : array(json, "errors")) {
			final var extensions = getAsOptionalJsonObject(error, "extensions").orElseGet(JsonObject::new);
			final var code = string(extensions, "errorCode");
			if (code.equals(TOO_MANY_REQUESTS)) {
				return Optional.of(UpdateResult.RATE_LIMITED);
			}
			if (code.equals(TOKEN_EXPIRED) //
					|| AUTHENTICATION_ERRORS.contains(string(extensions, "errorType")) //
					|| AUTHENTICATION_ERRORS.contains(string(extensions, "errorClass"))) {
				return Optional.of(UpdateResult.AUTHENTICATION_FAILED);
			}
			result = Optional.of(UpdateResult.FAILED);
		}
		return result;
	}

	static boolean hasGraphQlAuthorizationError(String response) {
		try {
			return classifyGraphQlErrors(parseToJsonObject(response)) //
					.filter(UpdateResult.AUTHENTICATION_FAILED::equals) //
					.isPresent();
		} catch (OpenemsNamedException e) {
			return false;
		}
	}

	static String parseToken(String response) throws KrakenApiException, OpenemsNamedException {
		final var json = parseToJsonObject(response);
		final var error = classifyGraphQlErrors(json);
		if (error.isPresent()) {
			// Any other login error is treated as wrong credentials
			throw new KrakenApiException(error.get() == UpdateResult.RATE_LIMITED //
					? UpdateResult.RATE_LIMITED //
					: UpdateResult.AUTHENTICATION_FAILED);
		}
		return getAsString(getAsJsonObject(getAsJsonObject(json, "data"), "obtainKrakenToken"), "token");
	}

	/**
	 * Parses the price forecast. If the account has several agreements, e.g. around
	 * a contract change, the active one is used and continued by the following ones.
	 *
	 * @param response the response body
	 * @param now      the current time
	 * @return the prices from the current quarter up to the first gap
	 * @throws KrakenApiException    on GraphQL errors
	 * @throws OpenemsNamedException if there is no price for the current quarter
	 */
	static TimeOfUsePrices parsePrices(String response, Instant now) throws KrakenApiException, OpenemsNamedException {
		final var json = parseToJsonObject(response);
		final var error = classifyGraphQlErrors(json);
		if (error.isPresent()) {
			throw new KrakenApiException(error.get());
		}

		final var forecasts = new ArrayList<TreeMap<Instant, Double>>();
		for (var property : array(getAsJsonObject(getAsJsonObject(json, "data"), "account"), "properties")) {
			for (var malo : array(property, "electricityMalos")) {
				for (var agreement : array(malo, "agreements")) {
					final var forecast = parseForecast(array(agreement, "unitRateForecast"));
					if (!forecast.isEmpty()) {
						forecasts.add(forecast);
					}
				}
			}
		}
		forecasts.sort(Comparator.comparing(TreeMap::firstKey));

		final var currentQuarter = roundDownToQuarter(now);
		var prices = new TreeMap<Instant, Double>();
		for (var forecast : forecasts) {
			if (forecast.containsKey(currentQuarter)) {
				prices = forecast;
			} else if (!prices.isEmpty()) {
				prices.putAll(forecast.tailMap(prices.lastKey(), false));
			}
		}

		if (prices.isEmpty()) {
			throw new OpenemsException("No price for the current quarter");
		}

		final var result = ImmutableSortedMap.<Instant, Double>naturalOrder();
		for (var t = currentQuarter; prices.containsKey(t); t = t.plusSeconds(QUARTER_SECONDS)) {
			result.put(t, prices.get(t));
		}
		return TimeOfUsePrices.from(result.build());
	}

	private static TreeMap<Instant, Double> parseForecast(JsonArray forecast) {
		final var result = new TreeMap<Instant, Double>();
		for (var slot : forecast) {
			try {
				final var start = parseZonedDateTimeOrError(getAsString(slot, "validFrom")).toInstant();
				final var end = parseZonedDateTimeOrError(getAsString(slot, "validTo")).toInstant();
				final var rates = array(getAsJsonObject(slot, "unitRateInformation"), "rates");
				if (rates.size() != 1) {
					continue; // no or ambiguous price
				}
				// ct/kWh -> EUR/MWh
				final var price = getAsDouble(rates.get(0), "latestGrossUnitRateCentsPerKwh") * 10;
				for (var t = start; t.isBefore(end); t = t.plusSeconds(QUARTER_SECONDS)) {
					result.put(t, price);
				}
			} catch (OpenemsNamedException e) {
				// skip invalid slot
			}
		}
		return result;
	}

	private static String string(JsonObject json, String member) {
		return getAsOptionalString(json, member).orElse("");
	}

	private static JsonArray array(JsonElement element, String member) {
		return getAsOptionalJsonArray(element, member).orElseGet(JsonArray::new);
	}
}
