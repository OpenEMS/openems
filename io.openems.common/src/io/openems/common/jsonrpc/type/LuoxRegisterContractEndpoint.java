package io.openems.common.jsonrpc.type;

import io.openems.common.jsonrpc.serialization.EmptyObject;
import io.openems.common.jsonrpc.serialization.EndpointRequestType;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.utils.JsonUtils;

public class LuoxRegisterContractEndpoint
		implements EndpointRequestType<LuoxRegisterContractEndpoint.Request, EmptyObject> {
	public static final String METHOD = "luox/registerContract";

	@Override
	public String getMethod() {
		return METHOD;
	}

	@Override
	public JsonSerializer<Request> getRequestSerializer() {
		return Request.serializer();
	}

	@Override
	public JsonSerializer<EmptyObject> getResponseSerializer() {
		return EmptyObject.serializer();
	}

	public record Request(//
			String accessToken, //
			String contractId, //
			String componentId//
	) {
		/**
		 * Returns a {@link JsonSerializer} for a {@link Request}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<Request> serializer() {
			return JsonSerializerUtil.jsonObjectSerializer(Request.class, //
					json -> new Request(//
							json.getString("accessToken"), //
							json.getString("contractId"), //
							json.getString("componentId")//
					), obj -> JsonUtils.buildJsonObject() //
							.addProperty("accessToken", obj.accessToken()) //
							.addProperty("contractId", obj.contractId()) //
							.addProperty("componentId", obj.componentId()) //
							.build());
		}

	}

}
