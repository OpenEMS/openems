package io.openems.common.test;

import static io.openems.common.utils.DictionaryUtils.getAsString;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.osgi.framework.InvalidSyntaxException;

import io.openems.common.test.DummyConfigurationAdmin.DummyConfiguration;

class DummyConfigurationAdminTest {

	@Test
	void testListConfigurations() throws IOException, InvalidSyntaxException {
		var sut = new DummyConfigurationAdmin();
		sut.addConfiguration(new DummyConfiguration() //
				.addProperty("id", "foo") //
				.addProperty("enabled", true));
		sut.addConfiguration(new DummyConfiguration() //
				.addProperty("id", "bar") //
				.addProperty("enabled", false));
		{
			var cs = sut.listConfigurations(null);
			assertEquals(2, cs.length);
		}
		{
			var cs = sut.listConfigurations("(enabled=true)");
			assertEquals(1, cs.length);
			assertEquals("foo", getAsString(cs[0].getProperties(), "id"));
		}
		{
			var cs = sut.listConfigurations("(id=bar)");
			assertEquals(1, cs.length);
			assertEquals("bar", getAsString(cs[0].getProperties(), "id"));
		}
	}

}
