package io.openems.common.jsonrpc.type;

import io.openems.common.jsonrpc.serialization.EmptyObject;
import io.openems.common.jsonrpc.serialization.EndpointRequestType;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.utils.JsonUtils;

public class LuoxGetFeedLimitationEndpoint
		implements EndpointRequestType<EmptyObject, LuoxGetFeedLimitationEndpoint.Response> {

	@Override
	public String getMethod() {
		return "getFeedLimitation";
	}

	@Override
	public JsonSerializer<EmptyObject> getRequestSerializer() {
		return EmptyObject.serializer();
	}

	@Override
	public JsonSerializer<Response> getResponseSerializer() {
		return Response.serializer();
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
