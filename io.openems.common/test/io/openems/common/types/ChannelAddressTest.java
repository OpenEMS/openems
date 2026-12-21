package io.openems.common.types;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChannelAddressTest {

	@Test
	void test() {
		final var ess0ActivePower = new ChannelAddress("ess0", "ActivePower");
		final var ess0ReactivePower = new ChannelAddress("ess0", "ReactivePower");
		final var meter0ActivePower = new ChannelAddress("meter0", "ActivePower");
		final var meter1ActivePower = new ChannelAddress("meter1", "ActivePower");
		final var meter1ReactivePower = new ChannelAddress("meter1", "ReactivePower");
		final var anyActivePower = new ChannelAddress("*", "ActivePower");
		final var anyMeterActivePower = new ChannelAddress("meter*", "ActivePower");
		final var anyPower = new ChannelAddress("*", "*Power");

		assertEquals(0, ChannelAddress.match(ess0ActivePower, ess0ActivePower));
		assertEquals(-1, ChannelAddress.match(ess0ActivePower, ess0ReactivePower));
		assertEquals(Integer.MAX_VALUE / 2 + "*".length(),
				ChannelAddress.match(ess0ActivePower, anyActivePower));
		assertEquals(Integer.MAX_VALUE / 2 + "meter*".length(),
				ChannelAddress.match(meter0ActivePower, anyMeterActivePower));
		assertEquals(Integer.MAX_VALUE / 2 + "meter*".length(),
				ChannelAddress.match(meter1ActivePower, anyMeterActivePower));
		assertEquals("*".length() + "*Power".length(), ChannelAddress.match(meter1ActivePower, anyPower));
		assertEquals("*".length() + "*Power".length(), ChannelAddress.match(meter1ReactivePower, anyPower));
	}

}
