package io.openems.edge.bridge.modbus.api;

import static io.openems.edge.bridge.modbus.api.ElementToChannelConverter.ADD;
import static io.openems.edge.bridge.modbus.api.ElementToChannelConverter.DIVIDE;
import static io.openems.edge.bridge.modbus.api.ElementToChannelConverter.MULTIPLY;
import static io.openems.edge.bridge.modbus.api.ElementToChannelConverter.SUBTRACT;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConversionTest {

	@Test
	void multiplyTest() {
		var value = 10;
		var result = MULTIPLY(2).elementToChannel(value);
		assertEquals(20, result);
		var result2 = MULTIPLY(2).channelToElement(result);
		assertEquals(value, result2);
	}

	@Test
	void divideTest() {
		var value = 10;
		var result = DIVIDE(2).elementToChannel(value);
		assertEquals(5, result);
		var result2 = DIVIDE(2).channelToElement(result);
		assertEquals(value, result2);
	}

	@Test
	void addTest() {
		var value = 10;
		var result = ADD(2).elementToChannel(value);
		assertEquals(12, result);
		var result2 = ADD(2).channelToElement(result);
		assertEquals(value, result2);
	}

	@Test
	void subtractTest() {
		var value = 10;
		var result = SUBTRACT(2).elementToChannel(value);
		assertEquals(8, result);
		var result2 = SUBTRACT(2).channelToElement(result);
		assertEquals(value, result2);
	}
}
