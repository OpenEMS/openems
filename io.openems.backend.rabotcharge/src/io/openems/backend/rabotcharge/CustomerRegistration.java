package io.openems.backend.rabotcharge;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSource;
import io.openems.common.utils.BehaviorSubject;

/**
 * Registration of an edge to a rabot customer; the zone fallback uses an empty
 * number.
 */
public class CustomerRegistration {

	protected final String customerNumber;
	protected final BehaviorSubject<SyncableRabotPriceData> prices = new BehaviorSubject<>(null);

	protected final AtomicBoolean retryPending = new AtomicBoolean();
	// separate from retryPending, so a pending hourly retry cannot swallow the
	// short retry of an expired window
	protected final AtomicBoolean expiredWindowRetryPending = new AtomicBoolean();
	// scheduled window refresh at its end; the latest schedule wins
	protected final AtomicReference<ScheduledFuture<?>> windowRefresh = new AtomicReference<>();

	// pending poll; concurrent callers join it instead of starting duplicate
	// requests
	protected volatile CompletableFuture<?> inFlightPoll;
	protected volatile Instant lastPollSuccess;
	protected volatile String lastError;

	private volatile String contractNumber;
	private volatile PriceSource source;
	private volatile Instant windowFrom;
	private volatile Instant windowTo;
	private volatile boolean linked;

	CustomerRegistration(String customerNumber) {
		this.customerNumber = customerNumber;
	}

	String getContractNumber() {
		return this.contractNumber;
	}

	void setContractNumber(String contractNumber) {
		this.contractNumber = contractNumber;
	}

	Instant getWindowFrom() {
		return this.windowFrom;
	}

	void setWindowFrom(Instant windowFrom) {
		this.windowFrom = windowFrom;
	}

	Instant getWindowTo() {
		return this.windowTo;
	}

	void setWindowTo(Instant windowTo) {
		this.windowTo = windowTo;
	}

	boolean isLinked() {
		return this.linked;
	}

	PriceSource getSource() {
		return this.source;
	}

	void setSource(PriceSource source) {
		this.source = source;
	}

	void setLinked(boolean linked) {
		this.linked = linked;
	}
}