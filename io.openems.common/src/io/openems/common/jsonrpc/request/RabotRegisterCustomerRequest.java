package io.openems.common.jsonrpc.request;

import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.utils.JsonUtils;

/**
 * JSON-RPC Request for registering a rabot customer number mapping to the
 * requesting edge.
 *
 * <p>
 * Can be sent from EDGE -> BACKEND. An empty customerNumber unregisters the
 * mapping.
 *
 * <pre>
 * {
 *   "jsonrpc": "2.0",
 *   "id": "UUID",
 *   "method": "rabot/registerCustomer",
 *   "params": {
 *     "customerNumber": String,
 *     "customerToken": String (optional)
 *   }
 * }
 * </pre>
 */
public class RabotRegisterCustomerRequest extends JsonrpcRequest {

	public static final String METHOD = "rabot/registerCustomer";

	/**
	 * Creates a {@link RabotRegisterCustomerRequest} from a generic
	 * {@link JsonrpcRequest} by deserializing the payload.
	 *
	 * @param request the incoming JsonrpcRequest
	 * @return the parsed RabotRegisterCustomerRequest
	 * @throws OpenemsError.OpenemsNamedException if required params are missing or
	 *                                            the entry cannot be deserialized
	 */
	public static RabotRegisterCustomerRequest from(JsonrpcRequest request) throws OpenemsError.OpenemsNamedException {
		final var p = request.getParams();
		return new RabotRegisterCustomerRequest(//
				JsonUtils.getAsString(p, "customerNumber"), //
				JsonUtils.getAsOptionalString(p, "customerToken").orElse(null) //
		);
	}

	private final String customerNumber;
	private final String customerToken;

	public RabotRegisterCustomerRequest(String customerNumber) {
		this(customerNumber, null);
	}

	public RabotRegisterCustomerRequest(String customerNumber, String customerToken) {
		super(METHOD);
		this.customerNumber = customerNumber;
		this.customerToken = customerToken;
	}

	public String getCustomerNumber() {
		return this.customerNumber;
	}

	public String getCustomerToken() {
		return this.customerToken;
	}

	@Override
	public JsonObject getParams() {
		return JsonUtils.buildJsonObject() //
				.addProperty("customerNumber", this.customerNumber) //
				.addPropertyIfNotNull("customerToken", this.customerToken) //
				.build();
	}
}
