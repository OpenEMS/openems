package io.openems.edge.timeofusetariff.api;

import static io.openems.edge.timeofusetariff.api.GermanDSO.GERMAN_ZONE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.google.common.collect.ImmutableList;

import io.openems.edge.timeofusetariff.api.AncillaryCosts.GridFee.Tariff;
import io.openems.edge.timeofusetariff.api.AncillaryCosts.GridFee.TimeRange;

//CHECKSTYLE:OFF
public class GermanDSOTest {
	// CHECKSTYLE:ON

	@Test
	public void test() {
		for (var dso : GermanDSO.values()) {
			var gf = dso.gridFee;
			for (var dr : gf.dateRanges()) {
				// DateRange
				assertNotNull(dr.start());
				assertNotNull(dr.end());

				// TimeRanges
				assertFalse(dr.timeRanges().isEmpty());
				assertTariff(dr.timeRanges(), Tariff.LOW, dr.lowTariff());
				assertTariff(dr.timeRanges(), Tariff.STANDARD, dr.standardTariff());
				assertTariff(dr.timeRanges(), Tariff.HIGH, dr.highTariff());

				for (var i = 0; i < dr.timeRanges().size() - 1; i++) {
					var tr1 = dr.timeRanges().get(i);
					var tr2 = dr.timeRanges().get(i + 1);
					assertTrue(tr1.end().equals(tr2.start()),
							"No Gaps:" + dso.name() + ":" + dr.start() + ":" + tr1.end() + "!=" + tr2.start());
				}
			}

			// DateRanges
			for (var i = 0; i < gf.dateRanges().size() - 1; i++) {
				var dr1 = gf.dateRanges().get(i);
				var dr2 = gf.dateRanges().get(i + 1);
				assertTrue(dr1.end().plusDays(1).equals(dr2.start()),
						"No Gaps:" + dso.name() + ":" + dr1.end() + "!=" + dr2.start());
			}
		}
	}

	@Test
	public void testAllDsosCoverYear2027() {
		for (var dso : GermanDSO.values()) {
			assertEquals(LocalDate.of(2027, 12, 31), dso.gridFee.dateRanges().getLast().end(), dso.name());
		}
	}

	@ParameterizedTest
	@CsvSource({ //
			"BAYERNWERK, 2027-01-15T19:00, 6.56", // Q1 without Module 3
			"BAYERNWERK, 2027-07-01T12:00, 0.65", //
			"BAYERNWERK, 2027-07-01T18:30, 10.40", //
			"WEST_NETZ, 2027-01-01T00:00, 1.00", //
			"WEST_NETZ, 2027-12-31T23:59, 9.98", //
			"EWE_NETZ, 2026-12-01T16:45, 6.69", //
			"NETZE_ODR, 2027-04-01T05:30, 12.23", //
			"E_DIS, 2027-10-01T23:50, 0.65", //
	})
	public void testGetPriceAt(GermanDSO dso, LocalDateTime dateTime, double expectedPrice) {
		assertEquals(expectedPrice, dso.getPriceAt(dateTime.atZone(GERMAN_ZONE_ID)), 0.001);
	}

	private static void assertTariff(ImmutableList<TimeRange> timeRanges, Tariff tariff, double value) {
		var anyMatch = timeRanges.stream().map(TimeRange::tariff).anyMatch(t -> t.equals(tariff));
		assertFalse(Double.isNaN(value) && anyMatch, "Tariff [" + tariff.name() + "] value is missing");
		assertFalse(!Double.isNaN(value) && !anyMatch,
				"Tariff [" + tariff.name() + "] value [" + value + "] is not used");
	}
}
