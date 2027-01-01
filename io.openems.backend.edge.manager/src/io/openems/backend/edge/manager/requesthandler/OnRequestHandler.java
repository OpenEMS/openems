package io.openems.backend.edge.manager.requesthandler;

import static org.osgi.service.component.annotations.ReferenceCardinality.MULTIPLE;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.backend.common.edge.subscription.SubscriptionManager;
import io.openems.backend.common.jsonrpc.syncable.SyncableSubscriptionKey;
import io.openems.backend.common.jsonrpc.syncable.SyncableUtils;
import io.openems.backend.common.metadata.Metadata;
import io.openems.backend.edge.manager.EdgeManagerImpl;
import io.openems.backend.metrics.prometheus.PrometheusMetrics;
import io.openems.backend.oauthregistry.OAuthRegistry;
import io.openems.backend.oauthregistry.OAuthRegistryRequestHandler;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.request.OAuthRegistryRequest;
import io.openems.common.jsonrpc.request.SyncableSubscribeRequest;
import io.openems.common.jsonrpc.request.SyncableUnsubscribeRequest;
import io.openems.common.jsonrpc.response.EdgeRpcResponse;
import io.openems.common.jsonrpc.response.SyncableSubscribeResponse;
import io.openems.common.jsonrpc.syncable.SyncableProviderType;
import io.openems.common.jsonrpc.type.CheckSetupPassword;
import io.openems.common.websocket.OnRequest;

@Component(service = OnRequestHandler.class)
public class OnRequestHandler {

	@Reference
	private OAuthRegistry oAuthRegistry;

	@Reference
	private Metadata metadata;

	@Reference
	private SubscriptionManager subscriptionManager;

	@Reference(cardinality = MULTIPLE, policy = DYNAMIC, policyOption = GREEDY)
	private volatile List<EdgeRpcRequestHandler> edgeRpcRequestHandlers = new CopyOnWriteArrayList<>();

	@Activate
	public OnRequestHandler() {
		// empty
	}

	public OnRequest withParams(EdgeManagerImpl edgeManager, String name) {
		return (_, jsonrpcRequest) -> this.apply(edgeManager, name, jsonrpcRequest);
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> apply(EdgeManagerImpl edgeManager, String name,
			JsonrpcRequest request) throws OpenemsNamedException {
		final var timer = PrometheusMetrics.WEBSOCKET_REQUEST.labelValues(name, request.getFullyQualifiedMethod())
				.startTimer();
		try {
			final var response = switch (request.getMethod()) {
			case EdgeRpcRequest.METHOD //
				-> this.handleEdgeRpcRequest(edgeManager, EdgeRpcRequest.from(request));
			default //
				-> throw OpenemsError.JSONRPC_UNHANDLED_METHOD.exception(request.getMethod());
			};

			return response.whenComplete((_, _) -> {
				timer.close();
			});
		} catch (Exception e) {
			timer.close();
			throw e;
		}
	}

	/**
	 * Handles a {@link EdgeRpcRequest}.
	 *
	 * @param edgeManager    the {@link EdgeManagerImpl}
	 * @param edgeRpcRequest the {@link EdgeRpcRequest}
	 * @return a {@link CompletableFuture}
	 */
	private CompletableFuture<? extends JsonrpcResponseSuccess> handleEdgeRpcRequest(EdgeManagerImpl edgeManager,
			EdgeRpcRequest edgeRpcRequest) throws OpenemsNamedException {
		final var edgeId = edgeRpcRequest.getEdgeId();
		final var request = edgeRpcRequest.getPayload();

		CompletableFuture<? extends JsonrpcResponseSuccess> resultFuture = switch (request.getMethod()) {
		case CheckSetupPassword.METHOD -> //
			this.handleCheckSetupPasswordRequest(edgeId, request);
		case OAuthRegistryRequest.METHOD -> //
			OAuthRegistryRequestHandler.handleRequest(this.oAuthRegistry, OAuthRegistryRequest.from(request));
		case SyncableSubscribeRequest.METHOD -> //
			this.handleSyncableSubscribe(edgeManager, SyncableSubscribeRequest.from(request), edgeId);
		case SyncableUnsubscribeRequest.METHOD -> //
			this.handleSyncableUnsubscribe(edgeManager, SyncableUnsubscribeRequest.from(request), edgeId);

		default -> {
			for (final var handler : this.edgeRpcRequestHandlers) {
				final var result = handler.handleEdgeRpcRequest(edgeManager, edgeRpcRequest);
				if (result != null) {
					yield result;
				}
			}
			yield CompletableFuture.failedFuture(OpenemsError.JSONRPC_UNHANDLED_METHOD.exception(request.getMethod()));
		}
		};

		// Wrap reply in EdgeRpcResponse
		var result = new CompletableFuture<EdgeRpcResponse>();
		resultFuture.whenComplete((r, ex) -> {
			if (ex != null) {
				result.completeExceptionally(ex);
			} else if (r != null) {
				result.complete(new EdgeRpcResponse(edgeRpcRequest.getId(), r));
			} else {
				result.completeExceptionally(
						new OpenemsNamedException(OpenemsError.JSONRPC_UNHANDLED_METHOD, request.getMethod()));
			}
		});
		return result;
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleCheckSetupPasswordRequest(String edgeId,
			JsonrpcRequest requestRaw) {
		final var request = CheckSetupPassword.Request.serializer().deserialize(requestRaw.getParams());

		return this.metadata.getEdgeBySetupPassword(request.setupPassword()) //
				.map(t -> {
					if (!t.getId().equals(edgeId)) {
						return null;
					}

					return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(requestRaw.getId()));
				}) //
				.orElseGet(() -> CompletableFuture.failedFuture(
						new OpenemsNamedException(OpenemsError.COMMON_AUTHENTICATION_FAILED, requestRaw.getMethod())));
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleSyncableSubscribe(EdgeManagerImpl edgeManager,
			SyncableSubscribeRequest request, String edgeId) throws OpenemsException {

		if (request.getKey().getProviderType() != SyncableProviderType.BACKEND) {
			throw new OpenemsException("SyncableSubscribeRequest is only allowed for providerType BACKEND, but got: "
					+ request.getKey().getProviderType());
		}

		final var edgeClient = edgeManager.getEdgeClientForEdgeId(edgeId);
		if (edgeClient == null) {
			throw new OpenemsException("Can't find edge client for edgeid " + edgeId);
		}

		var subscription = this.subscriptionManager.subscribe(new SyncableSubscriptionKey(request.getKey()),
				edgeClient);
		var entry = SyncableUtils.getSyncableEntryBySubscription(subscription);
		if (entry == null) {
			return CompletableFuture.completedFuture(new SyncableSubscribeResponse(request.getId(), null));
		}

		return entry.waitForNonNullValue(Duration.ofSeconds(60))
				.thenApply(e -> new SyncableSubscribeResponse(request.getId(), e));
	}

	private CompletableFuture<? extends JsonrpcResponseSuccess> handleSyncableUnsubscribe(EdgeManagerImpl edgeManager,
			SyncableUnsubscribeRequest request, String edgeId) throws OpenemsException {

		if (request.getKey().getProviderType() != SyncableProviderType.BACKEND) {
			throw new OpenemsException("SyncableUnsubscribeRequest is only allowed for providerType BACKEND, but got: "
					+ request.getKey().getProviderType());
		}

		final var edgeClient = edgeManager.getEdgeClientForEdgeId(edgeId);
		if (edgeClient != null) {
			this.subscriptionManager.unsubscribe(new SyncableSubscriptionKey(request.getKey()), edgeClient);
		}

		return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
	}

}
