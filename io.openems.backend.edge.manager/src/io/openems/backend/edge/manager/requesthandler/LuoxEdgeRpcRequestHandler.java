package io.openems.backend.edge.manager.requesthandler;

import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.concurrent.CompletableFuture;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.backend.edge.manager.EdgeManagerImpl;
import io.openems.backend.luox.api.LuoxBackendApi;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.type.LuoxRegisterContractEndpoint;

@Component
public class LuoxEdgeRpcRequestHandler implements EdgeRpcRequestHandler {

	@Reference(cardinality = OPTIONAL, policy = DYNAMIC, policyOption = GREEDY)
	protected volatile LuoxBackendApi luoxBackendApi;

	@Override
	public CompletableFuture<? extends JsonrpcResponseSuccess> handleEdgeRpcRequest(EdgeManagerImpl edgeManager,
			EdgeRpcRequest edgeRpcRequest) throws OpenemsError.OpenemsNamedException {

		final var edgeId = edgeRpcRequest.getEdgeId();
		final var request = edgeRpcRequest.getPayload();
		return switch (request.getMethod()) {
		case LuoxRegisterContractEndpoint.METHOD -> //
			this.handleRegisterLuoxContractRequest(request, edgeId);
		default -> null;
		};
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleRegisterLuoxContractRequest(
			JsonrpcRequest request, String edgeId) throws OpenemsException {
		final var requestParsed = LuoxRegisterContractEndpoint.Request.serializer().deserialize(request.getParams());

		final var luoxBackend = this.luoxBackendApi;
		if (luoxBackend == null) {
			throw new OpenemsException("Luox backend is not configured");
		}
		return luoxBackend.registerContract(requestParsed, edgeId)
				.thenApply(_ -> new GenericJsonrpcResponseSuccess(request.getId()));
	}

}
