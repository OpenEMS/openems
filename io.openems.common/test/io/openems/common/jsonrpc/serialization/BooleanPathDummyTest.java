package io.openems.common.jsonrpc.serialization;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BooleanPathDummyTest {

	@Test
	void testFromJsonObjectPathDummy() {
		final JsonObjectPath json = new JsonObjectPathDummy.JsonObjectPathDummyNonNull();

		assertNotNull(json.getBoolean("value"));
		assertNull(json.getBooleanNullable("otherValue"));
	}

	@Test
	void testFromJsonElementPathActualSuccess() {
		final JsonElementPath path = new JsonElementPathDummy.JsonElementPathDummyNonNull();

		assertNotNull(path.getAsBoolean());
		assertNotNull(path.getAsBooleanPath());
	}

	@Test
	void testNonNull() {
		final var booleanPath = new BooleanPathDummy.BooleanPathDummyNonNull();

		assertFalse(booleanPath.get());
		assertNotNull(booleanPath.buildPath());
	}

	@Test
	void testNullable() {
		final var booleanPath = new BooleanPathDummy.BooleanPathDummyNullable();

		assertNull(booleanPath.getOrNull());
		assertTrue(booleanPath.getOrDefault(true));
		assertTrue(booleanPath.getOptional().isEmpty());
		assertNotNull(booleanPath.buildPath());
	}

}
