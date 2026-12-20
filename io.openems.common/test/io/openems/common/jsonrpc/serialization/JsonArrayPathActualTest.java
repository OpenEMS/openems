package io.openems.common.jsonrpc.serialization;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.stringSerializer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.JsonUtils;

class JsonArrayPathActualTest {

	@Test
	void testPredefinedCollectors() throws Exception {
		final JsonArrayPath jsonPath = new JsonArrayPathActual.JsonArrayPathActualNonNull(JsonUtils.buildJsonArray() //
				.add("someValue") //
				.build());

		final var list = jsonPath.getAsList(stringSerializer());
		assertEquals(1, list.size());
		assertEquals("someValue", list.get(0));

		final var array = jsonPath.getAsArray(String[]::new, stringSerializer());
		assertEquals(1, array.length);
		assertEquals("someValue", array[0]);

		final var set = jsonPath.getAsSet(stringSerializer());
		assertEquals(1, set.size());
		assertTrue(set.contains("someValue"));
	}

}
