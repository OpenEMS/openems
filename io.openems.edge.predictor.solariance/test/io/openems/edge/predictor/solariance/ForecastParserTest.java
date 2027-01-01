package io.openems.edge.predictor.solariance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;

class ForecastParserTest {

	@Test
	void readsRowsByTheirUtcStartAndSkipsWhatItCannotPlace() throws OpenemsNamedException {
		final var result = ForecastParser.parse("""
				{"code": 200, "message": "OK", "data": {"forecast": [
				  [{"utc_time": "2026-12-02T10:00:00", "step": 15, "ac_output_of_system": 1234.4},
				   {"utc_time": "2026-12-02T10:15:00Z", "step": 15, "ac_output_of_system": 1234.6},
				   {"utc_time": "2026-12-02T11:30:00+01:00", "step": 15, "ac_output_of_system": -3.0},
				   {"utc_time": "2026-12-02T10:45:00", "ac_output_of_system": 50},
				   {"utc_time": "2026-12-02T10:45:00", "step": 15, "ac_output_of_system": 99},
				   {"utc_time": "2026-12-02T11:00:00", "step": 15, "ac_output_of_system": null},
				   {"utc_time": "2026-12-02T11:07:00", "step": 15, "ac_output_of_system": 10},
				   {"utc_time": "2026-12-02T11:15:00", "step": 20, "ac_output_of_system": 10},
				   {"utc_time": "2026-12-02T11:30:00", "step": 0, "ac_output_of_system": 10},
				   {"utc_time": "yesterday", "step": 15, "ac_output_of_system": 10},
				   {"local_time": "2026-12-02T12:45:00", "step": 15, "ac_output_of_system": 10}],
				  "not a day",
				  [{"utc_time": "2026-12-03T00:00:00", "step": 180, "ac_output_of_system": 400}]
				]}}""");

		assertEquals(Map.of(//
				Instant.parse("2026-12-02T10:00:00Z"), 1234, //
				Instant.parse("2026-12-02T10:15:00Z"), 1235, //
				Instant.parse("2026-12-02T10:30:00Z"), 0, // offset +01:00; negative is no production
				Instant.parse("2026-12-02T10:45:00Z"), 50, // without step: a quarter; the first row wins
				Instant.parse("2026-12-03T00:00:00Z"), 400, // 180 minutes: twelve quarters
				Instant.parse("2026-12-03T00:15:00Z"), 400, //
				Instant.parse("2026-12-03T00:30:00Z"), 400, //
				Instant.parse("2026-12-03T00:45:00Z"), 400, //
				Instant.parse("2026-12-03T01:00:00Z"), 400, //
				Instant.parse("2026-12-03T01:15:00Z"), 400), //
				result.headMap(Instant.parse("2026-12-03T01:30:00Z")));
		assertEquals(16, result.size());
		assertEquals(Instant.parse("2026-12-03T02:45:00Z"), result.lastKey());
	}

	@ParameterizedTest
	@ValueSource(strings = { //
			"", //
			"not json", //
			"{\"code\": 200, \"message\": \"OK\"}", //
			"{\"code\": 200, \"message\": \"OK\", \"data\": {\"system_id\": \"PVa\"}}" //
	})
	void rejectsAnAnswerWithoutForecast(String body) {
		assertThrows(OpenemsNamedException.class, () -> ForecastParser.parse(body));
	}
}
