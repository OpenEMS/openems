package io.openems.edge.common.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.osgi.service.cm.Configuration;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.common.types.OpenemsType;
import io.openems.edge.common.channel.ChannelId;
import io.openems.edge.common.channel.Doc;

class OpenemsComponentTest {

	private static class MyComponent extends AbstractOpenemsComponent {

		public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
			INTEGER_CHANNEL(Doc.of(OpenemsType.INTEGER)), //
			;

			private final Doc doc;

			ChannelId(Doc doc) {
				this.doc = doc;
			}

			@Override
			public Doc doc() {
				return this.doc;
			}
		}

		protected MyComponent() {
			super(MyComponent.ChannelId.values());
		}
	}

	@Test
	void testGetComponentIdentifier() {

		// Component is 'null'
		assertNull(OpenemsComponent.getComponentIdentifier(null));

		var sut = new MyComponent();
		// 'id' is null
		assertEquals(MyComponent.class.getSimpleName(), OpenemsComponent.getComponentIdentifier(sut));

		sut.activate(null, "foo", null, true);
		// 'id' is set
		assertEquals("foo", OpenemsComponent.getComponentIdentifier(sut));
	}

	@Test
	void testChannelOrNull() {
		var sut = new MyComponent();

		assertNull(sut.channelOrNull(new ChannelId.ChannelIdImpl("NOT_EXISTING", Doc.of(OpenemsType.BOOLEAN))));
		assertNotNull(sut.channelOrNull(MyComponent.ChannelId.INTEGER_CHANNEL));
	}

	@Test
	void testUpdateConfigurationProperty() throws Exception {
		final var cm = new DummyConfigurationAdmin();
		final var config = cm.getOrCreateEmptyConfiguration("pid0").addProperty("existing", "value");

		// success: property is set, other properties preserved, true returned
		assertTrue(OpenemsComponent.updateConfigurationProperty(cm, "pid0", "prop", "newValue"));
		assertEquals("newValue", config.getProperties().get("prop"));
		assertEquals("value", config.getProperties().get("existing"));
		assertEquals(1, config.getChangeCount());

		// unchanged value -> false, no CM update
		assertFalse(OpenemsComponent.updateConfigurationProperty(cm, "pid0", "prop", "newValue"));
		assertEquals(1, config.getChangeCount());

		// error -> false
		final var failingCm = new DummyConfigurationAdmin() {
			@Override
			public Configuration getConfiguration(String pid, String location) throws IOException {
				throw new IOException("test");
			}
		};
		assertFalse(OpenemsComponent.updateConfigurationProperty(failingCm, "pid2", "prop", "value"));
	}

}
