package io.openems.edge.bridge.mqtt;

import static io.openems.common.utils.FunctionUtils.doNothing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;

import io.openems.edge.bridge.mqtt.api.MqttVersion;
import io.openems.edge.bridge.mqtt.api.QoS;

/**
 * Tests for {@link Mqtt3ConnectionHandler}.
 */
public class Mqtt3ConnectionHandlerTest {

	@Test
	public void testConstructor() {
		var config = MyConfig.create() //
				.setId("mqtt0") //
				.setMqttVersion(MqttVersion.V3_1_1) //
				.setUri("tcp://localhost:1883") //
				.setClientId("test-client") //
				.setUsername("") //
				.setPassword("") //
				.setCleanSession(true) //
				.setKeepAliveInterval(60) //
				.build();

		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "test-client", MqttVersion.V3_1_1);

		assertNotNull(handler);
		assertFalse(handler.isConnected());
	}

	@Test
	public void testConstructorWithSsl() {
		var config = MyConfig.create() //
				.setId("mqtt0") //
				.setMqttVersion(MqttVersion.V3_1) //
				.setUri("ssl://localhost:8883") //
				.setClientId("test-client-ssl") //
				.build();

		var handler = new Mqtt3ConnectionHandler(config, "ssl://localhost:8883", "test-client-ssl", MqttVersion.V3_1);

		assertNotNull(handler);
		assertFalse(handler.isConnected());
	}

	@Test
	public void testIsConnectedWhenNotConnected() {
		var config = MyConfig.create().build();
		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "client", MqttVersion.V3_1_1);

		assertFalse(handler.isConnected());
	}

	@Test
	public void testPublishWhenNotConnected() throws Exception {
		var config = MyConfig.create().build();
		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "client", MqttVersion.V3_1_1);

		var future = handler.publish("test/topic", "payload".getBytes(), QoS.AT_LEAST_ONCE, false);

		assertTrue(future.isCompletedExceptionally());
		try {
			future.get();
		} catch (ExecutionException e) {
			assertTrue(e.getCause() instanceof IllegalStateException);
			assertEquals("Not connected", e.getCause().getMessage());
		}
	}

	@Test
	public void testSubscribeWhenNotConnected() {
		var config = MyConfig.create().build();
		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "client", MqttVersion.V3_1_1);

		// Should not throw, just return early
		handler.subscribe("test/topic", QoS.AT_LEAST_ONCE, _ -> doNothing());

		assertFalse(handler.isConnected());
	}

	@Test
	public void testUnsubscribeWhenNotConnected() throws Exception {
		var config = MyConfig.create().build();
		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "client", MqttVersion.V3_1_1);

		var future = handler.unsubscribe("test/topic");

		// Should complete immediately without error
		assertNotNull(future);
		future.get(); // Should not throw
	}

	@Test
	public void testDisconnectWhenNotConnected() {
		var config = MyConfig.create().build();
		var handler = new Mqtt3ConnectionHandler(config, "tcp://localhost:1883", "client", MqttVersion.V3_1_1);

		// Should not throw
		handler.disconnect();
		assertFalse(handler.isConnected());
	}

	@Test
	public void testTopicMatchesExact() {
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/temperature", "sensors/temperature"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("sensors/humidity", "sensors/temperature"));
	}

	@Test
	public void testTopicMatchesSingleLevelWildcard() {
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/temp/data", "sensors/+/data"));
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/humidity/data", "sensors/+/data"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("sensors/temp/value", "sensors/+/data"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("devices/temp/data", "sensors/+/data"));
	}

	@Test
	public void testTopicMatchesMultiLevelWildcard() {
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/temperature", "sensors/#"));
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/temperature/value", "sensors/#"));
		assertTrue(MqttConnectionHandler.topicMatchesFilter("sensors/a/b/c/d", "sensors/#"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("devices/temperature", "sensors/#"));
	}

	@Test
	public void testTopicMatchesCombinedWildcards() {
		assertTrue(MqttConnectionHandler.topicMatchesFilter("home/sensors/temp", "+/sensors/#"));
		assertTrue(MqttConnectionHandler.topicMatchesFilter("office/sensors/temp/value", "+/sensors/#"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("home/devices/temp", "+/sensors/#"));
	}

	@Test
	public void testTopicMatchesEdgeCases() {
		// Empty or single segment
		assertTrue(MqttConnectionHandler.topicMatchesFilter("topic", "topic"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("other", "topic"));

		// Different length paths
		assertFalse(MqttConnectionHandler.topicMatchesFilter("a/b/c", "a/b"));
		assertFalse(MqttConnectionHandler.topicMatchesFilter("a/b", "a/b/c"));
	}

}
