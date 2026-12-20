package io.openems.common.jsonrpc.request;

import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.utils.JsonUtils;

/**
 * JSON-RPC Request to create a rabot customer link (authorization url) at the
 * Backend, which holds the rabot partner credentials.
 *
 * <p>
 * Can be sent from EDGE -> BACKEND.
 *
 * <pre>
 * {
 *   "jsonrpc": "2.0",
 *   "id": "UUID",
 *   "method": "rabot/getCustomerLink",
 *   "params": {
 *     "redirectUrl": String
 *   }
 * }
 * </pre>
 */
public class RabotCustomerLinkRequest extends JsonrpcRequest {

	public static final String METHOD = "rabot/getCustomerLink";

	/**
	 * Creates a {@link RabotCustomerLinkRequest} from a generic
	 * {@link JsonrpcRequest}.
	 *
	 * @param request the incoming JsonrpcRequest
	 * @return the parsed RabotCustomerLinkRequest
	 * @throws OpenemsError.OpenemsNamedException if required params are missing
	 */
	public static RabotCustomerLinkRequest from(JsonrpcRequest request) throws OpenemsError.OpenemsNamedException {
		final var p = request.getParams();
		return new RabotCustomerLinkRequest(JsonUtils.getAsString(p, "redirectUrl"));
	}

	private final String redirectUrl;

	public RabotCustomerLinkRequest(String redirectUrl) {
		super(METHOD);
		this.redirectUrl = redirectUrl;
	}

	public String getRedirectUrl() {
		return this.redirectUrl;
	}

	@Override
	public JsonObject getParams() {
		return JsonUtils.buildJsonObject() //
				.addProperty("redirectUrl", this.redirectUrl) //
				.build();
	}
}
