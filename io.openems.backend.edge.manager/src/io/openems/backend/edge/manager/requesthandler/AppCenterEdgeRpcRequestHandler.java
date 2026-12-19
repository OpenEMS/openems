package io.openems.backend.edge.manager.requesthandler;

import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.concurrent.CompletableFuture;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.backend.common.metadata.AppCenterHandler;
import io.openems.backend.common.metadata.AppCenterMetadata;
import io.openems.backend.edge.manager.EdgeManagerImpl;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.AppCenterRequest;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;

@Component
public class AppCenterEdgeRpcRequestHandler implements EdgeRpcRequestHandler {

	@Reference(cardinality = OPTIONAL, policy = DYNAMIC, policyOption = GREEDY)
	private volatile AppCenterMetadata.EdgeData appCenterMetadata;

	@Override
	public CompletableFuture<? extends JsonrpcResponseSuccess> handleEdgeRpcRequest(EdgeManagerImpl edgeManager,
			EdgeRpcRequest edgeRpcRequest) throws OpenemsError.OpenemsNamedException {

		final var edgeId = edgeRpcRequest.getEdgeId();
		final var request = edgeRpcRequest.getPayload();
		return switch (request.getMethod()) {
		case AppCenterRequest.METHOD -> //
			AppCenterHandler.handleEdgeRequest(this.appCenterMetadata, AppCenterRequest.from(request), edgeId);
		default -> null;
		};
	}

}
