package io.openems.edge.timeofusetariff.api;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.timeofusetariff.api.AncillaryCosts.getScheduleStandardPriceForGermany;
import static io.openems.edge.timeofusetariff.api.AncillaryCosts.parseForGermany;
import static io.openems.edge.timeofusetariff.api.GermanDSO.GERMAN_ZONE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.openems.common.utils.JsonUtils;

class GermanDsoCatalogTest {

	private static final String STROMNETZ_BERLIN = "VNB_80";

	@Test
	void testAllDsosHavePricesUntilEndOf2027() throws Exception {
		final var endOf2027 = clockAt(LocalDateTime.parse("2027-12-31T23:45"));
		for (var id : GermanDsoCatalog.getEntries().keySet()) {
			final var schedule = parseForGermany(endOf2027, ancillaryCostsOf(id));

			assertNotNull(schedule.getActiveOneTask(), id);
		}
	}

	@ParameterizedTest
	@CsvSource({ //
			"2027-01-01T00:00, 3.40", // LOW
			"2027-01-15T12:00, 9.73", // STANDARD
			"2027-07-15T18:00, 18.31", // HIGH
			"2027-12-31T23:30, 3.40", // LOW until midnight
	})
	void testParseForGermany(LocalDateTime dateTime, double expectedPrice) throws Exception {
		final var schedule = parseForGermany(clockAt(dateTime), ancillaryCostsOf(STROMNETZ_BERLIN));

		assertEquals(expectedPrice, schedule.getActiveOneTask().payload().doubleValue(), 0.001);
	}

	@ParameterizedTest
	@CsvSource({ //
			"2026-12-01T12:00, 8.88", //
			"2027-01-01T12:00, 9.73", //
	})
	void testGetScheduleStandardPriceForGermany(LocalDateTime dateTime, double expectedPrice) throws Exception {
		assertEquals(expectedPrice,
				getScheduleStandardPriceForGermany(ancillaryCostsOf(STROMNETZ_BERLIN), dateTime.atZone(GERMAN_ZONE_ID)),
				0.001);
	}

	@Test
	void testUnknownId() throws Exception {
		assertTrue(GermanDsoCatalog.getSchedule("VNB_0").isEmpty());
		assertEquals(0, parseForGermany(createDummyClock(), ancillaryCostsOf("VNB_0")).numberOfTasks());
	}

	private static Clock clockAt(LocalDateTime dateTime) {
		return Clock.fixed(dateTime.atZone(GERMAN_ZONE_ID).toInstant(), GERMAN_ZONE_ID);
	}

	private static String ancillaryCostsOf(String dso) {
		return JsonUtils.buildJsonObject() //
				.addProperty("dso", dso) //
				.build() //
				.toString();
	}
}
