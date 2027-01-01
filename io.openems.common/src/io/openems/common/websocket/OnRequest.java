package io.openems.common.websocket;

import static java.util.concurrent.CompletableFuture.completedFuture;

import java.util.concurrent.CompletableFuture;

import org.java_websocket.WebSocket;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsRuntimeException;
import io.openems.common.exceptions.SensitiveRuntimeException;
import io.openems.common.function.ThrowingBiFunction;
import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcResponseError;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;

@FunctionalInterface
public interface OnRequest extends
		ThrowingBiFunction<WebSocket, JsonrpcRequest, CompletableFuture<? extends JsonrpcResponseSuccess>, OpenemsNamedException> {

	public static final OnRequest NO_OP = (_, request) -> {
		return completedFuture(new GenericJsonrpcResponseSuccess(request.id));
	};

	/**
	 * Handle a JSON-RPC Request, receive a JSON-RPC Response via callback.
	 *
	 * @param ws      the {@link WebSocket}
	 * @param request the JSON-RPC Request
	 * @return the JSON-RPC Success Response Future
	 * @throws OpenemsNamedException on error
	 */
	public CompletableFuture<? extends JsonrpcResponseSuccess> apply(WebSocket ws, JsonrpcRequest request)
			throws OpenemsNamedException;

	/**
	 * Build a JSON-RPC Error Response from a Throwable and the original Request.
	 *
	 * @param error   the Throwable that caused the error
	 * @param request the original JSON-RPC Request
	 * @return the JSON-RPC Error Response
	 */
	public default JsonrpcResponseError buildErrorResponse(Throwable error, JsonrpcRequest request) {
		return switch (error) {
		case SensitiveRuntimeException ex -> {
			var sanitizedException = ex.getSanitizedException();
			if (sanitizedException == null) {
				sanitizedException = OpenemsError.INTERNAL_SERVER_ERROR.exception();
			}
			yield new JsonrpcResponseError(request.getId(), sanitizedException);
		}
		case OpenemsNamedException ex //
			-> new JsonrpcResponseError(request.getId(), ex);
		case OpenemsError.OpenemsNamedRuntimeException ex //
			-> new JsonrpcResponseError(request.getId(), ex);
		case OpenemsRuntimeException ex //
			-> new JsonrpcResponseError(request.getId(), ex.getMessage());
		default //
			-> new JsonrpcResponseError(request.getId(), error.getMessage());
		};
	}

}
