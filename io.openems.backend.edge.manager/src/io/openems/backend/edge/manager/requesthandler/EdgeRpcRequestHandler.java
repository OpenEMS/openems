package io.openems.backend.edge.manager.requesthandler;

import java.util.concurrent.CompletableFuture;

import io.openems.backend.edge.manager.EdgeManagerImpl;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;

public interface EdgeRpcRequestHandler {

	/**
	 * Handles a {@link EdgeRpcRequest}.
	 *
	 * @param edgeManager    the {@link EdgeManagerImpl}
	 * @param edgeRpcRequest the {@link EdgeRpcRequest}
	 * @return a {@link CompletableFuture}, or null if not handled
	 * @throws OpenemsError.OpenemsNamedException if an error occurs while handling
	 *                                            the request
	 */
	CompletableFuture<? extends JsonrpcResponseSuccess> handleEdgeRpcRequest(//
			EdgeManagerImpl edgeManager, //
			EdgeRpcRequest edgeRpcRequest //
	) throws OpenemsError.OpenemsNamedException;

}
