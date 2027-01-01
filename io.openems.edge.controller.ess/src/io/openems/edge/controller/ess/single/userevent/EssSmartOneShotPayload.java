package io.openems.edge.controller.ess.single.userevent;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.userevent.UserEventPayload;

public record EssSmartOneShotPayload(EssOneShotDirection direction, int targetSoc)
		implements UserEventPayload<EssSmartOneShotPayload> {

	public static final String KEY = "SmartOneShot";

	public EssSmartOneShotPayload {
		if (direction != EssOneShotDirection.CHARGE) {
			throw new IllegalArgumentException("SmartOneShot currently only supports CHARGE, got: " + direction);
		}
		if (targetSoc < 0 || targetSoc > 100) {
			throw new IllegalArgumentException("SmartOneShot targetSoc must be between 0 and 100, got: " + targetSoc);
		}
	}

	/**
	 * Returns a {@link JsonSerializer} for {@link EssSmartOneShotPayload}.
	 *
	 * @return the created {@link JsonSerializer}
	 */
	public static JsonSerializer<EssSmartOneShotPayload> serializer() {
		return jsonObjectSerializer(EssSmartOneShotPayload.class, json -> {
			return new EssSmartOneShotPayload(//
					json.getEnum("direction", EssOneShotDirection.class), //
					json.getInt("targetSoc"));
		}, obj -> {
			return buildJsonObject() //
					.addProperty("class", KEY) //
					.addProperty("direction", obj.direction) //
					.addProperty("targetSoc", obj.targetSoc) //
					.build();
		});
	}
}
