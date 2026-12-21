package io.openems.edge.timeofusetariff.manual;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static io.openems.edge.timeofusetariff.api.TouManualHelper.EMPTY_TOU_MANUAL_HELPER;
import static io.openems.edge.timeofusetariff.manual.octopus.Utils.getPrices;
import static io.openems.edge.timeofusetariff.manual.octopus.Utils.getStandardPrice;
import static io.openems.edge.timeofusetariff.manual.octopus.Utils.parseScheduleFromConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.edge.timeofusetariff.api.TouManualHelper;

class UtilsTest {

	private static final int EUROCENT_CONVERSION = 10;
	private List<String> logMessages;
	private Consumer<String> logWarn;

	private Clock clock;

	@BeforeEach
	void setup() {
		this.clock = createDummyClock();
		this.logMessages = new ArrayList<>();
		this.logWarn = msg -> this.logMessages.add(msg);
	}

	@Test
	void testGetStandardPriceWithValidDso() throws OpenemsNamedException {
		var ancillaryCosts = buildJsonObject() //
				.addProperty("dso", "BAYERNWERK") //
				.build() //
				.toString();
		var time = ZonedDateTime.now(this.clock);

		var result = getStandardPrice(ancillaryCosts, time);

		assertTrue(result >= 0, "Should return a valid price");
		assertTrue(this.logMessages.isEmpty(), "No warning should be logged");
	}

	@Test
	void testGetStandardPriceWithInvalidDsoAndEmptyConfiguration() throws OpenemsNamedException {
		var ancillaryCosts = buildJsonObject() //
				.addProperty("dso", "INVALID_DSO") //
				.build() //
				.toString();
		var time = ZonedDateTime.now(this.clock);
		var result = getStandardPrice(ancillaryCosts, time);

		assertEquals(0.0, result, 0.001, "Should return 0 for invalid DSO");

		ancillaryCosts = "{}";
		result = getStandardPrice(ancillaryCosts, time);

		assertEquals(0.0, result, 0.001, "Should return 0 for empty configuration");
	}

	@Test
	void testGetStandardPriceWithCustomSchedule() throws OpenemsNamedException {
		var ancillaryCosts = """
				{
				schedule: [{
					year: 2024,
					tariffs: {
						standard: 8.75
						}
					}]
				}
				""";
		var time = ZonedDateTime.now(this.clock).withYear(2024);
		var result = getStandardPrice(ancillaryCosts, time);

		assertEquals(8.75, result, 0.001, "Should return standard price from schedule");
	}

	@Test
	void testGetCombinedPricesWithEmptyHelper() {
		final var clock = createDummyClock();
		final var octopusHelper = createTestOctopusHelper(clock);
		final var ancillaryHelper = EMPTY_TOU_MANUAL_HELPER;
		final var ancillaryConfig = buildJsonObject() //
				.build() //
				.toString();

		var result = getPrices(clock, octopusHelper, ancillaryHelper, ancillaryConfig, this.logWarn);

		assertNotNull(result, "Should return prices even without ancillary helper");
		assertTrue(!result.isEmpty(), "Should return original octopus prices");
	}

	@Test
	void testGetCombinedPricesWithValidCalculation() throws OpenemsNamedException {
		final var clock = createDummyClock();
		final var octopusHelper = createTestOctopusHelper(clock);
		final var ancillaryConfig = buildJsonObject() //
				.addProperty("dso", "BAYERNWERK") //
				.build() //
				.toString();

		final var ancillarySchedule = parseScheduleFromConfig(this.clock, ancillaryConfig);
		final var ancillaryHelper = new TouManualHelper(this.clock, ancillarySchedule, 0.0d);

		final var result = getPrices(clock, octopusHelper, ancillaryHelper, ancillaryConfig, this.logWarn);

		assertNotNull(result, "Should return adjusted prices");
		assertTrue(!result.isEmpty(), "Should have adjusted prices");

		final var testTime = ZonedDateTime.now(this.clock).withHour(10).withMinute(0);
		final var octopusPrice = octopusHelper.getPrices().getAt(testTime);
		final var ancillaryActualPrice = ancillaryHelper.getPrices().getAt(testTime) * EUROCENT_CONVERSION;
		final var ancillaryStandardPrice = getStandardPrice(ancillaryConfig, testTime);
		final var expectedPrice = octopusPrice - (ancillaryStandardPrice - ancillaryActualPrice);

		assertEquals(expectedPrice, result.getAt(testTime), 0.001, "Price should be correctly adjusted");
	}

	@Test
	void testGetCombinedPricesWithInvalidConfig() throws OpenemsNamedException {
		final var clock = createDummyClock();
		final var octopusHelper = createTestOctopusHelper(clock);
		final var invalidAncillaryConfig = "invalid json";

		assertThrows(OpenemsNamedException.class, () -> {
			parseScheduleFromConfig(this.clock, invalidAncillaryConfig);
		});

		final var invalidAncillaryConfig1 = buildJsonObject() //
				.addProperty("invalid", "structure") //
				.build() //
				.toString();

		var ancillarySchedule = parseScheduleFromConfig(this.clock, invalidAncillaryConfig1);
		var ancillaryHelper = new TouManualHelper(this.clock, ancillarySchedule, 0.0d);

		var result = getPrices(clock, octopusHelper, ancillaryHelper, invalidAncillaryConfig, this.logWarn);

		assertNotNull(result, "Should return prices even with configuration error");

		final var invalidAncillaryConfig2 = "";
		ancillarySchedule = parseScheduleFromConfig(this.clock, invalidAncillaryConfig2);
		ancillaryHelper = new TouManualHelper(this.clock, ancillarySchedule, 0.0d);

		result = getPrices(clock, octopusHelper, ancillaryHelper, invalidAncillaryConfig, this.logWarn);

		assertNotNull(result, "Should return prices even with configuration error");
	}

	// Helper methods
	private static TouManualHelper createTestOctopusHelper(Clock clock) {
		var schedule = JSCalendar.Tasks.<Double>create(clock) //
				.add(t -> t.setStart(LocalTime.of(2, 0)) //
						.setDuration(Duration.ofHours(4)) //
						.addRecurrenceRule(b -> b.setFrequency(//
								JSCalendar.RecurrenceFrequency.DAILY)) //
						.setPayload(12.3)) // Low price
				.build();
		return new TouManualHelper(//
				clock, //
				schedule, 24.8); // Standard price
	}
}
