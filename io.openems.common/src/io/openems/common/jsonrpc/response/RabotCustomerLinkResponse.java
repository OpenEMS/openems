package io.openems.common.jsonrpc.response;

import java.util.UUID;

import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.utils.JsonUtils;

/**
 * JSON-RPC Response for {@code rabot/getCustomerLink}, containing the rabot
 * authorization url the user should be redirected to.
 */
public class RabotCustomerLinkResponse extends JsonrpcResponseSuccess {

	/**
	 * Creates a {@link RabotCustomerLinkResponse} from a generic
	 * {@link JsonrpcResponseSuccess}.
	 *
	 * @param r the generic response
	 * @return the parsed response
	 */
	public static RabotCustomerLinkResponse from(JsonrpcResponseSuccess r) throws OpenemsNamedException {
		return new RabotCustomerLinkResponse(r.getId(), JsonUtils.getAsString(r.getResult(), "authorizationUrl"));
	}

	private final String authorizationUrl;

	public RabotCustomerLinkResponse(UUID id, String authorizationUrl) {
		super(id);
		this.authorizationUrl = authorizationUrl;
	}

	public String getAuthorizationUrl() {
		return this.authorizationUrl;
	}

	@Override
	public JsonObject getResult() {
		return JsonUtils.buildJsonObject() //
				.addProperty("authorizationUrl", this.authorizationUrl) //
				.build();
	}
}
