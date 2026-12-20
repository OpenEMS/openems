package io.openems.common.jsonrpc.serialization;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.JsonUtils;

class JsonObjectPathActualTest {

	@Test
	void testJsonObjectPathActualNonNull() throws Exception {
		assertThrows(RuntimeException.class, () -> {
			new JsonObjectPathActual.JsonObjectPathActualNonNull(null);
		});
		final var jsonPath = new JsonObjectPathActual.JsonObjectPathActualNonNull(JsonUtils.buildJsonObject() //
				.addProperty("value", false) //
				.build());

		assertNotNull(jsonPath.getJsonElementPath("value"));
		assertThrows(RuntimeException.class, () -> {
			jsonPath.getJsonElementPath("notExistingValue");
		});
		assertNotNull(jsonPath.getNullableJsonElementPath("value"));
		assertNotNull(jsonPath.getNullableJsonElementPath("notExistingValue"));
	}

	@Test
	void testJsonObjectPathActualNullableNonNull() throws Exception {
		final var jsonPath = new JsonObjectPathActual.JsonObjectPathActualNullable(JsonUtils.buildJsonObject() //
				.addProperty("value", false) //
				.build());

		assertNotNull(jsonPath.getOrNull());
	}

	@Test
	void testJsonObjectPathActualNullableNull() throws Exception {
		final var jsonPath = new JsonObjectPathActual.JsonObjectPathActualNullable(null);

		assertNull(jsonPath.getOrNull());
	}

}
