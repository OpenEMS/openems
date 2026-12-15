package io.openems.edge.predictor.solariance;

import static io.openems.edge.predictor.api.prediction.Prediction.EMPTY_PREDICTION;
import static io.openems.edge.predictor.solariance.FakeSolarianceApi.error;
import static io.openems.edge.predictor.solariance.FakeSolarianceApi.forecast;
import static io.openems.edge.predictor.solariance.FakeSolarianceApi.noForecastYet;
import static io.openems.edge.predictor.solariance.FakeSolarianceApi.rows;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.HTTP_STATUS_CODE;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.REFUSED_REASON;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_AUTHENTICATION_FAILED;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_NO_FORECAST_YET;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_RATE_LIMITED;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_REFUSED;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_SERVER_ERROR;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.STATUS_UPLOAD_FAILED;
import static io.openems.edge.predictor.solariance.PredictorSolariance.ChannelId.THIRD_PARTY_USAGE_NOT_ACCEPTED;
import static java.time.temporal.ChronoUnit.HOURS;
import static java.time.temporal.ChronoUnit.MINUTES;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import io.openems.common.bridge.http.api.HttpMethod;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpBundle;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpFactory;
import io.openems.common.test.TimeLeapClock;
import io.openems.common.types.ChannelAddress;
import io.openems.common.types.HttpStatus;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.common.meta.ThirdPartyUsageAcceptance;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;

class PredictorSolarianceImplTest {

	private static final ChannelAddress PRODUCTION = new ChannelAddress("_sum", "ProductionActivePower");
	private static final String ENERGY = "ProductionActiveEnergy";

	private TimeLeapClock clock;
	private DummyBridgeHttpBundle http;
	private FakeSolarianceApi api;
	private DummyMeta meta;
	private PredictorSolarianceImpl sut;

	@BeforeEach
	void setUp() {
		this.clock = new TimeLeapClock(Instant.parse("2026-12-02T10:05:00Z"), ZoneOffset.UTC);
		this.http = DummyBridgeHttpBundle.of(DummyBridgeHttpFactory.dummyBridgeHttpExecutor(this.clock, true));
		this.api = new FakeSolarianceApi(this.http.fetcher());
		this.meta = new DummyMeta().withThirdPartyUsageAcceptance(ThirdPartyUsageAcceptance.ACCEPTED);
		this.sut = new PredictorSolarianceImpl();
	}

	@Test
	void slicesTheForecastFromNowAndSplitsCoarseRows() throws Exception {
		this.api.answerForecast(forecast(//
				rows("2026-12-02T00:00:00", 15, 96, i -> 1000. + i), //
				rows("2026-12-03T00:00:00", 15, 96, i -> 2000. + i), //
				rows("2026-12-04T00:00:00", 60, 24, h -> 3000. + h), //
				rows("2026-12-05T00:00:00", 180, 8, b -> 4000. + b)));
		final var test = this.activate(MyConfig.create() //
				.setId("predictor0") //
				.setAccessToken(" Bearer token-1 ") //
				.setSystemIds("PVa") //
				.setApiBase("https://api.example.test/v1/") //
				.build());
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 200) //
				.output(STATUS_AUTHENTICATION_FAILED, false) //
				.output(STATUS_REFUSED, false) //
				.output(STATUS_RATE_LIMITED, false) //
				.output(STATUS_SERVER_ERROR, false) //
				.output(STATUS_NO_FORECAST_YET, false));

		final var prediction = this.sut.getPrediction(PRODUCTION);
		final var values = prediction.asArray();
		assertEquals(Instant.parse("2026-12-02T10:00:00Z"), prediction.getFirstTime());
		assertEquals(192, values.length);
		assertEquals(1040, values[0]); // today 10:00
		assertEquals(2000, values[56]); // tomorrow 00:00
		assertEquals(3000, values[152]); // 60-minute row 00:00 is split into four quarters
		assertEquals(3000, values[155]);
		assertEquals(3001, values[156]);
		assertEquals(3009, values[191]); // 09:45 the day after tomorrow, 48 hours from now

		final var request = this.api.forecastRequests.get(0);
		assertEquals("https://api.example.test/v1/forecast/power?system_id=PVa", request.url());
		assertEquals(HttpMethod.GET, request.method());
		assertEquals("Bearer token-1", request.properties().get("Authorization"));
		assertTrue(request.properties().get("User-Agent").startsWith("OpenEMS-Solariance/1.0.0 OpenEMS/"));

		test.deactivate();
	}

	@Test
	void sumsSeveralSystemsUntilTheFirstQuarterOneOfThemLacks() throws Exception {
		this.api //
				.answerForecast("PVa", forecast(rows("2026-12-02T10:00:00", 15, 8, i -> 100. * i))) //
				.answerForecast("PVb", forecast(rows("2026-12-02T10:00:00", 15, 4, i -> 1000.)));
		this.activate(this.config("PVa", "PVb"));
		this.http.runTasksImmediately();

		assertEquals(2, this.api.forecastRequests.size());
		assertArrayEquals(new Integer[] { 1000, 1100, 1200, 1300 }, this.sut.getPrediction(PRODUCTION).asArray());
	}

	@Test
	void noForecastYetGivesAnEmptyPredictionAndAsksAgainAfterRetryAfter() throws Exception {
		this.api.answerForecast(noForecastYet(120), forecast(rows("2026-12-02T10:00:00", 15, 8, i -> 500.)));
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 204) //
				.output(STATUS_NO_FORECAST_YET, true));
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));

		this.clock.leap(110, SECONDS);
		this.http.runTasksImmediately();
		assertEquals(1, this.api.forecastRequests.size());

		this.clock.leap(70, SECONDS); // more than Retry-After plus jitter
		this.http.runTasksImmediately();
		assertEquals(2, this.api.forecastRequests.size());
		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 200) //
				.output(STATUS_NO_FORECAST_YET, false));
		assertEquals(8, this.sut.getPrediction(PRODUCTION).asArray().length);
	}

	@Test
	void refusedTokenGivesAnEmptyPredictionFromTheNextQuarter() throws Exception {
		this.api.answerForecast(forecast(rows("2026-12-02T00:00:00", 15, 192, i -> 700.)),
				error(HttpStatus.UNAUTHORIZED, "null"));
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();
		assertEquals(Integer.valueOf(700), this.sut.getPrediction(PRODUCTION).asArray()[0]);

		this.clock.leap(36, MINUTES); // next poll after 30 minutes plus jitter
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 401) //
				.output(STATUS_AUTHENTICATION_FAILED, true));
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));
	}

	@Test
	void refusalKeepsItsReasonAndIsAskedAgainAfterAnHour() throws Exception {
		this.api.answerForecast(error(HttpStatus.FORBIDDEN, """
				{"reason": "system_locked", "locked_reason": "over_cap"}"""));
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 403) //
				.output(STATUS_REFUSED, true) //
				.output(REFUSED_REASON, "system_locked"));
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));

		this.clock.leap(59, MINUTES);
		this.http.runTasksImmediately();
		assertEquals(1, this.api.forecastRequests.size());

		this.clock.leap(3, MINUTES);
		this.http.runTasksImmediately();
		assertEquals(2, this.api.forecastRequests.size());
	}

	@Test
	void rateLimitKeepsTheForecastAndWaitsAsLongAsTheApiSays() throws Exception {
		final var forecast = forecast(rows("2026-12-02T00:00:00", 15, 192, i -> 900.));
		this.api.answerForecast(forecast, error(HttpStatus.TOO_MANY_REQUESTS, """
				{"retry_after_seconds": 600, "scope": "user"}"""), forecast);
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();
		this.clock.leap(36, MINUTES);
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 429) //
				.output(STATUS_RATE_LIMITED, true));
		assertEquals(Integer.valueOf(900), this.sut.getPrediction(PRODUCTION).asArray()[0]);

		this.clock.leap(9, MINUTES);
		this.http.runTasksImmediately();
		assertEquals(2, this.api.forecastRequests.size());

		this.clock.leap(2, MINUTES);
		this.http.runTasksImmediately();
		assertEquals(3, this.api.forecastRequests.size());
		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 200) //
				.output(STATUS_RATE_LIMITED, false));
	}

	private static Stream<Arguments> unavailableAnswers() {
		return Stream.of(//
				Arguments.of(error(HttpStatus.INTERNAL_SERVER_ERROR, "null"), 500), //
				Arguments.of(FakeSolarianceApi.UNREACHABLE, -1));
	}

	@ParameterizedTest
	@MethodSource("unavailableAnswers")
	void unavailableApiKeepsTheForecastForSixHours(HttpResponse<String> answer, int expectedStatusCode)
			throws Exception {
		this.api.answerForecast(forecast(rows("2026-12-02T00:00:00", 15, 192, i -> 800.)), answer);
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();
		this.clock.leap(36, MINUTES);
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, expectedStatusCode) //
				.output(STATUS_SERVER_ERROR, true));
		assertEquals(Integer.valueOf(800), this.sut.getPrediction(PRODUCTION).asArray()[0]);

		this.clock.leap(5 * 60 + 9, MINUTES); // 15:50, received at 10:05
		this.http.runTasksImmediately();
		assertEquals(Integer.valueOf(800), this.sut.getPrediction(PRODUCTION).asArray()[0]);

		this.clock.leap(20, MINUTES); // 16:10: more than 6 hours old
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));
	}

	@Test
	void unreadableAnswerIsAServerError() throws Exception {
		this.api.answerForecast(HttpResponse.ok("<html>maintenance</html>"));
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();

		test.next(new TestCase() //
				.output(HTTP_STATUS_CODE, 200) //
				.output(STATUS_SERVER_ERROR, true));
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));
	}

	@Test
	void uploadsTheEnergyOfTheLastTwoHoursToTheFirstSystem() throws Exception {
		final var test = this.activate(this.config("PVa", "PVb"));

		test //
				.next(new TestCase().timeleap(this.clock, 10, MINUTES).input("_sum", ENERGY, 10_000L)) // 10:15
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_250L)) // 10:30
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_500L)) // 10:45
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_750L)) // 11:00
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 11_000L)) // 11:15
				.next(new TestCase().timeleap(this.clock, 17, MINUTES).input("_sum", ENERGY, 11_100L)) // 11:32: late
				.next(new TestCase().timeleap(this.clock, 13, MINUTES).input("_sum", ENERGY, 11_200L)) // 11:45
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 11_100L)) // 12:00
				.next(new TestCase().timeleap(this.clock, 13, MINUTES).input("_sum", ENERGY, 11_300L) // 12:13
						.output(STATUS_UPLOAD_FAILED, false) //
						.output(THIRD_PARTY_USAGE_NOT_ACCEPTED, false));

		// 11:15: the quarters 10:15 to 11:00; 12:13: those of 10:00 to 11:45 that have
		// a reading at both ends and a counter that did not go backwards
		assertEquals(2, this.api.uploadRequests.size());
		final var upload = this.api.uploadRequests.get(1);
		assertEquals(SolarianceApi.DEFAULT_API_BASE + "/measured/production/upload", upload.url());
		assertEquals(HttpMethod.POST, upload.method());
		assertEquals("Bearer token-1", upload.properties().get("Authorization"));
		assertEquals(JsonUtils.parse("""
				{"quantity": "generation", "unit": "Wh", "interval_minutes": 15, "interval_label": "start",
				 "source": "openems", "series": [{"system_id": "PVa", "values": [
				   ["2026-12-02T10:15:00+00:00", 250], ["2026-12-02T10:30:00+00:00", 250],
				   ["2026-12-02T10:45:00+00:00", 250], ["2026-12-02T11:00:00+00:00", 250]]}]}"""),
				JsonUtils.parse(upload.body()));
	}

	private static Stream<HttpResponse<String>> failedUploads() {
		return Stream.of(//
				error(HttpStatus.FORBIDDEN, "null"), // a read-only token
				HttpResponse.ok("""
						{"code": 200, "message": "OK", "data": {"totals": {"systems": 1, "values": 1, "rejected": 1},
						 "systems": [{"system_id": "PVa", "status": "rejected", "reason": "system_locked"}]}}"""), //
				FakeSolarianceApi.UNREACHABLE);
	}

	@ParameterizedTest
	@MethodSource("failedUploads")
	void failedUploadSetsItsStatus(HttpResponse<String> answer) throws Exception {
		this.api.answerUpload(answer);
		final var test = this.activate(this.config("PVa"));

		test //
				.next(new TestCase().timeleap(this.clock, 10, MINUTES).input("_sum", ENERGY, 10_000L)) // 10:15
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_250L)) // 10:30
				.next(new TestCase().timeleap(this.clock, 45, MINUTES).input("_sum", ENERGY, 10_900L) // 11:15
						.output(STATUS_UPLOAD_FAILED, true));
		assertEquals(1, this.api.uploadRequests.size());
	}

	@ParameterizedTest
	@EnumSource(value = ThirdPartyUsageAcceptance.class, names = { "UNDECIDED", "DECLINED" })
	void uploadsOnlyOnceThirdPartyUsageIsAccepted(ThirdPartyUsageAcceptance acceptance) throws Exception {
		this.meta.withThirdPartyUsageAcceptance(acceptance);
		this.api.answerForecast(forecast(rows("2026-12-02T00:00:00", 15, 192, i -> 600.)));
		final var test = this.activate(this.config("PVa"));
		this.http.runTasksImmediately();

		test //
				.next(new TestCase().timeleap(this.clock, 10, MINUTES).input("_sum", ENERGY, 10_000L)) // 10:15
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_250L)) // 10:30
				.next(new TestCase().timeleap(this.clock, 2, HOURS).input("_sum", ENERGY, 10_900L) // 12:30
						.output(THIRD_PARTY_USAGE_NOT_ACCEPTED, true));
		assertEquals(0, this.api.uploadRequests.size());
		// The forecast does not depend on it
		assertEquals(Integer.valueOf(600), this.sut.getPrediction(PRODUCTION).asArray()[0]);

		this.meta.withThirdPartyUsageAcceptance(ThirdPartyUsageAcceptance.ACCEPTED);
		test //
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 11_000L) // 12:45
						.output(THIRD_PARTY_USAGE_NOT_ACCEPTED, false)) //
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 11_200L)) // 13:00
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 11_350L)); // 13:15

		// Only quarters measured after the acceptance are sent
		assertEquals(1, this.api.uploadRequests.size());
		final var series = JsonUtils.parse(this.api.uploadRequests.get(0).body()).getAsJsonObject() //
				.getAsJsonArray("series").get(0).getAsJsonObject();
		assertEquals(JsonUtils.parse("""
				[["2026-12-02T12:45:00+00:00", 200], ["2026-12-02T13:00:00+00:00", 150]]"""), series.get("values"));
	}

	@Test
	void uploadCanBeSwitchedOff() throws Exception {
		this.meta.withThirdPartyUsageAcceptance(ThirdPartyUsageAcceptance.UNDECIDED);
		final var test = this.activate(MyConfig.create() //
				.setId("predictor0") //
				.setAccessToken("token-1") //
				.setSystemIds("PVa") //
				.setUploadEnabled(false) //
				.build());

		test //
				.next(new TestCase().timeleap(this.clock, 10, MINUTES).input("_sum", ENERGY, 10_000L)) // 10:15
				.next(new TestCase().timeleap(this.clock, 15, MINUTES).input("_sum", ENERGY, 10_250L)) // 10:30
				.next(new TestCase().timeleap(this.clock, 2, HOURS).input("_sum", ENERGY, 10_900L) // 12:30
						.output(THIRD_PARTY_USAGE_NOT_ACCEPTED, false));
		assertEquals(0, this.api.uploadRequests.size());
	}

	@Test
	void doesNothingWithoutTokenAndSystem() throws Exception {
		final var test = this.activate(MyConfig.create() //
				.setId("predictor0") //
				.setAccessToken("") //
				.setSystemIds(" ") //
				.build());
		this.http.runTasksImmediately();

		test.next(new TestCase().timeleap(this.clock, 2, HOURS).input("_sum", ENERGY, 10_000L));
		assertEquals(0, this.api.forecastRequests.size());
		assertEquals(0, this.api.uploadRequests.size());
		assertEquals(EMPTY_PREDICTION, this.sut.getPrediction(PRODUCTION));
		test.deactivate();
	}

	private ComponentTest activate(MyConfig config) throws Exception {
		return new ComponentTest(this.sut) //
				.addReference("componentManager", new DummyComponentManager(this.clock)) //
				.addReference("meta", this.meta) //
				.addReference("sum", new DummySum()) //
				.addReference("httpBridgeFactory", this.http.factory()) //
				.activate(config);
	}

	private MyConfig config(String... systemIds) {
		return MyConfig.create() //
				.setId("predictor0") //
				.setAccessToken("token-1") //
				.setSystemIds(systemIds) //
				.build();
	}
}
