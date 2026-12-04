package io.openems.edge.core.appmanager.dependency.aggregatetask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;

import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.core.appmanager.ComponentUtilImpl;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties.Property;

public class ComponentDefTest {

	@Test
	public void testFromEdgeConfig() {
		var ecc = new EdgeConfig.Component("id", "alias", "factory", JsonUtils.buildJsonObject() //
				.addProperty("test", "testValue")//
				.build());
		var cd = ComponentDef.from(ecc);

		assertTrue(ComponentUtilImpl.isSameConfiguration(null, cd, ecc));
	}

	@Test
	public void testToEdgeConfig() {
		var cd = new ComponentDef("id", "alias", "factory", new ComponentProperties(//
				List.of(new Property("test", new JsonPrimitive("testValue")))), null);
		var ecc = cd.toEdgeConfigComponent();

		assertTrue(ComponentUtilImpl.isSameConfiguration(null, cd, ecc));
	}

	@Test
	public void testWithReplacedProperties() {
		var cd = new ComponentDef("id", "alias", "factory", new ComponentProperties(//
				List.of(//
						new Property("test", new JsonPrimitive("oldValue")), //
						new Property("other", new JsonPrimitive("otherValue")))), //
				null);

		var replaced = cd.withReplacedProperties(new ComponentProperties(//
				List.of(//
						new Property("test", new JsonPrimitive("newValue")), //
						new Property("added", new JsonPrimitive("addedValue")))));

		// same name is replaced, new property is added, other properties are kept
		assertEquals("newValue", replaced.properties().getOrNull("test").value().getAsString());
		assertEquals("addedValue", replaced.properties().getOrNull("added").value().getAsString());
		assertEquals("otherValue", replaced.properties().getOrNull("other").value().getAsString());
		assertEquals(3, replaced.properties().values().size());

		// the original ComponentDef is not mutated
		assertEquals("oldValue", cd.properties().getOrNull("test").value().getAsString());
		assertEquals(2, cd.properties().values().size());
	}

	@Test
	public void testWithReplacedPropertiesOnImmutableProperties() {
		var cd = new ComponentDef("id", "alias", "factory", new ComponentProperties(//
				List.of(new Property("test", new JsonPrimitive("oldValue")))), //
				null);

		var replaced = cd.withReplacedProperties(new ComponentProperties(//
				List.of(new Property("test", new JsonPrimitive("newValue")))));

		assertEquals("newValue", replaced.properties().getOrNull("test").value().getAsString());
		assertEquals("oldValue", cd.properties().getOrNull("test").value().getAsString());
	}

}
