package io.openems.edge.common.jsonapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import io.openems.common.jsonrpc.serialization.EmptyObject;

class EndpointResponseDefinitionBuilderTest {

	@Test
	void testSetGetSerializer() {
		final var defBuilder = new EndpointResponseDefinitionBuilder<EmptyObject>();
		defBuilder.setSerializer(EmptyObject.serializer());
		assertNotNull(defBuilder.getSerializer());
	}

	@Test
	void testAddExampleStringResponse() {
		final var defBuilder = new EndpointResponseDefinitionBuilder<EmptyObject>();

		final var exampleKey = "exampleKey";
		final var exampleObject = EmptyObject.INSTANCE;
		defBuilder.addExample(exampleKey, exampleObject);
		assertEquals(1, defBuilder.getExamples().size());
		assertEquals(exampleKey, defBuilder.getExamples().get(0).identifier());
		assertEquals(exampleObject, defBuilder.getExamples().get(0).exampleObject());
	}

	@Test
	void testAddExampleResponse() {
		final var defBuilder = new EndpointResponseDefinitionBuilder<EmptyObject>();

		final var exampleObject = EmptyObject.INSTANCE;
		defBuilder.addExample(exampleObject);
		assertEquals(1, defBuilder.getExamples().size());
		assertEquals(exampleObject, defBuilder.getExamples().get(0).exampleObject());
	}

	@Test
	void testCreateExampleArray() {
		final var defBuilder = new EndpointResponseDefinitionBuilder<EmptyObject>();
		defBuilder.addExample(EmptyObject.INSTANCE);
		defBuilder.setSerializer(EmptyObject.serializer());

		assertEquals(2, defBuilder.createExampleArray().size());
	}

}
