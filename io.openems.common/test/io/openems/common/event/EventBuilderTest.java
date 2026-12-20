package io.openems.common.event;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;

@TestMethodOrder(MethodOrderer.MethodName.class)
class EventBuilderTest {

	private static Event testEvent;
	private static TestClass testObject;

	@Test
	void testABuild() {
		testObject = new TestClass();

		assertDoesNotThrow(() -> //
		EventBuilder.from(new EventAdminTest(), "Test") //
				.addArg("arg1", 10) //
				.addArg("arg2", "String") //
				.addArg("arg3", testObject) //
				.send());
	}

	@Test
	void testBRead() {
		assertEquals(10, (int) testEvent.getProperty("arg1"));
		assertEquals("String", testEvent.getProperty("arg2"));
		assertEquals(testObject, testEvent.getProperty("arg3"));
	}

	private static class EventAdminTest implements EventAdmin {
		@Override
		public void postEvent(Event event) {
			testEvent = event;
		}

		@Override
		public void sendEvent(Event event) {
			testEvent = event;
		}
	}

	private static class TestClass {

	}
}
