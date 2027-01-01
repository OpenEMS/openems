package io.openems.edge.common.modbusslave;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class ModbusRecordString16Test {

	@Test
	void testUndefined() {
		assertArrayEquals(//
				ModbusRecordString16.UNDEFINED_BYTE_ARRAY, //
				ModbusRecordString16.toByteArray(ModbusRecordString16.UNDEFINED_VALUE));
		assertArrayEquals(//
				new byte[32], //
				ModbusRecordString16.UNDEFINED_BYTE_ARRAY);
		assertEquals(ModbusRecordString16.UNDEFINED_BYTE_ARRAY.length, ModbusRecordString16.BYTE_LENGTH);
	}

	@Test
	void testValue() {
		var sut = new ModbusRecordString16(0, "foo", "bar");
		assertEquals("ModbusRecordString16 [value=bar, type=string16]", sut.toString());
		assertEquals("\"bar\"", sut.getValueDescription());
	}

	@Test
	void testNull() {
		var sut = new ModbusRecordString16(0, "bar", null);
		assertEquals("ModbusRecordString16 [value=UNDEFINED, type=string16]", sut.toString());
		assertEquals("", sut.getValueDescription());
	}

	@Test
	void testReserved() {
		var sut = new ModbusRecordString16Reserved(0);
		assertEquals("ModbusRecordString16Reserved [type=string16]", sut.toString());
		assertEquals("", sut.getValueDescription());
	}

	@Test
	void testToByteArray() {
		assertEquals("[72, 101, 108, 108, 111, "//
				+ "32, " //
				+ "87, 111, 114, 108, 100, " //
				+ "0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]",
				Arrays.toString(ModbusRecordString16.toByteArray((Object) "Hello World")));
		assertEquals("[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]",
				Arrays.toString(ModbusRecordString16.toByteArray((Object) null)));
	}
}
