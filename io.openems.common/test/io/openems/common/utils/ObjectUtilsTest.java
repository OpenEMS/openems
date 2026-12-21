package io.openems.common.utils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class ObjectUtilsTest {

	@Test
	void testGetAsString() {
		assertNull(ObjectUtils.getAsString(null));
		assertNull(ObjectUtils.getAsString(new Object()));
		assertEquals("string", ObjectUtils.getAsString("string"));
	}

	@Test
	void testGetAsOptionalString() {
		assertEquals(Optional.empty(), ObjectUtils.getAsOptionalString(null));
		assertEquals(Optional.empty(), ObjectUtils.getAsOptionalString(new Object()));
		assertEquals(Optional.of("string"), ObjectUtils.getAsOptionalString("string"));
	}

	@Test
	void testGetAsInteger() {
		assertNull(ObjectUtils.getAsInteger(null));
		assertNull(ObjectUtils.getAsInteger(new Object()));
		assertEquals((Integer) 1337, ObjectUtils.getAsInteger(1337));
	}

	@Test
	void testGetAsObjectArrray() {
		assertNull(ObjectUtils.getAsObjectArrray(null));
		assertNull(ObjectUtils.getAsObjectArrray(new Object()));
		final var array = new Object[] {};
		assertArrayEquals(array, ObjectUtils.getAsObjectArrray(array));
	}

}
