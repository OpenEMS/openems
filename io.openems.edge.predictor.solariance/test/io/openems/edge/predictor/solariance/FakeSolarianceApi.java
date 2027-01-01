package io.openems.edge.predictor.solariance;

import static io.openems.common.utils.JsonUtils.buildJsonArray;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import io.openems.common.bridge.http.api.BridgeHttp.Endpoint;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyEndpointFetcher;
import io.openems.common.types.HttpStatus;

/**
 * Answers the requests of the Predictor like the Solariance API would, and
 * records them.
 */
class FakeSolarianceApi {

	private static final String ANY_SYSTEM = "*";

	/** Answer that simulates an API that cannot be reached. */
	static final HttpResponse<String> UNREACHABLE = new HttpResponse<>(HttpStatus.SERVICE_UNAVAILABLE, "unreachable");

	static final String UPLOAD_STORED = """
			{"code": 200, "message": "OK", "data": {
			  "totals": {"systems": 1, "values": 8, "stored": 8, "replaced": 0, "rejected": 0},
			  "systems": [{"system_id": "PVa", "status": "stored", "stored": 8, "kept": 0}]}}""";

	final List<Endpoint> forecastRequests = new ArrayList<>();
	final List<Endpoint> uploadRequests = new ArrayList<>();

	private final Map<String, Deque<HttpResponse<String>>> forecastAnswers = new HashMap<>();
	private HttpResponse<String> uploadAnswer = HttpResponse.ok(UPLOAD_STORED);

	FakeSolarianceApi(DummyEndpointFetcher fetcher) {
		fetcher.addEndpointHandler(this::handle);
	}

	/**
	 * Sets the answers to the next forecast requests, in order; the last one is
	 * repeated.
	 *
	 * @param answers the answers
	 * @return this
	 */
	@SafeVarargs
	final FakeSolarianceApi answerForecast(HttpResponse<String>... answers) {
		return this.answerForecast(ANY_SYSTEM, answers);
	}

	/**
	 * Sets the answers to the next forecast requests of one system, in order; the
	 * last one is repeated.
	 *
	 * @param systemId the system ID
	 * @param answers  the answers
	 * @return this
	 */
	@SafeVarargs
	final FakeSolarianceApi answerForecast(String systemId, HttpResponse<String>... answers) {
		this.forecastAnswers.put(systemId, new ArrayDeque<>(List.of(answers)));
		return this;
	}

	FakeSolarianceApi answerUpload(HttpResponse<String> answer) {
		this.uploadAnswer = answer;
		return this;
	}

	private HttpResponse<String> handle(Endpoint endpoint) throws HttpError {
		final HttpResponse<String> answer;
		if (endpoint.url().contains("/forecast/power")) {
			this.forecastRequests.add(endpoint);
			final var systemId = endpoint.url().substring(endpoint.url().indexOf("system_id=") + "system_id=".length());
			final var answers = this.forecastAnswers.getOrDefault(systemId, this.forecastAnswers.get(ANY_SYSTEM));
			answer = answers == null ? null : answers.size() > 1 ? answers.poll() : answers.peek();
		} else if (endpoint.url().endsWith("/measured/production/upload")) {
			this.uploadRequests.add(endpoint);
			answer = this.uploadAnswer;
		} else {
			return null;
		}
		if (answer == null || answer == UNREACHABLE) {
			throw new HttpError.UnknownError(new IOException("Connection refused"));
		}
		return answer;
	}

	/**
	 * Builds a 200 answer of {@code GET forecast/power}.
	 *
	 * @param days the days, each a list of rows
	 * @return the answer
	 */
	@SafeVarargs
	static HttpResponse<String> forecast(List<Row>... days) {
		final var forecast = buildJsonArray();
		for (var day : days) {
			final var rows = buildJsonArray();
			for (var row : day) {
				rows.add(buildJsonObject() //
						.addProperty("local_time", row.utcTime()) //
						.addProperty("utc_time", row.utcTime()) //
						.addProperty("step", row.step()) //
						.addProperty("ac_output_of_system", row.watts()) //
						.build());
			}
			forecast.add(rows.build());
		}
		return HttpResponse.ok(buildJsonObject() //
				.addProperty("code", 200) //
				.addProperty("message", "OK") //
				.add("data", buildJsonObject() //
						.addProperty("system_id", "PVa") //
						.addProperty("time_zone", "Europe/Berlin") //
						.add("forecast", forecast.build()) //
						.build()) //
				.build() //
				.toString());
	}

	/**
	 * Builds an error answer with an envelope.
	 *
	 * @param status the {@link HttpStatus}
	 * @param data   the {@code data} object as JSON
	 * @return the answer
	 */
	static HttpResponse<String> error(HttpStatus status, String data) {
		return new HttpResponse<>(status, "{\"code\": " + status.code() + ", \"message\": \"" + status.description()
				+ "\", \"data\": " + data + "}");
	}

	/**
	 * Builds a 204 answer.
	 *
	 * @param retryAfterSeconds the {@code Retry-After} header
	 * @return the answer
	 */
	static HttpResponse<String> noForecastYet(int retryAfterSeconds) {
		return new HttpResponse<>(HttpStatus.NO_CONTENT, Map.of("retry-after",
				List.of(String.valueOf(retryAfterSeconds)), "X-Solariance-Forecast-Status", List.of("queued")), "");
	}

	/**
	 * Builds rows of the same step.
	 *
	 * @param start the {@code utc_time} of the first row, naive UTC
	 * @param step  the step in minutes
	 * @param count the number of rows
	 * @param watts the mean power of the n-th row
	 * @return the rows
	 */
	static List<Row> rows(String start, int step, int count, IntFunction<Double> watts) {
		final var first = Instant.parse(start + "Z");
		final var result = new ArrayList<Row>(count);
		for (var i = 0; i < count; i++) {
			final var utcTime = first.plus(Duration.ofMinutes((long) step * i)).toString().replace("Z", "");
			result.add(new Row(utcTime, step, watts.apply(i)));
		}
		return result;
	}

	record Row(String utcTime, int step, Double watts) {
	}
}
