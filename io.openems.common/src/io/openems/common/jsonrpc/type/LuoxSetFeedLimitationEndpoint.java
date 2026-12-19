package io.openems.common.jsonrpc.type;

import io.openems.common.jsonrpc.serialization.EndpointRequestType;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.utils.JsonUtils;

public class LuoxSetFeedLimitationEndpoint
		implements EndpointRequestType<LuoxSetFeedLimitationEndpoint.Request, LuoxSetFeedLimitationEndpoint.Response> {

	@Override
	public String getMethod() {
		return "setFeedLimitation";
	}

	@Override
	public JsonSerializer<Request> getRequestSerializer() {
		return Request.serializer();
	}

	@Override
	public JsonSerializer<Response> getResponseSerializer() {
		return Response.serializer();
	}

	public record Request(LuoxFeedLimitation limitation) {

		/**
		 * Returns a {@link JsonSerializer} for a {@link Request}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<Request> serializer() {
			return JsonSerializerUtil.jsonObjectSerializer(Request.class, json -> {
				return new Request(json.getObject("limitation", LuoxFeedLimitation.serializer()));
			}, obj -> {
				return JsonUtils.buildJsonObject() //
						.add("limitation", LuoxFeedLimitation.serializer() //
								.serialize(obj.limitation())) //
						.build();
			});
		}

	}

	public record Response(LuoxFeedLimitation limitation) {

		/**
		 * Returns a {@link JsonSerializer} for a {@link Response}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<Response> serializer() {
			return JsonSerializerUtil.jsonObjectSerializer(Response.class, json -> {
				return new Response(json.getObjectOrNull("limitation", LuoxFeedLimitation.serializer()));
			}, obj -> {
				return JsonUtils.buildJsonObject() //
						.onlyIf(obj.limitation != null, b -> b.add("limitation", LuoxFeedLimitation.serializer() //
								.serialize(obj.limitation()))) //
						.build();
			});
		}

	}

}
