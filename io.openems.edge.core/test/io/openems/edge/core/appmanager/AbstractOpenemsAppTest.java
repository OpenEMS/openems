package io.openems.edge.core.appmanager;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;

class AbstractOpenemsAppTest {

	@Test
	void test() {
		assertTrue(ComponentUtilImpl.equals(new JsonPrimitive(true), new JsonPrimitive(true)));
		assertTrue(ComponentUtilImpl.equals(new JsonPrimitive(true), new JsonPrimitive("true")));
	}

}
