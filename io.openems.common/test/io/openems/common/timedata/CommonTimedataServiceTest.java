package io.openems.common.timedata;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class CommonTimedataServiceTest {

	@Test
	void testCalculateResolution() {

		// 1 Month
		var resolution = CommonTimedataService.calculateResolution(//
				ZonedDateTime.of(2019, 7, 1, 0, 0, 0, 0, ZoneId.of("UTC")), //
				ZonedDateTime.of(2019, 7, 31, 0, 0, 0, 0, ZoneId.of("UTC")));
		Assertions.assertEquals(4, resolution.getValue());
		Assertions.assertEquals(ChronoUnit.HOURS, resolution.getUnit());
	}

}
