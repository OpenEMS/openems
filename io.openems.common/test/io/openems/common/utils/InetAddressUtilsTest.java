package io.openems.common.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.Inet4Address;
import java.net.UnknownHostException;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;

class InetAddressUtilsTest {

	private static final Inet4Address IP;

	static {
		Inet4Address ip = null;
		try {
			ip = (Inet4Address) Inet4Address.getByName("192.168.1.2");
		} catch (UnknownHostException uhe) {
			// Handle exception.
		}
		IP = ip;
	}

	@Test
	void testParse() throws UnknownHostException {
		assertEquals(null, InetAddressUtils.parseOrNull(null));
		assertEquals(null, InetAddressUtils.parseOrNull(""));
		assertEquals(IP, InetAddressUtils.parseOrNull("192.168.1.2"));
	}

	@Test
	void testParseOrError1() throws OpenemsException {
		assertThrows(OpenemsException.class, () -> {
			InetAddressUtils.parseOrError(null);
		});
	}

	@Test
	void testParseOrError2() throws OpenemsException {
		assertThrows(OpenemsException.class, () -> {
			InetAddressUtils.parseOrError("");
		});
	}

	@Test
	void testParseOrError4() throws OpenemsException {
		assertEquals(IP, InetAddressUtils.parseOrError("192.168.1.2"));
	}

}
