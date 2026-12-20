package io.openems.common.jsonrpc.response;

import java.util.UUID;

import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.utils.JsonUtils;

/**
 * JSON-RPC Response for {@code rabot/registerCustomer}, carrying the
 * backend-issued customer token when one was minted.
 */
public class RabotRegisterCustomerResponse extends JsonrpcResponseSuccess {

	/**
	 * Creates a {@link RabotRegisterCustomerResponse} from a generic
	 * {@link JsonrpcResponseSuccess}.
	 *
	 * @param r the generic response
	 * @return the parsed response
	 */
	public static RabotRegisterCustomerResponse from(JsonrpcResponseSuccess r) throws OpenemsNamedException {
		return new RabotRegisterCustomerResponse(r.getId(),
				JsonUtils.getAsOptionalString(r.getResult(), "token").orElse(null));
	}

	private final String token;

	public RabotRegisterCustomerResponse(UUID id, String token) {
		super(id);
		this.token = token;
	}

	public String getToken() {
		return this.token;
	}

	@Override
	public JsonObject getResult() {
		return JsonUtils.buildJsonObject() //
				.addPropertyIfNotNull("token", this.token) //
				.build();
	}
}
