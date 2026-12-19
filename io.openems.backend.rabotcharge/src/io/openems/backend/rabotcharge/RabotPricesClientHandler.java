package io.openems.backend.rabotcharge;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import io.openems.backend.common.edge.EdgeClient;
import io.openems.backend.common.jsonrpc.syncable.DynamicSyncableSubscriptionHandler;
import io.openems.common.function.Disposable;
import io.openems.common.jsonrpc.syncable.SyncableEntry;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;

// package-private for testing
class RabotPricesClientHandler extends DynamicSyncableSubscriptionHandler<SyncableRabotPriceData> {

	private final EdgeClient client;
	private final RabotChargeBackendApiImpl service;

	private Disposable subscription;
	// guarded by this handler's monitor (attachToRegistration/unsubscribe are
	// synchronized)
	private boolean disposed;

	protected RabotPricesClientHandler(//
			SyncableKey.RabotPrices key, //
			EdgeClient client, //
			RabotChargeBackendApiImpl service //
	) {
		super(key, service.sendExecutor, List.of(client));
		this.client = client;
		this.service = service;
	}

	@Override
	public void subscribe() {
		// register for change notifications before attaching, so a racing registration
		// cannot be
		// missed (onRegistrationChanged serializes with attachToRegistration on this
		// monitor)
		this.service.addHandler(this.client.getEdgeId(), this);

		this.attachToRegistration();
	}

	void onRegistrationChanged() {
		this.attachToRegistration();
	}

	private synchronized void attachToRegistration() {
		if (this.disposed) {
			// already unsubscribed (late notify): do not re-attach
			return;
		}
		if (this.subscription != null) {
			this.subscription.dispose();
			this.subscription = null;
		}
		this.service.lock.readLock().lock();
		try {
			var edgeRegistration = this.service.byEdgeId.get(this.client.getEdgeId());
			final var registration = edgeRegistration != null ? edgeRegistration : this.service.zoneFallback;
			if (edgeRegistration == null) {
				this.service.pollCustomer(registration, false);
			}

			final Consumer<SyncableRabotPriceData> listener = data -> {
				if (data != null) {
					this.onNewData(data);
				}
			};
			registration.prices.subscribe(listener);
			this.subscription = () -> registration.prices.unsubscribe(listener);
		} finally {
			this.service.lock.readLock().unlock();
		}
	}

	private void onNewData(SyncableRabotPriceData data) {
		this.value.setValue(new SyncableEntry<>(this.key, data, Instant.now()));
	}

	@Override
	public synchronized void unsubscribe() {
		this.disposed = true;
		if (this.subscription != null) {
			this.subscription.dispose();
			this.subscription = null;
		}
		this.service.removeHandler(this.client.getEdgeId(), this);
	}
}