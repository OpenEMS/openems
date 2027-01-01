package io.openems.edge.predictor.solariance;

import java.time.Duration;
import java.time.Instant;

import com.google.common.collect.ImmutableSortedMap;

/**
 * What is known about the forecast of one Solariance system.
 *
 * @param quarters  the last forecast received, in W per quarter hour, keyed by
 *                  the start of the quarter
 * @param fetchedAt when {@code quarters} was received; null if never
 * @param status    the outcome of the last request
 * @param reason    the reason Solariance gave for a refusal; null otherwise
 */
record SystemForecast(ImmutableSortedMap<Instant, Integer> quarters, Instant fetchedAt, Status status, String reason) {

	enum Status {
		/** No answer received yet. */
		PENDING,
		/** HTTP 200: a forecast was received. */
		OK,
		/** HTTP 204: Solariance has no forecast for this system yet. */
		NO_FORECAST_YET,
		/** HTTP 401: the access token was refused. */
		AUTHENTICATION_FAILED,
		/** HTTP 403: the account or its plan refuses the forecast. */
		REFUSED,
		/** HTTP 429: the account's hourly request limit is reached. */
		RATE_LIMITED,
		/** Server error, no connection or an unreadable answer. */
		SERVER_ERROR;
	}

	static final SystemForecast PENDING = new SystemForecast(ImmutableSortedMap.of(), null, Status.PENDING, null);

	/**
	 * Creates a {@link SystemForecast} for a forecast received now.
	 *
	 * @param quarters the forecast in W per quarter hour
	 * @param now      the current time
	 * @return the {@link SystemForecast}
	 */
	static SystemForecast received(ImmutableSortedMap<Instant, Integer> quarters, Instant now) {
		return new SystemForecast(quarters, now, Status.OK, null);
	}

	/**
	 * Creates a {@link SystemForecast} for a system without a forecast (HTTP 204).
	 *
	 * @param now the current time
	 * @return the {@link SystemForecast}
	 */
	static SystemForecast noForecastYet(Instant now) {
		return new SystemForecast(ImmutableSortedMap.of(), now, Status.NO_FORECAST_YET, null);
	}

	/**
	 * Keeps the last forecast received, with a new status.
	 *
	 * @param status the outcome of the last request
	 * @param reason the reason of a refusal; null otherwise
	 * @return the {@link SystemForecast}
	 */
	SystemForecast withStatus(Status status, String reason) {
		return new SystemForecast(this.quarters, this.fetchedAt, status, reason);
	}

	/**
	 * Can the last forecast received be used? Not after a refusal of the token or
	 * the system, not while Solariance has no forecast, and not once it is older
	 * than {@code maxAge}. A rate limit or a server error keeps it usable until
	 * then.
	 *
	 * @param now    the current time
	 * @param maxAge the maximum age of a usable forecast
	 * @return true if usable
	 */
	boolean isUsable(Instant now, Duration maxAge) {
		return switch (this.status) {
		case OK, RATE_LIMITED, SERVER_ERROR -> this.fetchedAt != null //
				&& !this.fetchedAt.isBefore(now.minus(maxAge));
		case PENDING, NO_FORECAST_YET, AUTHENTICATION_FAILED, REFUSED -> false;
		};
	}
}
