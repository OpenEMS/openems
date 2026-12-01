package io.openems.edge.common.jsonapi;

import static io.openems.common.test.TestUtils.createDummyClock;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.Hashtable;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.test.AbstractDummyOpenemsComponent;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyUser;

class OsgiEventStoreHandlerTest {
	private static final String COMPONENT_ID = "dummy0";
	private static final String FACTORY_PID = "Evse.Controller.Single";
	private static final String TASKS_PROPERTY_KEY = "jsCalendar";

	@Test
	void testStoreEvents() throws Exception {
		final var clock = createDummyClock();
		final var originalTasks = JSCalendar.Tasks.<Void>create(clock) //
				.add(t -> t.setStart("16:00").setDuration(Duration.ofHours(1))) //
				.build();

		final var configurationAdmin = new DummyConfigurationAdmin();
		final var config = configurationAdmin.createFactoryConfiguration(FACTORY_PID);
		config.update(new Hashtable<>(Map.of(//
				"id", COMPONENT_ID, //
				"alias", "Dummy", //
				"enabled", true, //
				TASKS_PROPERTY_KEY, originalTasks.toJson(JSCalendar.VOID_SERIALIZER).toString())));

		final var componentManager = new DummyComponentManager();
		componentManager.setConfigurationAdmin(configurationAdmin);
		componentManager.addComponent(new DummyComponent(COMPONENT_ID));

		final var newTasks = JSCalendar.Tasks.<Void>create(clock) //
				.add(t -> t.setStart("17:00").setDuration(Duration.ofHours(1))) //
				.build();

		final var sut = new JSCalendarApi.OsgiEventStoreHandler<Void>(componentManager, COMPONENT_ID,
				TASKS_PROPERTY_KEY);
		sut.storeEvents(JSCalendar.VOID_SERIALIZER, DummyUser.DUMMY_OWNER, newTasks);

		final var newConfig = configurationAdmin.getConfiguration(FACTORY_PID);
		assertEquals(new JsonPrimitive(newTasks.toJson(JSCalendar.VOID_SERIALIZER).toString()),
				newConfig.getProperties().get(TASKS_PROPERTY_KEY));
	}

	private static class DummyComponent extends AbstractDummyOpenemsComponent<DummyComponent> {

		protected DummyComponent(String id) {
			super(id, OpenemsComponent.ChannelId.values());
		}

		@Override
		protected DummyComponent self() {
			return this;
		}

		@Override
		public String serviceFactoryPid() {
			return FACTORY_PID;
		}
	}
}
