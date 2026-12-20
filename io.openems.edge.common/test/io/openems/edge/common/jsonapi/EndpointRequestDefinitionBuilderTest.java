package io.openems.edge.common.jsonapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import io.openems.common.jsonrpc.serialization.EmptyObject;

class EndpointRequestDefinitionBuilderTest {

	@Test
	void testSetGetSerializer() {
		final var defBuilder = new EndpointRequestDefinitionBuilder<EmptyObject>();
		defBuilder.setSerializer(EmptyObject.serializer());
		assertNotNull(defBuilder.getSerializer());
	}

	@Test
	void testAddExampleStringRequest() {
		final var defBuilder = new EndpointRequestDefinitionBuilder<EmptyObject>();

		final var exampleKey = "exampleKey";
		final var exampleObject = EmptyObject.INSTANCE;
		defBuilder.addExample(exampleKey, exampleObject);
		assertEquals(1, defBuilder.getExamples().size());
		assertEquals(exampleKey, defBuilder.getExamples().get(0).identifier());
		assertEquals(exampleObject, defBuilder.getExamples().get(0).exampleObject());
	}

	@Test
	void testAddExampleRequest() {
		final var defBuilder = new EndpointRequestDefinitionBuilder<EmptyObject>();

		final var exampleObject = EmptyObject.INSTANCE;
		defBuilder.addExample(exampleObject);
		assertEquals(1, defBuilder.getExamples().size());
		assertEquals(exampleObject, defBuilder.getExamples().get(0).exampleObject());
	}

	@Test
	void testCreateExampleArray() {
		final var defBuilder = new EndpointRequestDefinitionBuilder<EmptyObject>();
		defBuilder.addExample(EmptyObject.INSTANCE);
		defBuilder.setSerializer(EmptyObject.serializer());

		assertEquals(2, defBuilder.createExampleArray().size());
	}

}
