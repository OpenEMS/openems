package io.openems.edge.controller.ess.single.userevent;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import java.util.Objects;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.userevent.UserEventPayload;

public record EssManualOneShotPayload(EssOneShotDirection direction, int power, int targetSoc)
		implements UserEventPayload<EssManualOneShotPayload> {

	public static final String KEY = "ManualOneShot";

	public EssManualOneShotPayload {
		Objects.requireNonNull(direction, "ManualOneShot direction must not be null");
		if (power <= 0) {
			throw new IllegalArgumentException("ManualOneShot power must be positive, got: " + power);
		}
		if (targetSoc < 0 || targetSoc > 100) {
			throw new IllegalArgumentException("ManualOneShot targetSoc must be between 0 and 100, got: " + targetSoc);
		}
	}

	/**
	 * Returns a {@link JsonSerializer} for {@link EssManualOneShotPayload}.
	 *
	 * @return the created {@link JsonSerializer}
	 */
	public static JsonSerializer<EssManualOneShotPayload> serializer() {
		return jsonObjectSerializer(EssManualOneShotPayload.class, json -> {
			return new EssManualOneShotPayload(//
					json.getEnum("direction", EssOneShotDirection.class), //
					json.getInt("power"), //
					json.getInt("targetSoc"));
		}, obj -> {
			return buildJsonObject() //
					.addProperty("class", KEY) //
					.addProperty("direction", obj.direction) //
					.addProperty("power", obj.power) //
					.addProperty("targetSoc", obj.targetSoc) //
					.build();
		});
	}
}
