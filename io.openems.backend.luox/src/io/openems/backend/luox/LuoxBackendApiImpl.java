package io.openems.backend.luox;

import java.net.MalformedURLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonObject;

import io.openems.backend.common.edge.EdgeClient;
import io.openems.backend.common.edge.EdgeManager;
import io.openems.backend.common.edge.subscription.SubscriptionHandler;
import io.openems.backend.common.edge.subscription.SubscriptionHandlerFactory;
import io.openems.backend.common.edge.subscription.SubscriptionKey;
import io.openems.backend.common.edge.subscription.SubscriptionManager;
import io.openems.backend.common.jsonrpc.syncable.DynamicSyncableSubscriptionHandler;
import io.openems.backend.common.jsonrpc.syncable.SyncableSubscriptionKey;
import io.openems.backend.common.metadata.User;
import io.openems.backend.luox.api.LuoxBackendApi;
import io.openems.backend.metrics.prometheus.DebugExecutor;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.function.Disposable;
import io.openems.common.jsonrpc.serialization.EmptyObject;
import io.openems.common.jsonrpc.syncable.SyncableEntry;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableLuoxControlData;
import io.openems.common.jsonrpc.type.LuoxFeedLimitation;
import io.openems.common.jsonrpc.type.LuoxGetFeedLimitationEndpoint;
import io.openems.common.jsonrpc.type.LuoxRegisterContractEndpoint;
import io.openems.common.jsonrpc.type.LuoxSetFeedLimitationEndpoint;
import io.openems.common.logger.DebugLoggable;
import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.utils.ArrayUtils;
import io.openems.common.utils.BehaviorSubject;
import io.openems.common.utils.FunctionUtils;
import io.openems.common.utils.ThrottledLoopExecutor;

@Designate(ocd = LuoxBackendApiConfig.class)
@Component(//
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE, //
		name = "Direct.LUOX" //
)
public class LuoxBackendApiImpl implements LuoxBackendApi, DebugLoggable {

	private static final String ID = "luox0";
	private static final User SYSTEM_USER = new User("system", "system", "", Language.DEFAULT, Role.ADMIN, true,
			new JsonObject());

	private final SubscriptionManager subscriptionManager;
	private final LuoxPowerMeasurementProvider measurementProvider;
	private final EdgeManager edgeManager;
	private final ThrottledLoopExecutor sendExecutor;
	private final LuoxHandlerFactory luoxHandlerFactory;
	private final LuoxTokenValidator luoxTokenValidator;

	private record EdgeData(String edgeId, String componentId) {
	}

	private record ContractEdgeData(UserContract contract, BehaviorSubject<EdgeData> contractChanged) {

		private ContractEdgeData(//
				UserContract contract, //
				EdgeData contractChanged //
		) {
			this(contract, new BehaviorSubject<>(contractChanged));
		}

		public void setEdgeData(EdgeData edgeData) {
			this.contractChanged.setValue(edgeData);
		}

	}

	private final ReadWriteLock updateLock = new ReentrantReadWriteLock();
	private final Map<UserContract, ContractEdgeData> feedLimitationByContract = new ConcurrentHashMap<>();
	private final Map</* edgeId */ String, ContractEdgeData> feedLimitationByEdgeId = new HashMap<>();

	private final DebugExecutor taskExecutor;

	@VisibleForTesting
	LuoxBackendApiImpl(//
			SubscriptionManager subscriptionManager, //
			LuoxPowerMeasurementProvider measurementProvider, //
			EdgeManager edgeManager, //
			DebugExecutor taskExecutor, //
			LuoxTokenValidator luoxTokenValidator //
	) {
		this.subscriptionManager = subscriptionManager;
		this.measurementProvider = measurementProvider;
		this.edgeManager = edgeManager;
		this.sendExecutor = new ThrottledLoopExecutor("Luox-SendExecutor", FunctionUtils::doNothing);
		this.taskExecutor = taskExecutor;
		this.luoxTokenValidator = luoxTokenValidator;

		this.luoxHandlerFactory = new LuoxHandlerFactory();
		this.subscriptionManager.registerHandlerFactory(this.luoxHandlerFactory);
	}

	@Activate
	public LuoxBackendApiImpl(//
			@Reference SubscriptionManager subscriptionManager, //
			@Reference LuoxPowerMeasurementProvider measurementProvider, //
			@Reference EdgeManager edgeManager, //
			LuoxBackendApiConfig config //
	) throws MalformedURLException {
		this(subscriptionManager, measurementProvider, edgeManager,
				// TODO do not cache virtual threads
				new DebugExecutor(ID,
						Executors.newFixedThreadPool(config.taskPoolSize(),
								Thread.ofVirtual().name("Luox.Task-%d").factory())),
				new LuoxTokenValidator(config.luoxIssuerUrl(), config.luoxCertsUrl()));
	}

	@Deactivate
	public void deactivate() {
		this.subscriptionManager.unregisterHandlerFactory(this.luoxHandlerFactory);
		this.sendExecutor.dispose();
		this.taskExecutor.shutdown();
	}

	@Override
	public CompletableFuture<FeedLimitation> sendFeedLimitation(FeedLimitationRequest limitationRequest) {
		final var start = Instant.now();
		return this.getEdgeDataForContract(limitationRequest.contract()) //
				.thenCompose(edgeData -> this.edgeManager
						.sendComponentRequest(edgeData.edgeId, SYSTEM_USER, Role.ADMIN,
								new LuoxSetFeedLimitationEndpoint(), edgeData.componentId,
								new LuoxSetFeedLimitationEndpoint.Request(
										new LuoxFeedLimitation(limitationRequest.limitation().remainingFeed(),
												limitationRequest.limitation().remainingFeedDno(), start)))
						.thenApply(response -> toFeedLimitation(response.limitation())));
	}

	@Override
	public CompletableFuture<FeedLimitation> fetchFeedLimitation(UserContract contract) {
		return this.getEdgeDataForContract(contract)
				.thenCompose(edgeData -> this.edgeManager
						.sendComponentRequest(edgeData.edgeId, SYSTEM_USER, Role.ADMIN,
								new LuoxGetFeedLimitationEndpoint(), edgeData.componentId, EmptyObject.INSTANCE)
						.thenApply(response -> toFeedLimitation(response.limitation())));
	}

	private static FeedLimitation toFeedLimitation(LuoxFeedLimitation limitation) {
		if (limitation == null) {
			return new FeedLimitation(100, null);
		}
		return new FeedLimitation(limitation.remainingFeed(), limitation.remainingFeedDno());
	}

	private CompletableFuture<EdgeData> getEdgeDataForContract(UserContract contract) {
		final var subscription = this.feedLimitationByContract.get(contract);
		if (subscription == null) {
			return CompletableFuture.failedFuture(new IllegalStateException("No active feed limitation available"));
		}
		final var edgeData = subscription.contractChanged.getValue();
		if (edgeData == null) {
			return CompletableFuture.failedFuture(new IllegalStateException("No edge available for this contract"));
		}
		return CompletableFuture.completedFuture(edgeData);
	}

	@Override
	public CompletableFuture<Measurements> fetchMeasurements(UserContract contract) {
		return this.taskExecutor.submit("fetchMeasurements", () -> {
			final var data = this.feedLimitationByContract.get(contract);
			if (data == null) {
				throw new Exception("Measurements not available for " + contract);
			}
			final var edgeData = data.contractChanged.getValue();
			if (edgeData == null) {
				throw new Exception("Measurements not available for " + data);
			}
			return this.measurementProvider.getMeasurements(edgeData.edgeId);
		});
	}

	@Override
	public CompletableFuture<Void> registerContract(LuoxRegisterContractEndpoint.Request request, String edgeId) {
		return this.taskExecutor.submit("registerContract", () -> {
			final var token = this.luoxTokenValidator.validateAndGetToken(request.accessToken());

			final var customerId = token.getClaim("customer_id").asString();

			final var producerContractIds = token.getClaim("producer_contract_ids").asArray(String.class);
			final var consumerContractIds = token.getClaim("consumer_contract_ids").asArray(String.class);

			if (!(ArrayUtils.containsIgnoreNull(producerContractIds, request.contractId())
					|| ArrayUtils.containsIgnoreNull(consumerContractIds, request.contractId()))) {
				throw new OpenemsException("Contract is not part of token!");
			}

			final var contract = new UserContract(customerId, request.contractId());

			this.updateLock.writeLock().lock();
			try {
				final var edgeData = new EdgeData(edgeId, request.componentId());
				final var contractData = this.feedLimitationByContract.computeIfAbsent(contract,
						_ -> new ContractEdgeData(contract, edgeData));

				final var activeEdgeData = contractData.contractChanged.getValue();
				if (!Objects.equals(activeEdgeData, edgeData)) {
					this.feedLimitationByEdgeId.remove(activeEdgeData.edgeId);

					contractData.setEdgeData(edgeData);
				}
				this.feedLimitationByEdgeId.put(edgeId, contractData);
			} finally {
				this.updateLock.writeLock().unlock();
			}
		});
	}

	private class LuoxHandlerFactory implements SubscriptionHandlerFactory {

		@Override
		public boolean isHandling(SubscriptionKey key) {
			return key instanceof SyncableSubscriptionKey(SyncableKey<?> syncableKey)
					&& syncableKey instanceof SyncableKey.LuoxControl;
		}

		@Override
		public SubscriptionHandler createGlobalHandler(SubscriptionKey key, SubscriptionManager subscriptionManager) {
			// Can be created if we want some things to happen when at least one edge
			// subscribes to luox.
			return null;
		}

		@Override
		public ClientHandlerFactory createClientHandlerFactory(//
				SubscriptionKey key, //
				SubscriptionHandler globalHandler, //
				SubscriptionManager subscriptionManager //
		) {
			final var syncableKey = (SyncableKey.LuoxControl) ((SyncableSubscriptionKey) key).syncableKey();
			return client -> new LuoxClientHandler(syncableKey, client, LuoxBackendApiImpl.this);
		}
	}

	private static class LuoxClientHandler extends DynamicSyncableSubscriptionHandler<SyncableLuoxControlData> {

		private final Logger log = LoggerFactory.getLogger(LuoxClientHandler.class);

		private final SyncableKey.LuoxControl syncableKey;
		private final EdgeClient client;
		private final EdgeData edgeData;
		private final LuoxBackendApiImpl service;
		private Disposable subscription;

		protected LuoxClientHandler(//
				SyncableKey.LuoxControl key, //
				EdgeClient client, //
				LuoxBackendApiImpl service //
		) {
			super(key, service.sendExecutor, List.of(client));
			this.syncableKey = key;
			this.client = client;
			this.edgeData = new EdgeData(client.getEdgeId(), key.componentId());
			this.service = service;
		}

		@Override
		public void subscribe() {
			this.subscription = this.subscribeEdge();
		}

		private Disposable subscribeEdge() {
			this.log.info("Subscribing client {} from luox control", this.client.getEdgeIdString());
			this.service.updateLock.readLock().lock();
			try {
				final var edgeLimitation = this.service.feedLimitationByEdgeId.get(this.client.getEdgeId());
				if (edgeLimitation == null) {
					this.onNewData(new SyncableLuoxControlData.NoContractMapping());
					return FunctionUtils::doNothing;
				}

				final Consumer<EdgeData> listener = newEdgeData -> {
					if (!Objects.equals(newEdgeData, this.edgeData)) {
						this.unsubscribe();
						this.onNewData(new SyncableLuoxControlData.ContractMappingGone());
					}
				};
				this.onNewData(new SyncableLuoxControlData.ContractMappingSet());
				edgeLimitation.contractChanged.subscribe(listener);
				return () -> edgeLimitation.contractChanged.unsubscribe(listener);
			} finally {
				this.service.updateLock.readLock().unlock();
			}

		}

		private void onNewData(SyncableLuoxControlData data) {
			this.value.setValue(new SyncableEntry<>(this.syncableKey, data, Instant.now()));
		}

		@Override
		public void unsubscribe() {
			this.log.info("Unsubscribing client {} from luox control", this.client.getEdgeIdString());
			if (this.subscription != null) {
				this.subscription.dispose();
				this.subscription = null;
			}
		}

		@Override
		public String toString() {
			return "LuoxClientHandler{" + "client=" + this.client.getEdgeIdString() + '}';
		}
	}

	@Override
	public String debugLog() {
		return "[LUOX] byContract=" + this.feedLimitationByContract + ", byEdgeId=" + this.feedLimitationByEdgeId;
	}

}
