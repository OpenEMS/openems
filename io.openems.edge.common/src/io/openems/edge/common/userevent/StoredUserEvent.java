package io.openems.edge.common.userevent;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;

import com.google.gson.JsonObject;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.serialization.JsonSerializer;

/**
 * Represents a user event that has been stored in the system. This class
 * encapsulates the details of a user event, including its payload and
 * associated metadata.
 */
public class StoredUserEvent {
	private final JSCalendar.Task<GenericPayload> task;

	public StoredUserEvent(JSCalendar.Task<GenericPayload> task) {
		this.task = task;
	}

	public JSCalendar.Task<GenericPayload> getTask() {
		return this.task;
	}

	/**
	 * Decodes the payload of the stored user event using the provided serializer.
	 *
	 * @param <PAYLOAD>  The type of the payload to be decoded.
	 * @param serializer The serializer used to deserialize the payload.
	 * @return The decoded payload of the stored user event.
	 */
	public <PAYLOAD> PAYLOAD decodePayload(JsonSerializer<PAYLOAD> serializer) {
		return serializer.deserialize(this.task.payload().object());
	}

	public record GenericPayload(String type, JsonObject object) {

		public static JsonSerializer<GenericPayload> serializer() {
			return jsonObjectSerializer(json -> {
				return new GenericPayload(json.getString("class"), json.get());
			}, obj -> obj.object);
		}

		/**
		 * Creates a GenericPayload instance from the given key and payload using the
		 * provided serializer. This method serializes the payload into a JsonObject and
		 * constructs a GenericPayload with the specified key.
		 *
		 * @param <T>        The type of the payload to be serialized.
		 * @param key        The key associated with the payload.
		 * @param payload    The payload to be serialized.
		 * @param serializer The serializer used to serialize the payload.
		 * @return A new GenericPayload instance containing the serialized payload and
		 *         its associated key.
		 */
		public static <T extends UserEventPayload<?>> GenericPayload byPayload(String key, T payload,
				JsonSerializer<T> serializer) {
			return new GenericPayload(key, (JsonObject) serializer.serialize(payload));
		}

	}
}
