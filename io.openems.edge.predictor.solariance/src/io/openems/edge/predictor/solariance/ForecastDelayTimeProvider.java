package io.openems.edge.predictor.solariance;

import static java.time.temporal.ChronoUnit.SECONDS;

import java.time.Duration;

import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.time.DelayTimeProvider;
import io.openems.common.bridge.http.time.DelayTimeProviderChain;
import io.openems.common.types.HttpStatus;

/**
 * When to ask for the forecast of a system again.
 *
 * <p>
 * Every 30 minutes plus up to 5 minutes of jitter: two calls an hour per system
 * against the account's shared hourly budget. A 204 and a 429 are asked again
 * when the API says so, a refusal of the token or the system once an hour.
 */
class ForecastDelayTimeProvider implements DelayTimeProvider<HttpResponse<String>> {

	static final Duration POLL_INTERVAL = Duration.ofMinutes(30);
	static final int POLL_JITTER_SECONDS = 300;
	static final Duration ERROR_RETRY = Duration.ofMinutes(10);
	static final Duration REFUSED_RETRY = Duration.ofHours(1);
	static final Duration NO_FORECAST_RETRY = Duration.ofMinutes(15);
	static final Duration RATE_LIMIT_RETRY = Duration.ofMinutes(30);
	static final Duration MIN_RETRY = Duration.ofMinutes(1);
	static final Duration MAX_RATE_LIMIT_RETRY = Duration.ofHours(1);
	static final int RETRY_JITTER_SECONDS = 60;

	@Override
	public Delay onFirstRunDelay() {
		return Delay.immediate();
	}

	@Override
	public Delay onErrorRunDelay(HttpError error) {
		final var statusCode = SolarianceApi.statusCode(error);
		if (statusCode == HttpStatus.UNAUTHORIZED.code() || statusCode == HttpStatus.FORBIDDEN.code()) {
			return jittered(REFUSED_RETRY, RETRY_JITTER_SECONDS);
		}
		if (statusCode == HttpStatus.TOO_MANY_REQUESTS.code()) {
			final var retryAfter = SolarianceApi.retryAfterFromBody(SolarianceApi.errorBody(error)) //
					.orElse(RATE_LIMIT_RETRY);
			return jittered(clamp(retryAfter, MIN_RETRY, MAX_RATE_LIMIT_RETRY), RETRY_JITTER_SECONDS);
		}
		return jittered(ERROR_RETRY, RETRY_JITTER_SECONDS);
	}

	@Override
	public Delay onSuccessRunDelay(HttpResponse<String> result) {
		if (result == null) {
			// The answer could not be handled
			return jittered(ERROR_RETRY, RETRY_JITTER_SECONDS);
		}
		if (result.status().code() == HttpStatus.NO_CONTENT.code()) {
			final var retryAfter = SolarianceApi.retryAfter(result).orElse(NO_FORECAST_RETRY);
			return jittered(clamp(retryAfter, MIN_RETRY, POLL_INTERVAL), RETRY_JITTER_SECONDS);
		}
		return jittered(POLL_INTERVAL, POLL_JITTER_SECONDS);
	}

	private static Delay jittered(Duration base, int jitterSeconds) {
		return DelayTimeProviderChain.fixedDelay(base) //
				.plusRandomDelay(jitterSeconds, SECONDS) //
				.getDelay();
	}

	private static Duration clamp(Duration value, Duration min, Duration max) {
		if (value.compareTo(min) < 0) {
			return min;
		}
		if (value.compareTo(max) > 0) {
			return max;
		}
		return value;
	}
}
