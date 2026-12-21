package io.openems.edge.controller.timeslotpeakshaving;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;

class TimeParserTest {

	@Test
	void test() throws OpenemsException {
		String startTime = "23:30";
		LocalTime time = LocalTime.of(23, 30);
		assertEquals(time, ControllerEssTimeslotPeakshavingImpl.convertTime(startTime));

	}

	@Test
	void testFormat() throws OpenemsException {
		String startTime = "9:00";
		LocalTime time = LocalTime.of(9, 00);
		assertEquals(time, ControllerEssTimeslotPeakshavingImpl.convertTime(startTime));

	}

	@Test
	void testFormat1() throws OpenemsException {
		String startTime = "09:00";
		LocalTime time = LocalTime.of(9, 00);
		assertEquals(time, ControllerEssTimeslotPeakshavingImpl.convertTime(startTime));

	}

	@Test
	void testWrongFormat() throws OpenemsException {
		assertThrows(OpenemsException.class, () -> {
			ControllerEssTimeslotPeakshavingImpl.convertTime(".9:00");
		});
	}

	@Test
	void testWrongFormat1() throws OpenemsException {
		assertThrows(OpenemsException.class, () -> {
			ControllerEssTimeslotPeakshavingImpl.convertTime("55:00");
		});
	}

}
