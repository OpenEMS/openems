package io.openems.edge.bridge.mqtt;

import static io.openems.common.utils.FunctionUtils.doNothing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutionException;

import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.junit.jupiter.api.Test;

import io.openems.edge.bridge.mqtt.api.MqttVersion;
import io.openems.edge.bridge.mqtt.api.QoS;

/**
 * Tests for {@link Mqtt5ConnectionHandler}.
 */
public class Mqtt5ConnectionHandlerTest {

	private static class RecordingCallback implements MqttConnectionHandler.ConnectionCallback {
		private int connections;
		private int failures;

		@Override
		public void onConnected() {
			this.connections++;
		}

		@Override
		public void onConnectionFailed(String error) {
			this.failures++;
		}

		@Override
		public void onDisconnected(String reason) {
			throw new AssertionError(reason);
		}
	}

	@Test
	public void testConnectNotifiesOnce() {
		var handler = new Mqtt5ConnectionHandler(MyConfig.create().build(), "tcp://localhost:1883", "client") {
			@Override
			void connectAndWait(MqttConnectionOptions options) {
				this.connectComplete(false, "tcp://localhost:1883");
			}
		};
		var callback = new RecordingCallback();
		try {
			handler.connect(callback);
			assertEquals(1, callback.connections);
			assertEquals(0, callback.failures);
		} finally {
			handler.disconnect();
		}
	}

	@Test
	public void testConnectCompleteAfterTimeoutNotifiesBridge() {
		var config = MyConfig.create().setReconnectDelayMs(60000).build();
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client") {
			@Override
			void connectAndWait(MqttConnectionOptions options) throws MqttException {
				throw new MqttException(32000); // Paho client timeout
			}
		};
		var callback = new RecordingCallback();
		try {
			handler.connect(callback);
			assertEquals(1, callback.failures);
			assertEquals(0, callback.connections);

			handler.connectComplete(false, "tcp://localhost:1883");
			assertEquals(1, callback.connections);
		} finally {
			handler.disconnect();
		}
	}

	@Test
	public void testConstructor() {
		var config = MyConfig.create() //
				.setId("mqtt0") //
				.setMqttVersion(MqttVersion.V5) //
				.setUri("tcp://localhost:1883") //
				.setClientId("test-client") //
				.setUsername("") //
				.setPassword("") //
				.setCleanSession(true) //
				.setKeepAliveInterval(60) //
				.build();

		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "test-client");

		assertNotNull(handler);
		assertFalse(handler.isConnected());
	}

	@Test
	public void testConstructorWithSsl() {
		var config = MyConfig.create() //
				.setId("mqtt0") //
				.setMqttVersion(MqttVersion.V5) //
				.setUri("ssl://localhost:8883") //
				.setClientId("test-client-ssl") //
				.build();

		var handler = new Mqtt5ConnectionHandler(config, "ssl://localhost:8883", "test-client-ssl");

		assertNotNull(handler);
		assertFalse(handler.isConnected());
	}

	@Test
	public void testIsConnectedWhenNotConnected() {
		var config = MyConfig.create().build();
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client");

		assertFalse(handler.isConnected());
	}

	@Test
	public void testPublishWhenNotConnected() throws Exception {
		var config = MyConfig.create().build();
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client");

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
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client");

		// Should not throw, just return early
		handler.subscribe("test/topic", QoS.AT_LEAST_ONCE, _ -> doNothing());

		assertFalse(handler.isConnected());
	}

	@Test
	public void testUnsubscribeWhenNotConnected() throws Exception {
		var config = MyConfig.create().build();
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client");

		var future = handler.unsubscribe("test/topic");

		// Should complete immediately without error
		assertNotNull(future);
		future.get(); // Should not throw
	}

	@Test
	public void testDisconnectWhenNotConnected() {
		var config = MyConfig.create().build();
		var handler = new Mqtt5ConnectionHandler(config, "tcp://localhost:1883", "client");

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
