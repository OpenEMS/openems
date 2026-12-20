package io.openems.backend.rabotcharge;

import static io.openems.common.utils.ThreadPoolUtils.shutdownAndAwaitTermination;
import static java.util.stream.Collectors.joining;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonElement;

import io.openems.backend.common.edge.subscription.SubscriptionHandler;
import io.openems.backend.common.edge.subscription.SubscriptionHandlerFactory;
import io.openems.backend.common.edge.subscription.SubscriptionKey;
import io.openems.backend.common.edge.subscription.SubscriptionManager;
import io.openems.backend.common.jsonrpc.syncable.SyncableSubscriptionKey;
import io.openems.backend.metrics.prometheus.DebugExecutor;
import io.openems.backend.rabotcharge.api.RabotChargeBackendApi;
import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.BridgeHttpFactory;
import io.openems.common.bridge.http.api.HttpAuthorization;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpHeader;
import io.openems.common.bridge.http.api.HttpMediaType;
import io.openems.common.bridge.http.api.HttpMethod;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.api.UrlBuilder;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSlot;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSource;
import io.openems.common.logger.DebugLoggable;
import io.openems.common.types.HttpStatus;
import io.openems.common.utils.FunctionUtils;
import io.openems.common.utils.JsonUtils;
import io.openems.common.utils.StringUtils;
import io.openems.common.utils.ThrottledLoopExecutor;

/**
 * Backend-side rabot.charge connection. Holds the partner credentials, polls
 * the day-ahead prices and pushes them to the Edges, and manages the
 * customer-to-edge registrations.
 *
 * <p>
 * Trust model of the customer link flow: the cleartext registration is bound to
 * the rabot OAuth consent. The nonce of a started link flow is sent to rabot as
 * {@code externalCustomerId} and stored as {@code externalIdentifier} of the
 * customer once the consent is granted; resolving it back yields the customer
 * number, so the number claimed by the edge is ignored. Rabot exposes no other
 * way to prove a link ({@code relations} is a plain {@code ["Linked"]}). The
 * edgeId is taken from the trusted relaying Backend Edge Server and
 * deliberately not validated against the websocket connection (the edge-id sync
 * of a connection is not instant).
 */
@Designate(ocd = RabotChargeBackendApiConfig.class)
@Component(//
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE, //
		name = "Direct.RABOT" //
)
public class RabotChargeBackendApiImpl implements RabotChargeBackendApi, DebugLoggable {

	private static final String ID = "rabotcharge0";
	private static final ZoneId RABOT_ZONE = ZoneId.of("Europe/Berlin");

	// the rabot day-ahead API delivers 15-minute slots
	private static final Duration SLOT_DURATION = Duration.ofMinutes(15);
	private static final String SCOPE_PARTNER = "api:partner";
	private static final Duration TOKEN_EXPIRY_SAFETY_MARGIN = Duration.ofSeconds(60);
	private static final DateTimeFormatter URL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	// variable cost fields of the costs endpoint (gross Cent/kWh)
	private static final String[] COST_FIELDS = { "variableGridFee", "concessionFee", "kwkgFee", "electricityTax",
			"offshoreFee", "p19Fee", "exchangeFee", "guaranteeOfOrigin", "variableServiceFee" };

	// rabot's link lives ~10 min; a slightly longer TTL tolerates a consent
	// redeemed late
	private static final Duration LINK_FLOW_TTL = Duration.ofMinutes(15);

	// rabot /customers page size; the paging offset advances by exactly this value
	private static final int CUSTOMERS_PAGE_SIZE = 100;

	// failed polls and published-late slots are retried hourly
	private static final Duration RETRY_DELAY = Duration.ofHours(1);

	// an expired price window is retried on the slot cadence: the api publishes the
	// next quarter soon, and until then the pushed prices end in the past
	private static final Duration EXPIRED_WINDOW_RETRY_DELAY = SLOT_DURATION;

	// linked customer numbers cached briefly, so reconnecting edges share a single
	// paging run
	private static final Duration LINKED_CUSTOMERS_CACHE_TTL = Duration.ofMinutes(5);

	private final Logger log = LoggerFactory.getLogger(RabotChargeBackendApiImpl.class);

	protected final ThrottledLoopExecutor sendExecutor;

	private final SubscriptionManager subscriptionManager;
	protected final ReadWriteLock lock = new ReentrantReadWriteLock();
	protected final Map</* edgeId */ String, CustomerRegistration> byEdgeId = new HashMap<>();
	// shared zone price fallback for edges without a customer registration
	protected final CustomerRegistration zoneFallback = new CustomerRegistration("");

	private final BridgeHttp bridgeHttp;
	private final Settings settings;
	private final DebugExecutor taskExecutor;
	private final RabotHandlerFactory handlerFactory = new RabotHandlerFactory();

	private final Map</* customerNumber */ String, CustomerRegistration> byCustomerNumber = new HashMap<>();

	// token + expiry in one atomic reference, so readers never see a mismatched
	// pair
	private final AtomicReference<PartnerTokenState> partnerToken = new AtomicReference<>();
	// in-flight requests are carried in a future, so concurrent callers join them
	// instead of starting duplicates
	private final AtomicReference<CompletableFuture<String>> inFlightTokenRequest = new AtomicReference<>();
	private final Map</* edgeId */ String, List<RabotPricesClientHandler>> handlersByEdgeId = new ConcurrentHashMap<>();
	// zone prices are customer-independent: shared cache plus the in-flight future
	private volatile ZonePrices cachedZonePrices;
	private CompletableFuture<ZonePrices> inFlightZonePrices;

	private volatile Set<String> cachedLinkedCustomers;
	private volatile long linkedCustomersFetchedAt;
	private CompletableFuture<Set<String>> inFlightLinkedCustomers;
	private final Map</* edgeId */ String, PendingLinkFlow> pendingLinkFlows = new ConcurrentHashMap<>();

	private final ScheduledExecutorService scheduler;
	private final BridgeHttpFactory bridgeHttpFactory;

	// a started rabot customer-link flow; see the class-level trust model
	private record PendingLinkFlow(Instant startedAt, String nonce) {
	}

	// settings decoupled from the OSGi config annotation, for testing
	record Settings(String authUrl, String apiUrl, String clientId, String clientSecret, String customerTokenSecret,
			int tokenRefreshIntervalMinutes, int pricePollHour) {

		Settings {
			if (pricePollHour < 0 || pricePollHour > 23) {
				throw new IllegalArgumentException(
						"Rabot 'Price Poll Hour' must be within 0-23, but is " + pricePollHour);
			}
			if (tokenRefreshIntervalMinutes <= 0) {
				throw new IllegalArgumentException(
						"Rabot 'Token Refresh Interval' must be > 0, but is " + tokenRefreshIntervalMinutes);
			}
			if ((customerTokenSecret == null || customerTokenSecret.isBlank())
					&& (clientSecret == null || clientSecret.isBlank())) {
				// fail fast: with an empty effective key, customer tokens would be forgeable
				throw new IllegalArgumentException("Rabot 'Client Secret' and 'Customer Token Secret' must not"
						+ " both be blank - customer tokens would be signed with an empty key");
			}
		}
	}

	@Activate
	public RabotChargeBackendApiImpl(//
			@Reference SubscriptionManager subscriptionManager, //
			@Reference BridgeHttpFactory bridgeHttpFactory, //
			RabotChargeBackendApiConfig config //
	) {
		this(subscriptionManager, bridgeHttpFactory, new Settings(//
				config.authUrl(), config.apiUrl(), config.clientId(), config.clientSecret(),
				config.customerTokenSecret(), //
				config.tokenRefreshIntervalMinutes(), config.pricePollHour()), //
				new DebugExecutor(ID, Executors.newFixedThreadPool(Math.max(1, config.taskPoolSize()),
						Thread.ofVirtual().name("Rabot.Task-%d").factory())));
		if (StringUtils.isNullOrBlank(this.settings.customerTokenSecret())) {
			this.log.warn("Rabot 'Customer Token Secret' is not configured - customer tokens are signed with the"
					+ " client secret; rotating it invalidates all edge customer tokens");
		}
		if (StringUtils.isNullOrBlank(this.settings.clientSecret())) {
			this.log.warn("Rabot 'Client Secret' is not configured - partner API calls will fail until it is set");
		}
		this.scheduleNextDailyPoll();
		this.scheduleLinkedCheck();
	}

	@VisibleForTesting
	RabotChargeBackendApiImpl(//
			SubscriptionManager subscriptionManager, //
			BridgeHttpFactory bridgeHttpFactory, //
			Settings settings, //
			DebugExecutor taskExecutor //
	) {
		this.subscriptionManager = subscriptionManager;
		this.bridgeHttpFactory = bridgeHttpFactory;
		this.bridgeHttp = bridgeHttpFactory.get();
		this.settings = settings;
		this.taskExecutor = taskExecutor;
		this.sendExecutor = new ThrottledLoopExecutor("Rabot-SendExecutor", FunctionUtils::doNothing);
		// created in the constructor so tests can exercise the window refresh; the
		// daily poll is armed on activation
		this.scheduler = Executors.newScheduledThreadPool(1, Thread.ofVirtual().name("Rabot.Scheduler-%d").factory());
		this.subscriptionManager.registerHandlerFactory(this.handlerFactory);
	}

	@Deactivate
	protected void deactivate() {
		this.subscriptionManager.unregisterHandlerFactory(this.handlerFactory);
		this.sendExecutor.dispose();
		this.taskExecutor.shutdown();
		shutdownAndAwaitTermination(this.scheduler, 5);
		this.bridgeHttpFactory.unget(this.bridgeHttp);
	}

	// reschedule after every run: keeps the poll at pollHour local time (DST-safe)
	private void scheduleNextDailyPoll() {
		var delayMs = delayToNextPollHourMillis(ZonedDateTime.now(RABOT_ZONE), this.settings.pricePollHour()) //
				+ randomJitterMillis(10, 60);
		this.scheduler.schedule(() -> {
			this.taskExecutor.submit("pollAllCustomers", this::pollAllCustomers);
			this.scheduleNextDailyPoll();
		}, delayMs, TimeUnit.MILLISECONDS);
	}

	// hourly linked re-check: an unlink at rabot is noticed within about an hour;
	// the 5-minute linked cache keeps this to one paging run per hour
	private void scheduleLinkedCheck() {
		var delayMs = Duration.ofHours(1).toMillis() + randomJitterMillis(0, 60);
		this.scheduler.schedule(() -> {
			this.taskExecutor.submit("linkedCheck",
					() -> this.getLinkedCustomerNumbers(false).whenComplete((linkedCustomers, err) -> {
						if (err != null) {
							this.log.warn("Linked check failed", err);
							return;
						}
						for (var registration : this.applyLinkedStates(this.allRegistrations(), linkedCustomers)) {
							// forced: a joined in-flight poll would re-validate the price window with
							// the old linked state and swallow the change until the window ends
							this.pollCustomer(registration, true, this.getZonePrices(false));
						}
					}));
			this.scheduleLinkedCheck();
		}, delayMs, TimeUnit.MILLISECONDS);
	}

	static long delayToNextPollHourMillis(ZonedDateTime now, int pollHour) {
		var next = now.withHour(pollHour).truncatedTo(ChronoUnit.HOURS);
		if (!next.isAfter(now)) {
			next = next.plusDays(1);
		}
		return Duration.between(now, next).toMillis();
	}

	static long randomJitterMillis(int boundMinutes, int boundSeconds) {
		var minutes = boundMinutes > 0 ? ThreadLocalRandom.current().nextInt(boundMinutes) : 0;
		var seconds = boundSeconds > 0 ? ThreadLocalRandom.current().nextInt(boundSeconds) : 0;
		return minutes * 60_000L + seconds * 1_000L;
	}

	@Override
	public CompletableFuture<String> registerCustomer(String customerNumber, String customerToken, String edgeId) {
		return this.registerCustomerInternal(customerNumber, customerToken, edgeId);
	}

	private CompletableFuture<String> registerCustomerInternal(String customerNumber, String customerToken,
			String edgeId) {
		final var token = customerToken == null ? "" : customerToken.trim();
		final var claimedCustomerNumber = customerNumber == null ? "" : customerNumber.trim();
		if (!token.isBlank() || claimedCustomerNumber.isBlank()) {
			// a token registers on its own; without a token a blank number unregisters
			return this.taskExecutor.submit("registerCustomer",
					() -> this.applyRegistration(token, claimedCustomerNumber, edgeId, null, null));
		}
		final var linkFlow = this.peekPendingLinkFlow(edgeId);
		if (linkFlow.isEmpty()) {
			// a retry of an already applied registration keeps the binding that was
			// verified before; the claimed customer number is never used
			final var previous = this.getRegistration(edgeId);
			if (previous == null) {
				return CompletableFuture
						.failedFuture(OpenemsError.BACKEND_RABOT_NO_PENDING_LINK_FLOW.exception(edgeId));
			}
			this.log.info("Kept rabot customer {} for edge {} without a new link flow", previous.customerNumber,
					edgeId);
			return this.taskExecutor.submit("registerCustomer",
					() -> this.applyRegistration(token, claimedCustomerNumber, edgeId, previous.customerNumber, null));
		}
		return this.findLinkedCustomer(linkFlow.get().nonce()).thenCompose(verifiedCustomerNumber -> {
			if (verifiedCustomerNumber.isEmpty()) {
				return CompletableFuture
						.failedFuture(OpenemsError.BACKEND_RABOT_LINK_FLOW_NOT_VERIFIED.exception(edgeId));
			}
			this.log.info("Verified rabot link consent for customer {} by edge {}", verifiedCustomerNumber.get(),
					edgeId);
			return this.taskExecutor.submit("registerCustomer", () -> this.applyRegistration(token,
					claimedCustomerNumber, edgeId, verifiedCustomerNumber.get(), linkFlow.get()));
		});
	}

	// the cleartext path only accepts a customer number verified through the rabot
	// link
	// consent; the number claimed by the edge is ignored
	private String applyRegistration(String customerToken, String claimedCustomerNumber, String edgeId,
			String verifiedCustomerNumber, PendingLinkFlow linkFlow) throws OpenemsNamedException {
		String newToken = null;
		String resolvedCustomerNumber;
		String unlinkCustomerNumber = null;
		CustomerRegistration registration = null;
		this.lock.writeLock().lock();
		try {
			final var previous = this.byEdgeId.get(edgeId);
			if (!customerToken.isBlank()) {
				// stateless validation; the customer number comes from the signed token
				resolvedCustomerNumber = this.parseCustomerToken(customerToken, edgeId);
			} else if (verifiedCustomerNumber == null) {
				resolvedCustomerNumber = "";
			} else {
				final var reregister = previous != null && previous.customerNumber.equals(verifiedCustomerNumber);
				final var bound = this.byCustomerNumber.get(verifiedCustomerNumber);
				if (bound != null && !reregister && this.byEdgeId.containsValue(bound)) {
					this.log.warn("Rejected rabot registration: customer {} is bound to another edge ({})",
							verifiedCustomerNumber, edgeId);
					throw OpenemsError.BACKEND_RABOT_CUSTOMER_ALREADY_BOUND.exception(verifiedCustomerNumber);
				}
				if (!verifiedCustomerNumber.equals(claimedCustomerNumber)) {
					this.log.info("Ignoring the rabot customer number claimed by edge {}", edgeId);
				}
				resolvedCustomerNumber = verifiedCustomerNumber;
				newToken = this.mintCustomerToken(resolvedCustomerNumber, edgeId);
			}

			this.byEdgeId.remove(edgeId);
			// the rabot link belongs to the customer: it is dropped only when the last edge
			// of that customer leaves
			if (previous != null && !previous.customerNumber.equals(resolvedCustomerNumber) //
					&& !this.byEdgeId.containsValue(previous)) {
				this.byCustomerNumber.remove(previous.customerNumber);
				unlinkCustomerNumber = previous.customerNumber;
			}

			if (resolvedCustomerNumber.isBlank()) {
				this.log.info("Unregistered rabot customer for edge {}", edgeId);
			} else {
				registration = this.byCustomerNumber.computeIfAbsent(resolvedCustomerNumber, CustomerRegistration::new);
				this.byEdgeId.put(edgeId, registration);
				this.log.info("Registered rabot customer {} for edge {}", resolvedCustomerNumber, edgeId);
			}

			if (linkFlow != null) {
				this.pendingLinkFlows.remove(edgeId, linkFlow);
			}
		} finally {
			this.lock.writeLock().unlock();
		}
		if (verifiedCustomerNumber != null) {
			// the cached linked state would keep the zone prices for its ttl
			this.invalidateLinkedCustomers();
		}
		if (unlinkCustomerNumber != null) {
			this.deleteCustomerLink(unlinkCustomerNumber);
		}
		if (registration != null) {
			// check the linked state before the first poll — also on the token path after
			// a backend restart — so a linked customer immediately gets contract prices;
			// outside the write lock, the callback runs synchronously on a cache hit
			final var reg = registration;
			this.isCustomerLinked(resolvedCustomerNumber).whenComplete((linked, err) -> {
				final var stateChanged = err == null && linked != reg.isLinked();
				if (err != null) {
					this.log.warn("Linked check failed for customer {}", resolvedCustomerNumber, err);
				} else if (stateChanged) {
					reg.setLinked(linked);
					// invalidate the cached price window, so the poll uses the new source
					reg.setWindowFrom(null);
					reg.setWindowTo(null);
				}
				// a changed linked state must be polled now: the registration may carry the
				// zone-only prices of an earlier unlinked registration of the same customer
				this.pollCustomer(reg, false, stateChanged, null);
			});
		}
		// notify the handlers after releasing the lock, so they re-attach
		this.notifyRegistrationChanged(edgeId);
		return newToken;
	}

	private List<CustomerRegistration> allRegistrations() {
		this.lock.readLock().lock();
		try {
			return this.byEdgeId.values().stream().distinct().toList();
		} finally {
			this.lock.readLock().unlock();
		}
	}

	private List<CustomerRegistration> applyLinkedStates(List<CustomerRegistration> registrations,
			Set<String> linkedCustomers) {
		var changed = new ArrayList<CustomerRegistration>();
		for (var registration : registrations) {
			var linked = linkedCustomers.contains(registration.customerNumber);
			if (linked != registration.isLinked()) {
				registration.setLinked(linked);
				registration.setWindowFrom(null);
				registration.setWindowTo(null);
				changed.add(registration);
			}
		}
		return changed;
	}

	@VisibleForTesting
	void pollAllCustomers() {
		final var registrations = this.allRegistrations();

		// zone prices are customer-independent: fetch once per daily poll, shared by
		// all registrations
		final var zonePrices = this.getZonePrices(true);

		// re-check the linked state on every poll, so an unlink at rabot is noticed
		this.getLinkedCustomerNumbers(true).whenComplete((linkedCustomers, err) -> {
			if (err != null) {
				this.log.warn("Linked check failed", err);
			} else {
				this.applyLinkedStates(registrations, linkedCustomers);
			}
			for (var registration : registrations) {
				this.pollCustomer(registration, true, zonePrices);
			}
		});

		this.pollCustomer(this.zoneFallback, true, zonePrices);
	}

	void pollCustomer(CustomerRegistration registration, boolean forceRefresh) {
		this.pollCustomer(registration, forceRefresh, false, null);
	}

	private void pollCustomer(CustomerRegistration registration, boolean forceRefresh,
			CompletableFuture<ZonePrices> sharedZonePrices) {
		this.pollCustomer(registration, forceRefresh, false, sharedZonePrices);
	}

	// sharedZonePrices: zone price future shared by the daily poll; null to fetch
	// or join on demand. stateChanged marks the poll that follows a change of the
	// linked state: it must neither be served from the cache nor be swallowed by a
	// pending retry, otherwise a freshly linked customer keeps the zone-only prices
	// until the retry fires an hour later.
	private void pollCustomer(CustomerRegistration registration, boolean forceRefresh, boolean stateChanged,
			CompletableFuture<ZonePrices> sharedZonePrices) {
		if (!this.isRegistrationInUse(registration)) {
			return;
		}
		var now = Instant.now();
		if (!forceRefresh && !stateChanged && registration.getWindowFrom() != null && registration.getWindowTo() != null //
				&& !now.isBefore(registration.getWindowFrom()) //
				&& now.isBefore(registration.getWindowTo()) //
				&& registration.prices.getValue() != null) {
			return;
		}
		if (stateChanged) {
			registration.retryPending.set(false);
		}

		synchronized (registration) {
			var inFlight = registration.inFlightPoll;
			if (inFlight != null && !inFlight.isDone() && !forceRefresh) {
				// join the pending poll; a forced refresh (daily poll) replaces it instead
				return;
			}
			var zonePrices = sharedZonePrices != null ? sharedZonePrices : this.getZonePrices(forceRefresh);
			var costsError = new AtomicReference<Throwable>();
			var poll = this.fetchPrices(registration, zonePrices, costsError);
			registration.inFlightPoll = poll;
			poll.whenComplete((payload, error) -> {
				synchronized (registration) {
					if (registration.inFlightPoll != poll) {
						return;
					}
					registration.inFlightPoll = null;
				}
				if (error != null) {
					registration.lastError = describeError(error);
					this.log.warn("Failed to poll rabot prices for customer {} ({})", //
							registration.customerNumber, registration.lastError, error);
					this.scheduleRetry(registration.retryPending, () -> this.pollCustomer(registration, false));
					return;
				}
				registration.lastPollSuccess = Instant.now();
				var cause = costsError.get();
				registration.lastError = cause != null ? describeError(cause) : null;
				registration.prices.setValue(payload);
				var windowTo = registration.getWindowTo();
				if (windowTo != null && !windowTo.isAfter(Instant.now())) {
					// the api delivered no slot for the current quarter: keep retrying on the
					// short cadence, so the pushed prices catch up with the current quarter. The
					// poll also refetches the contract costs
					this.scheduleRetry(registration.expiredWindowRetryPending,
							() -> this.pollCustomer(registration, false), EXPIRED_WINDOW_RETRY_DELAY);
				} else {
					if (cause != null) {
						// retry the contract costs instead of caching the zone-only fallback until
						// the window ends
						this.scheduleRetry(registration.retryPending,
								() -> this.pollCustomer(registration, true, this.getZonePrices(false)));
					}
					if (windowTo != null) {
						// refresh at the window end, so prices never run dry (delayed day-ahead
						// publication)
						this.scheduleWindowRefresh(registration, windowTo);
					}
				}
			});
		}
	}

	private CompletableFuture<SyncableRabotPriceData> fetchPrices(CustomerRegistration registration,
			CompletableFuture<ZonePrices> zonePricesFuture, AtomicReference<Throwable> costsError) {
		return zonePricesFuture.thenCompose(zonePrices -> {
			if (zonePrices.slots().isEmpty()) {
				return CompletableFuture.<SyncableRabotPriceData>failedFuture(new IllegalStateException(
						"Empty rabot price window for customer " + registration.customerNumber));
			}
			CompletableFuture<Map<String, Double>> componentsFuture;
			if (!registration.isLinked()) {
				componentsFuture = CompletableFuture.completedFuture(Map.of());
			} else {
				componentsFuture = this.resolveContractNumber(registration) //
						.thenCompose(
								contractNumber -> this.fetchCostComponents(registration.customerNumber, contractNumber)) //
						.exceptionally(error -> {
							var cause = error instanceof CompletionException ce ? ce.getCause() : error;
							this.log.warn("No contract costs for customer {}, using zone prices only",
									registration.customerNumber, cause);
							if (cause instanceof HttpError.ResponseError re
									&& re.status.code() == HttpStatus.NOT_FOUND.code()) {
								registration.setContractNumber(null);
							} else {
								costsError.set(cause);
							}
							return Map.<String, Double>of();
						});
			}
			return componentsFuture.thenApply(components -> {
				var slots = zonePrices.slots().stream() //
						.map(slot -> new PriceSlot(slot.at(), slot.netCtPerKwh())) //
						.toList();
				registration.setWindowFrom(zonePrices.from());
				// cache only until the end of the last delivered slot; empty responses are not
				// cached
				var lastSlotEnd = zonePrices.lastSlotEnd();
				var windowTo = lastSlotEnd != null ? lastSlotEnd : zonePrices.from();
				registration.setWindowTo(windowTo);
				if (components.isEmpty()) {
					registration.setSource(PriceSource.ZONE);
					return SyncableRabotPriceData.zoneOnly(zonePrices.from(), zonePrices.to(), slots);
				}
				registration.setSource(PriceSource.CONTRACT);
				return SyncableRabotPriceData.contract(zonePrices.from(), zonePrices.to(), slots, components);
			});
		});
	}

	private static String describeError(Throwable error) {
		final var cause = error instanceof CompletionException ce ? ce.getCause() : error;
		if (cause instanceof HttpError.ResponseError re) {
			return "HTTP " + re.status.code();
		}
		return String.valueOf(cause.getMessage());
	}

	private void scheduleRetry(AtomicBoolean pending, Runnable action) {
		this.scheduleRetry(pending, action, RETRY_DELAY);
	}

	// the pending flag is per retry kind and registration, so an armed retry is not
	// armed a second time
	private void scheduleRetry(AtomicBoolean pending, Runnable action, Duration delay) {
		if (!pending.compareAndSet(false, true)) {
			return;
		}
		var delayMs = delay.toMillis() + randomJitterMillis(0, 60);
		this.scheduler.schedule(() -> {
			pending.set(false);
			this.taskExecutor.submit("retryPoll", () -> action.run());
		}, delayMs, TimeUnit.MILLISECONDS);
	}

	// refresh poll at the end of the price window; an existing refresh is replaced
	// (latest window wins)
	private void scheduleWindowRefresh(CustomerRegistration registration, Instant windowTo) {
		final var scheduler = this.scheduler;
		final var existing = registration.windowRefresh.get();
		if (existing != null) {
			existing.cancel(false);
		}
		final var future = scheduler.schedule(() -> this.handleWindowRefresh(registration),
				Duration.between(Instant.now(), windowTo).toMillis(), TimeUnit.MILLISECONDS);
		registration.windowRefresh.set(future);
	}

	// fired window refresh: not forced, so a no-op if the window was refreshed
	// meanwhile
	@VisibleForTesting
	void handleWindowRefresh(CustomerRegistration registration) {
		if (!this.isRegistrationInUse(registration)) {
			return;
		}
		this.taskExecutor.submit("refreshPoll", () -> this.pollCustomer(registration, false));
	}

	// dropped registrations (no edge using them, not the zone fallback) must not
	// keep polling
	private boolean isRegistrationInUse(CustomerRegistration registration) {
		if (registration == this.zoneFallback) {
			return true;
		}
		this.lock.readLock().lock();
		try {
			return this.byEdgeId.containsValue(registration);
		} finally {
			this.lock.readLock().unlock();
		}
	}

	@VisibleForTesting
	CustomerRegistration getRegistration(String edgeId) {
		this.lock.readLock().lock();
		try {
			return this.byEdgeId.get(edgeId);
		} finally {
			this.lock.readLock().unlock();
		}
	}

	private CompletableFuture<String> resolveContractNumber(CustomerRegistration registration) {
		if (registration.getContractNumber() != null && !registration.getContractNumber().isBlank()) {
			return CompletableFuture.completedFuture(registration.getContractNumber());
		}

		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers/" + registration.customerNumber + "/contracts") //
				.toEncodedString();

		return this.rabotGetJson(url).thenApply(response -> {
			try {
				var data = JsonUtils.getAsJsonArray(response, "data");
				String fallback = null;
				for (var element : data) {
					var contract = JsonUtils.getAsJsonObject(element);
					var contractNumber = JsonUtils.getAsString(contract, "contractNumber");
					if (fallback == null) {
						fallback = contractNumber;
					}
					if ("Delivery".equalsIgnoreCase(JsonUtils.getAsString(contract, "contractState"))) {
						registration.setContractNumber(contractNumber);
						return contractNumber;
					}
				}
				if (fallback == null) {
					throw new CompletionException(new IllegalStateException(
							"No contracts found for customer " + registration.customerNumber));
				}
				registration.setContractNumber(fallback);
				return fallback;
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	// shared between all customers; cached until the last delivered slot ends (not
	// the api window
	// end 'to'), concurrent fetches join the in-flight future instead of starting
	// duplicates
	private CompletableFuture<ZonePrices> getZonePrices(boolean forceRefresh) {
		var cached = this.cachedZonePrices;
		if (!forceRefresh && isZonePricesCacheValid(cached)) {
			return CompletableFuture.completedFuture(cached);
		}
		synchronized (this) {
			cached = this.cachedZonePrices;
			if (!forceRefresh && isZonePricesCacheValid(cached)) {
				return CompletableFuture.completedFuture(cached);
			}
			var inFlight = this.inFlightZonePrices;
			if (inFlight != null && !inFlight.isDone() && !forceRefresh) {
				// join the in-flight fetch; a forced refresh replaces it
				return inFlight;
			}
			var fetch = this.fetchZonePrices();
			this.inFlightZonePrices = fetch;
			fetch.whenComplete((zonePrices, _) -> {
				synchronized (this) {
					if (this.inFlightZonePrices == fetch) {
						this.inFlightZonePrices = null;
					}
					if (zonePrices != null) {
						this.cachedZonePrices = zonePrices;
					}
				}
			});
			return fetch;
		}
	}

	// valid only until the end of the last delivered slot, not the api window end
	// 'to' (later
	// slots may be unpublished yet); a response without slots is never cached
	private static boolean isZonePricesCacheValid(ZonePrices cached) {
		if (cached == null) {
			return false;
		}
		var lastSlotEnd = cached.lastSlotEnd();
		return lastSlotEnd != null && Instant.now().isBefore(lastSlotEnd);
	}

	private CompletableFuture<ZonePrices> fetchZonePrices() {
		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/day-ahead-prices/limited") //
				.toEncodedString();

		return this.rabotGetJson(url).thenApply(response -> {
			try {
				var data = JsonUtils.getAsJsonObject(response, "data");
				var from = LocalDateTime.parse(JsonUtils.getAsString(data, "from"), URL_DATE_FORMATTER) //
						.atZone(RABOT_ZONE).toInstant();
				var to = LocalDateTime.parse(JsonUtils.getAsString(data, "to"), URL_DATE_FORMATTER) //
						.atZone(RABOT_ZONE).toInstant();
				var prices = JsonUtils.getAsJsonArray(data, "prices");
				var slots = new ArrayList<PriceSlot>();
				var occurrences = new HashMap<LocalDateTime, Integer>();
				for (var element : prices) {
					var entry = JsonUtils.getAsJsonObject(element);
					var at = LocalDateTime.parse(JsonUtils.getAsString(entry, "at"), URL_DATE_FORMATTER);
					var occurrence = occurrences.merge(at, 1, Integer::sum);
					slots.add(
							new PriceSlot(parseRabotTimestamp(at, occurrence), JsonUtils.getAsDouble(entry, "price")));
				}
				return new ZonePrices(from, to, slots);
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	// naive rabot timestamps are Europe/Berlin local times; on DST fall-back days
	// the labels
	// 02:00-02:45 occur twice: first occurrence = CEST, second = CET, keeping slots
	// ascending
	private static Instant parseRabotTimestamp(LocalDateTime localDateTime, int occurrence) {
		var validOffsets = RABOT_ZONE.getRules().getValidOffsets(localDateTime);
		if (validOffsets.size() == 2) {
			return localDateTime.toInstant(validOffsets.get(occurrence == 1 ? 0 : 1));
		}
		// normal case, or spring-forward gap (the API sends no labels in the gap)
		return localDateTime.atZone(RABOT_ZONE).toInstant();
	}

	// cost component values are gross Cent/kWh; VAT is applied edge-side
	private CompletableFuture<Map<String, Double>> fetchCostComponents(String customerNumber, String contractNumber) {
		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers/" + customerNumber + "/contracts/" + contractNumber + "/costs") //
				.toEncodedString();

		return this.rabotGetJson(url).thenApply(response -> {
			try {
				var data = JsonUtils.getAsJsonObject(response, "data");
				var components = new LinkedHashMap<String, Double>();
				for (var field : COST_FIELDS) {
					var nested = JsonUtils.getAsOptionalJsonObject(data, field);
					if (nested.isPresent()) {
						components.put(field, JsonUtils.getAsOptionalDouble(nested.get(), "value").orElse(0.0));
					}
				}
				return components;
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	private CompletableFuture<Boolean> isCustomerLinked(String customerNumber) {
		return this.getLinkedCustomerNumbers(false) //
				.thenApply(linked -> linked.contains(customerNumber));
	}

	private CompletableFuture<Set<String>> getLinkedCustomerNumbers(boolean forceRefresh) {
		var cached = this.cachedLinkedCustomers;
		if (!forceRefresh && cached != null //
				&& System.currentTimeMillis() - this.linkedCustomersFetchedAt < LINKED_CUSTOMERS_CACHE_TTL.toMillis()) {
			return CompletableFuture.completedFuture(cached);
		}
		synchronized (this) {
			cached = this.cachedLinkedCustomers;
			if (!forceRefresh && cached != null //
					&& System.currentTimeMillis() - this.linkedCustomersFetchedAt < LINKED_CUSTOMERS_CACHE_TTL
							.toMillis()) {
				return CompletableFuture.completedFuture(cached);
			}
			var inFlight = this.inFlightLinkedCustomers;
			if (inFlight != null && !inFlight.isDone() && !forceRefresh) {
				return inFlight;
			}
			var fetch = this.fetchLinkedCustomerNumbers(0, new HashSet<>());
			this.inFlightLinkedCustomers = fetch;
			fetch.whenComplete((linked, _) -> {
				synchronized (this) {
					if (this.inFlightLinkedCustomers == fetch) {
						this.inFlightLinkedCustomers = null;
					}
					if (linked != null) {
						this.cachedLinkedCustomers = Set.copyOf(linked);
						this.linkedCustomersFetchedAt = System.currentTimeMillis();
					}
				}
			});
			return fetch;
		}
	}

	private CompletableFuture<Set<String>> fetchLinkedCustomerNumbers(int offset, Set<String> linked) {
		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers") //
				.withQueryParam("offset", String.valueOf(offset)) //
				.withQueryParam("limit", String.valueOf(CUSTOMERS_PAGE_SIZE)) //
				.toEncodedString();

		return this.rabotGetJson(url).thenCompose(response -> {
			try {
				var data = JsonUtils.getAsJsonArray(response, "data");
				for (var element : data) {
					var customer = JsonUtils.getAsJsonObject(element);
					var relations = JsonUtils.getAsJsonArray(customer, "relations");
					for (var relation : relations) {
						if ("Linked".equals(JsonUtils.getAsString(relation))) {
							linked.add(JsonUtils.getAsString(customer, "customerNumber"));
						}
					}
				}
				if (JsonUtils.getAsBoolean(response, "hasMoreItems")) {
					return this.fetchLinkedCustomerNumbers(offset + CUSTOMERS_PAGE_SIZE, linked);
				}
				this.log.info("Fetched {} linked rabot customers ({} pages)", linked.size(),
						offset / CUSTOMERS_PAGE_SIZE + 1);
				return CompletableFuture.completedFuture(linked);
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	record ZonePrices(Instant from, Instant to, List<PriceSlot> slots) {

		// end of the last delivered slot; the api window end 'to' can be later
		// (unpublished slots)
		Instant lastSlotEnd() {
			return this.slots.isEmpty() ? null : this.slots.getLast().at().plus(SLOT_DURATION);
		}
	}

	// cached until expiry (expires_in minus the safety margin)
	private CompletableFuture<String> getPartnerToken() {
		var state = this.partnerToken.get();
		if (state != null && Instant.now().isBefore(state.expiresAt())) {
			return CompletableFuture.completedFuture(state.token());
		}

		synchronized (this) {
			state = this.partnerToken.get();
			if (state != null && Instant.now().isBefore(state.expiresAt())) {
				return CompletableFuture.completedFuture(state.token());
			}
			var inFlight = this.inFlightTokenRequest.get();
			if (inFlight != null && !inFlight.isDone()) {
				return inFlight;
			}

			var endpoint = BridgeHttp.create(this.settings.authUrl()) //
					.setHeader(HttpHeader.accept(HttpMediaType.Application.JSON)) //
					.setBodyFormEncoded(Map.of(//
							"grant_type", "client_credentials", //
							"scope", SCOPE_PARTNER, //
							"client_id", this.settings.clientId(), //
							"client_secret", this.settings.clientSecret())) //
					.build();

			var request = this.bridgeHttp.requestJson(endpoint).thenApply(response -> {
				try {
					var newToken = JsonUtils.getAsString(response.data(), "access_token");
					var expiresInSeconds = JsonUtils.getAsOptionalInt(response.data(), "expires_in") //
							.orElse(this.settings.tokenRefreshIntervalMinutes() * 60);
					this.partnerToken.set(new PartnerTokenState(newToken, Instant.now() //
							.plusSeconds(expiresInSeconds) //
							.minus(TOKEN_EXPIRY_SAFETY_MARGIN)));
					return newToken;
				} catch (OpenemsNamedException e) {
					throw new CompletionException(e);
				}
			});
			this.inFlightTokenRequest.set(request);
			request.whenComplete((_, _) -> this.inFlightTokenRequest.compareAndSet(request, null));
			return request;
		}
	}

	// GET with partner Bearer token; on 401 the token is invalidated and the
	// request retried once
	private CompletableFuture<JsonElement> rabotGetJson(String url) {
		return this.rabotGetJson(url, true);
	}

	private CompletableFuture<JsonElement> rabotGetJson(String url, boolean allowRetry) {
		return this.getPartnerToken().thenCompose(token -> {
			var endpoint = BridgeHttp.create(url) //
					.setHeader(HttpHeader.authorization(HttpAuthorization.bearer(token))) //
					.setHeader(HttpHeader.accept(HttpMediaType.Application.JSON)) //
					.build();
			return this.bridgeHttp.requestJson(endpoint).thenApply(HttpResponse::data);
		}).exceptionallyCompose(error -> {
			var cause = error instanceof CompletionException ce ? ce.getCause() : error;
			if (allowRetry && cause instanceof HttpError.ResponseError re
					&& re.status.code() == HttpStatus.UNAUTHORIZED.code()) {
				this.log.warn("Rabot partner token rejected (401), refreshing and retrying once");
				this.partnerToken.set(null);
				return this.rabotGetJson(url, false);
			}
			return CompletableFuture.failedFuture(error);
		});
	}

	@Override
	public CompletableFuture<String> getCustomerLink(String redirectUrl, String edgeId) {
		// the nonce is the only proof that this edge's consent belongs to a customer;
		// it is sent to rabot as externalCustomerId and resolves back to the customer
		// number after the consent
		final var startedAt = Instant.now();
		final var linkFlow = new PendingLinkFlow(startedAt, UUID.randomUUID().toString());
		// expired flows are of no use; dropping them here keeps the map bounded
		this.pendingLinkFlows.values().removeIf(flow -> !isLinkFlowFresh(flow.startedAt(), startedAt));
		this.pendingLinkFlows.put(edgeId, linkFlow);
		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers/link") //
				.toEncodedString();
		var body = JsonUtils.buildJsonObject() //
				.addProperty("successUrl", redirectUrl) //
				.addProperty("failureUrl", redirectUrl) //
				.addProperty("customerNumberQueryParameterName", "code") //
				.addProperty("authAs", "rabot-charge") //
				.addProperty("externalCustomerId", linkFlow.nonce()) //
				.build();
		return this.rabotRequestJson(HttpMethod.POST, url, body) //
				.thenApply(response -> {
					try {
						return JsonUtils.getAsString(response, "authorizationUrl");
					} catch (OpenemsNamedException e) {
						throw new CompletionException(e);
					}
				}).whenComplete((_, err) -> {
					// a failed link request must not arm the registration
					if (err != null) {
						this.pendingLinkFlows.remove(edgeId, linkFlow);
					}
				});
	}

	// not consumed here: a lookup failure or a lost response must not force the
	// user to grant the consent again
	private Optional<PendingLinkFlow> peekPendingLinkFlow(String edgeId) {
		final var linkFlow = this.pendingLinkFlows.get(edgeId);
		if (linkFlow == null) {
			return Optional.empty();
		}
		if (isLinkFlowFresh(linkFlow.startedAt(), Instant.now())) {
			return Optional.of(linkFlow);
		}
		this.pendingLinkFlows.remove(edgeId, linkFlow);
		return Optional.empty();
	}

	static boolean isLinkFlowFresh(Instant startedAt, Instant now) {
		return now.isBefore(startedAt.plus(LINK_FLOW_TTL));
	}

	// rabot stores the nonce as externalIdentifier, so the filter matches one
	// customer or none
	private CompletableFuture<Optional<String>> findLinkedCustomer(String nonce) {
		var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers") //
				.withQueryParam("filter.externalId", nonce) //
				.toEncodedString();

		return this.rabotGetJson(url).thenApply(response -> {
			try {
				for (var element : JsonUtils.getAsJsonArray(response, "data")) {
					final var customer = JsonUtils.getAsJsonObject(element);
					for (var relation : JsonUtils.getAsJsonArray(customer, "relations")) {
						if ("Linked".equals(JsonUtils.getAsString(relation))) {
							return Optional.of(JsonUtils.getAsString(customer, "customerNumber"));
						}
					}
				}
				return Optional.<String>empty();
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	// the wire format is a compatibility contract with the tokens already stored in
	// the
	// edge configs; changing it forces every customer to re-link
	private String mintCustomerToken(String customerNumber, String edgeId) {
		final var payload = JsonUtils.buildJsonObject() //
				.addProperty("cn", customerNumber) //
				.addProperty("edge", edgeId) //
				.build();
		final var payloadBytes = payload.toString().getBytes(StandardCharsets.UTF_8);
		final var hmac = Base64.getUrlEncoder().withoutPadding().encodeToString(this.hmacSha256(payloadBytes));
		return Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes) + "." + hmac;
	}

	private record PartnerTokenState(String token, Instant expiresAt) {
	}

	private String parseCustomerToken(String token, String edgeId) throws OpenemsNamedException {
		final var parts = token.split("\\.");
		if (parts.length != 2) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Invalid rabot customer token");
		}
		final byte[] payloadBytes;
		final byte[] actualHmac;
		try {
			payloadBytes = Base64.getUrlDecoder().decode(parts[0]);
			actualHmac = Base64.getUrlDecoder().decode(parts[1]);
		} catch (IllegalArgumentException e) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Invalid rabot customer token encoding");
		}
		if (!MessageDigest.isEqual(this.hmacSha256(payloadBytes), actualHmac)) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Invalid rabot customer token signature");
		}
		final String customerNumber;
		final String tokenEdgeId;
		try {
			final var payload = JsonUtils.parseToJsonObject(new String(payloadBytes, StandardCharsets.UTF_8));
			customerNumber = JsonUtils.getAsString(payload, "cn");
			tokenEdgeId = JsonUtils.getAsString(payload, "edge");
		} catch (OpenemsNamedException e) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Invalid rabot customer token payload");
		}
		if (!edgeId.equals(tokenEdgeId)) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Rabot customer token is bound to another edge");
		}
		return customerNumber;
	}

	// falls back to the partner client secret until a dedicated secret is
	// configured
	private String tokenSigningSecret() {
		final var secret = this.settings.customerTokenSecret();
		return secret == null || secret.isBlank() ? this.settings.clientSecret() : secret;
	}

	private byte[] hmacSha256(byte[] data) {
		try {
			final var mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(this.tokenSigningSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return mac.doFinal(data);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("Unable to compute HMAC", e);
		}
	}

	// POST with json body and partner Bearer token; on 401 the token is invalidated
	// and the request retried once
	private CompletableFuture<JsonElement> rabotRequestJson(HttpMethod method, String url, JsonElement body) {
		return this.rabotRequestJson(method, url, body, true);
	}

	private CompletableFuture<JsonElement> rabotRequestJson(HttpMethod method, String url, JsonElement body,
			boolean allowRetry) {
		return this.getPartnerToken().thenCompose(token -> {
			var builder = BridgeHttp.create(url) //
					.setHeader(HttpHeader.authorization(HttpAuthorization.bearer(token))) //
					.setHeader(HttpHeader.accept(HttpMediaType.Application.JSON));
			if (body != null) {
				// sets the method to POST, so the method is applied afterwards
				builder.setBodyJson(body);
			}
			var endpoint = builder.setMethod(method).build();
			return this.bridgeHttp.requestJson(endpoint).thenApply(HttpResponse::data);
		}).exceptionallyCompose(error -> {
			var cause = error instanceof CompletionException ce ? ce.getCause() : error;
			if (allowRetry && cause instanceof HttpError.ResponseError re
					&& re.status.code() == HttpStatus.UNAUTHORIZED.code()) {
				this.log.warn("Rabot partner token rejected (401), refreshing and retrying once");
				this.partnerToken.set(null);
				return this.rabotRequestJson(method, url, body, false);
			}
			return CompletableFuture.failedFuture(error);
		});
	}

	private void deleteCustomerLink(String customerNumber) {
		final var url = UrlBuilder.parse(this.settings.apiUrl()) //
				.withAddedPath("/customers/" + customerNumber + "/link") //
				.toEncodedString();

		this.rabotRequestJson(HttpMethod.DELETE, url, null).whenComplete((_, err) -> {
			if (err != null) {
				this.log.warn("Unable to remove the rabot customer link of customer {}", customerNumber, err);
			} else {
				this.log.info("Removed the rabot customer link of customer {}", customerNumber);
			}
		});
	}

	// a customer can be linked or unlinked at rabot at any time: a cached snapshot
	// must not outlive a verification
	private synchronized void invalidateLinkedCustomers() {
		this.cachedLinkedCustomers = null;
		this.linkedCustomersFetchedAt = 0;
	}

	@Override
	public String debugLog() {
		this.lock.readLock().lock();
		try {
			return "[RABOT] " + this.byEdgeId.entrySet().stream().map(e -> {
				final var r = e.getValue();
				return e.getKey() + ":" + (r.getSource() == null ? "-" : r.getSource()) //
						+ ",lastPoll=" + r.lastPollSuccess //
						+ ",lastError=" + r.lastError //
						+ (r.retryPending.get() ? ",retryPending" : "") //
						+ (r.expiredWindowRetryPending.get() ? ",expiredWindowRetryPending" : "");
			}).collect(joining(","));
		} finally {
			this.lock.readLock().unlock();
		}
	}

	void addHandler(String edgeId, RabotPricesClientHandler handler) {
		this.handlersByEdgeId.computeIfAbsent(edgeId, _ -> new CopyOnWriteArrayList<>()).add(handler);
	}

	void removeHandler(String edgeId, RabotPricesClientHandler handler) {
		var handlers = this.handlersByEdgeId.get(edgeId);
		if (handlers != null) {
			handlers.remove(handler);
		}
	}

	private void notifyRegistrationChanged(String edgeId) {
		var handlers = this.handlersByEdgeId.get(edgeId);
		if (handlers == null) {
			return;
		}
		for (var handler : handlers) {
			handler.onRegistrationChanged();
		}
	}

	private class RabotHandlerFactory implements SubscriptionHandlerFactory {

		@Override
		public boolean isHandling(SubscriptionKey key) {
			return key instanceof SyncableSubscriptionKey(SyncableKey<?> syncableKey)
					&& syncableKey instanceof SyncableKey.RabotPrices;
		}

		@Override
		public SubscriptionHandler createGlobalHandler(SubscriptionKey key, SubscriptionManager subscriptionManager) {
			return null;
		}

		@Override
		public ClientHandlerFactory createClientHandlerFactory(//
				SubscriptionKey key, SubscriptionHandler globalHandler, SubscriptionManager subscriptionManager //
		) {
			final var syncableKey = (SyncableKey.RabotPrices) ((SyncableSubscriptionKey) key).syncableKey();
			return client -> new RabotPricesClientHandler(syncableKey, client, RabotChargeBackendApiImpl.this);
		}
	}

}
