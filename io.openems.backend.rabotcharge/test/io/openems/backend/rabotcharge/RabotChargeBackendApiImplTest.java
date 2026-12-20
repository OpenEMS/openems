package io.openems.backend.rabotcharge;

import static io.openems.common.bridge.http.dummy.DummyBridgeHttpFactory.dummyBridgeHttpExecutor;
import static io.openems.common.bridge.http.dummy.DummyBridgeHttpFactory.dummyEndpointFetcher;
import static io.openems.common.bridge.http.dummy.DummyBridgeHttpFactory.ofBridgeImpl;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.google.gson.JsonObject;

import io.openems.backend.common.edge.EdgeClient;
import io.openems.backend.common.edge.subscription.SubscriptionManagerImpl;
import io.openems.backend.common.jsonrpc.syncable.DynamicSyncableSubscriptionHandler;
import io.openems.backend.common.jsonrpc.syncable.SyncableSubscriptionKey;
import io.openems.backend.metrics.prometheus.DebugExecutor;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpMethod;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpExecutor;
import io.openems.common.bridge.http.dummy.DummyEndpointFetcher;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.function.ThrowingRunnable;
import io.openems.common.function.ThrowingSupplier;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSlot;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSource;
import io.openems.common.types.HttpStatus;
import io.openems.common.utils.JsonUtils;

class RabotChargeBackendApiImplTest {

	private static final String EDGE_ID = "edge0";
	private static final String CUSTOMER_NUMBER = "75741496";
	private static final String UNLINKED_CUSTOMER_NUMBER = "99999999";

	// customers payload of the rabot partner api; customerNumber, relations and
	// hasMoreItems are evaluated, the rest is anonymized fixture data
	private static String customersJson(String customerNumber, boolean linked) {
		return JsonUtils.buildJsonObject() //
				.addProperty("count", 1) //
				.addProperty("hasMoreItems", false) //
				.add("data", JsonUtils.buildJsonArray() //
						.add(JsonUtils.buildJsonObject() //
								.addProperty("customerNumber", customerNumber) //
								.addProperty("externalIdentifier", (String) null) //
								.addProperty("firstName", "Test") //
								.addProperty("lastName", "Kunde") //
								.addProperty("businessName", (String) null) //
								.addProperty("emailAddress", "kunde@example.invalid") //
								.add("relations", linked //
										? JsonUtils.buildJsonArray().add("Linked").build() //
										: JsonUtils.buildJsonArray().build()) //
								.build()) //
						.build()) //
				.addProperty("isSuccess", true) //
				.build().toString();
	}

	private static String emptyCustomersJson() {
		return JsonUtils.buildJsonObject() //
				.addProperty("count", 0) //
				.addProperty("hasMoreItems", false) //
				.add("data", JsonUtils.buildJsonArray().build()) //
				.addProperty("isSuccess", true) //
				.build().toString();
	}

	private static final String CONTRACTS_JSON = """
			{
			    "count": 1,
			    "hasMoreItems": false,
			    "data": [
			        {
			            "contractNumber": "15333823",
			            "tariffName": "rabot.home",
			            "contractState": "Delivery",
			            "deliveryAddress": {
			                "firstName": "Test",
			                "lastName": "Kunde",
			                "streetName": "Beispielweg",
			                "houseNumber": "1",
			                "city": "Beispielstadt",
			                "postCode": "00000"
			            },
			            "meterNumber": "4TEST12345678",
			            "actualDateOfDelivery": "2024-08-20"
			        }
			    ],
			    "isSuccess": true,
			    "message": null,
			    "error": null
			}
			""";

	private static final String COSTS_JSON = """
			{
			    "data": {
			        "validFrom": "2026-05-01 00:00",
			        "amountKind": "Gross",
			        "baseServiceFee": { "value": 4.9900 },
			        "variableServiceFee": { "value": 1.7850 },
			        "baseGridFee": { "value": 3.3082 },
			        "variableGridFee": { "value": 11.8643 },
			        "meteringFee": { "value": 1.0740 },
			        "expectedEnergyCost": { "value": 12.3248 },
			        "guaranteeOfOrigin": { "value": 0.5355 },
			        "concessionFee": { "value": 2.8441 },
			        "kwkgFee": { "value": 0.3296 },
			        "electricityTax": { "value": 2.4395 },
			        "savingsShare": { "value": 0.0000 },
			        "estimatedConsumption": { "value": 125.0000 },
			        "offshoreFee": { "value": 0.9710 },
			        "p19Fee": { "value": 1.8540 },
			        "exchangeFee": { "value": 0.0357 },
			        "savingToComparisonTariff": { "value": 8.6976 }
			    },
			    "isSuccess": true,
			    "message": null,
			    "error": null
			}
			""";

	private static final String MARKET_PRICES_JSON = """
			{
			    "data": {
			        "pricesUnit": {
			            "main": "Cent",
			            "per": "Kwh"
			        },
			        "pricesKind": "Net",
			        "from": "2026-05-19 00:00",
			        "to": "2026-05-21 00:00",
			        "prices": [
			            {
			                "at": "2026-05-19 00:00",
			                "price": 15.9630
			            },
			            {
			                "at": "2026-05-19 00:15",
			                "price": 14.8470
			            },
			            {
			                "at": "2026-05-19 00:30",
			                "price": 14.3890
			            }
			        ]
			    },
			    "isSuccess": true,
			    "message": null,
			    "error": null
			}
			""";

	// DST fall-back day (25h): the labels 02:00-02:45 occur twice with different
	// prices
	private static final String DST_FALLBACK_PRICES_JSON = """
			{
			    "data": {
			        "pricesUnit": { "main": "Cent", "per": "Kwh" },
			        "pricesKind": "Net",
			        "from": "2026-10-25 00:00",
			        "to": "2026-10-26 00:00",
			        "prices": [
			            { "at": "2026-10-25 01:45", "price": 1.0 },
			            { "at": "2026-10-25 02:00", "price": 2.0 },
			            { "at": "2026-10-25 02:00", "price": 3.0 },
			            { "at": "2026-10-25 03:00", "price": 4.0 }
			        ]
			    },
			    "isSuccess": true,
			    "message": null,
			    "error": null
			}
			""";

	// DST spring-forward day 2026-03-29 (23h): no 02:xx labels exist locally
	private static final String DST_SPRINGFORWARD_PRICES_JSON = """
			{
			    "data": {
			        "pricesUnit": { "main": "Cent", "per": "Kwh" },
			        "pricesKind": "Net",
			        "from": "2026-03-29 00:00",
			        "to": "2026-03-30 00:00",
			        "prices": [
			            { "at": "2026-03-29 01:45", "price": 1.0 },
			            { "at": "2026-03-29 03:00", "price": 2.0 }
			        ]
			    },
			    "isSuccess": true,
			    "message": null,
			    "error": null
			}
			""";

	private RabotChargeBackendApiImpl sut;
	private DummyEndpointFetcher endpointFetcher;
	private DummyBridgeHttpExecutor executor;
	private SubscriptionManagerImpl subscriptionManager;

	@BeforeEach
	void setUp() {
		this.endpointFetcher = dummyEndpointFetcher();
		this.endpointFetcher.addEndpointHandler(endpoint -> {
			final var url = endpoint.url();
			if (url.contains("/connect/token")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("access_token", "mock_partner_token") //
						.addProperty("expires_in", 3599) //
						.build().toString());
			}
			if (url.contains("/day-ahead-prices/limited")) {
				return HttpResponse.ok(MARKET_PRICES_JSON);
			}
			if (url.contains("/costs")) {
				return HttpResponse.ok(COSTS_JSON);
			}
			if (url.contains("/customers/link")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("authorizationUrl", "https://auth.rabot-charge.de/link?xyz") //
						.build().toString());
			}
			if (url.endsWith("/link")) {
				// DELETE /customers/{customerNumber}/link
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("data", true) //
						.build().toString());
			}
			if (url.contains("/customers") && !url.contains("/contracts")) {
				return HttpResponse.ok(customersJson(CUSTOMER_NUMBER, true));
			}
			if (url.contains("/contracts")) {
				return HttpResponse.ok(CONTRACTS_JSON);
			}
			throw new IllegalStateException("Unexpected url: " + url);
		});

		this.executor = dummyBridgeHttpExecutor();
		var factory = ofBridgeImpl(() -> this.endpointFetcher, () -> this.executor);

		this.subscriptionManager = new SubscriptionManagerImpl();
		this.sut = new RabotChargeBackendApiImpl(//
				this.subscriptionManager, //
				factory, //
				new RabotChargeBackendApiImpl.Settings(//
						"https://auth.rabot-charge.de/connect/token", //
						"https://api.rabot-charge.de/partner/v1", //
						"dummy_client_id", "dummy_client_secret", "", 5, 16), //
				new DummyDebugExecutor());
	}

	@Test
	void delayToNextPollHourBeforePollHour() {
		var now = ZonedDateTime.of(2025, 1, 15, 10, 0, 0, 0, ZoneId.of("Europe/Berlin"));
		assertEquals(Duration.ofHours(6).toMillis(), RabotChargeBackendApiImpl.delayToNextPollHourMillis(now, 16));
	}

	@Test
	void delayToNextPollHourAfterPollHour() {
		var now = ZonedDateTime.of(2025, 1, 15, 16, 10, 0, 0, ZoneId.of("Europe/Berlin"));
		assertEquals(Duration.ofHours(23).plusMinutes(50).toMillis(),
				RabotChargeBackendApiImpl.delayToNextPollHourMillis(now, 16));
	}

	@Test
	void delayToNextPollHourSummerTime() {
		var now = ZonedDateTime.of(2025, 7, 15, 10, 0, 0, 0, ZoneId.of("Europe/Berlin"));
		assertEquals(Duration.ofHours(6).toMillis(), RabotChargeBackendApiImpl.delayToNextPollHourMillis(now, 16));
	}

	@Test
	@SuppressWarnings("unchecked")
	void testFullSamplePayloadsEndToEnd() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertTrue(ctx.sut().debugLog().contains(EDGE_ID));

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		final var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		final var payload = entry.value();
		assertEquals(PriceSource.CONTRACT, payload.source());

		// fee fields are nested as { "value": ... } in the rabot response
		assertEquals(9, payload.costComponents().size());
		assertEquals(11.8643, payload.costComponents().get("variableGridFee"), 0.0001);
		assertEquals(2.8441, payload.costComponents().get("concessionFee"), 0.0001);
		assertEquals(0.3296, payload.costComponents().get("kwkgFee"), 0.0001);
		assertEquals(2.4395, payload.costComponents().get("electricityTax"), 0.0001);
		assertEquals(0.9710, payload.costComponents().get("offshoreFee"), 0.0001);
		assertEquals(1.8540, payload.costComponents().get("p19Fee"), 0.0001);
		assertEquals(0.0357, payload.costComponents().get("exchangeFee"), 0.0001);
		assertEquals(0.5355, payload.costComponents().get("guaranteeOfOrigin"), 0.0001);
		assertEquals(1.7850, payload.costComponents().get("variableServiceFee"), 0.0001);
		assertEquals(22.6587, payload.variableFeesGross(), 0.0001);

		// window and slots are naive Europe/Berlin local times
		assertEquals(Instant.parse("2026-05-18T22:00:00Z"), payload.from());
		assertEquals(Instant.parse("2026-05-20T22:00:00Z"), payload.to());
		assertEquals(3, payload.zonePrices().size());
		assertEquals(Instant.parse("2026-05-18T22:00:00Z"), payload.zonePrices().get(0).at());
		assertEquals(15.9630, payload.zonePrices().get(0).netCtPerKwh(), 0.0001);
		assertEquals(14.8470, payload.zonePrices().get(1).netCtPerKwh(), 0.0001);
		assertEquals(14.3890, payload.zonePrices().get(2).netCtPerKwh(), 0.0001);

		assertTrue(ctx.requestedUrls().stream() //
				.anyMatch(url -> url.contains("/customers/75741496/contracts/15333823/costs")));
	}

	@Test
	void testUnregisterCustomer() throws Exception {
		linkAndRegister(this.sut, this.executor, CUSTOMER_NUMBER, EDGE_ID);
		this.pumpExecutor();
		assertTrue(this.sut.debugLog().contains(EDGE_ID));

		this.sut.registerCustomer("", null, EDGE_ID).get();
		assertTrue(!this.sut.debugLog().contains(EDGE_ID));
	}

	@Test
	@SuppressWarnings("unchecked")
	void testUnregisterPushesZoneFallback() throws Exception {
		linkAndRegister(this.sut, this.executor, CUSTOMER_NUMBER, EDGE_ID);
		this.pumpExecutor();

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = this.subscriptionManager
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertEquals(PriceSource.CONTRACT, entry.value().source());

		this.sut.registerCustomer("", null, EDGE_ID).get();
		this.pumpExecutor();

		entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertEquals(PriceSource.ZONE, entry.value().source());
		assertTrue(entry.value().costComponents().isEmpty());
		assertEquals(15.9630, entry.value().zonePrices().get(0).netCtPerKwh(), 0.0001);
	}

	@Test
	void testGetCustomerLink() throws Exception {
		var future = this.sut.getCustomerLink("https://openems.example/redirect", EDGE_ID);
		this.pumpExecutor();
		assertEquals("https://auth.rabot-charge.de/link?xyz", future.get());
	}

	@Test
	@SuppressWarnings("unchecked")
	void testSubscriptionBeforeRegistrationGetsPricesAfterRegister() throws Exception {
		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = this.subscriptionManager
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();
		assertEquals(null, handler.getEntry().getValue());

		linkAndRegister(this.sut, this.executor, CUSTOMER_NUMBER, EDGE_ID);
		this.pumpExecutor();

		var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertNotNull(entry.value());
	}

	@Test
	void lateNotifyAfterUnsubscribeDoesNotReattach() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (RabotPricesClientHandler) subscription.clientHandler();

		final var entryBefore = handler.getEntry().getValue();
		assertNotNull(entryBefore);

		// race: notify captured the handler before unsubscribe removed it
		handler.unsubscribe();
		handler.onRegistrationChanged();

		assertSame(entryBefore, handler.getEntry().getValue());
	}

	@Test
	@SuppressWarnings("unchecked")
	void testFallbackZonePricesForUnlinkedCustomer() throws Exception {
		// rabot reports an unlinked customer for the verified link consent
		final var ctx = newSut(MARKET_PRICES_JSON);
		ctx.mock().setVerifiedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);
		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		var payload = entry.value();
		assertNotNull(payload);

		assertEquals(PriceSource.ZONE, payload.source());
		assertTrue(payload.costComponents().isEmpty());
		assertEquals(15.9630, payload.zonePrices().get(0).netCtPerKwh(), 0.0001);
	}

	record DstCase(String name, String pricesJson, Instant from, Instant to, List<PriceSlot> slots) {
	}

	static Stream<DstCase> dstCases() {
		return Stream.of(//
				// fall-back day: 02:00-02:45 occur twice, first occurrence = CEST, second = CET
				new DstCase("fallBackDuplicateLabels", DST_FALLBACK_PRICES_JSON, //
						Instant.parse("2026-10-24T22:00:00Z"), Instant.parse("2026-10-25T23:00:00Z"), //
						List.of(//
								new PriceSlot(Instant.parse("2026-10-24T23:45:00Z"), 1.0), //
								new PriceSlot(Instant.parse("2026-10-25T00:00:00Z"), 2.0), //
								new PriceSlot(Instant.parse("2026-10-25T01:00:00Z"), 3.0), //
								new PriceSlot(Instant.parse("2026-10-25T02:00:00Z"), 4.0))), //
				// spring-forward day: no local 02:xx labels exist
				new DstCase("springForwardGap", DST_SPRINGFORWARD_PRICES_JSON, //
						Instant.parse("2026-03-28T23:00:00Z"), Instant.parse("2026-03-29T22:00:00Z"), //
						List.of(//
								new PriceSlot(Instant.parse("2026-03-29T00:45:00Z"), 1.0), //
								new PriceSlot(Instant.parse("2026-03-29T01:00:00Z"), 2.0))));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("dstCases")
	void dstTimestampsAreParsedToInstants(DstCase c) throws Exception {
		var payload = this.fetchZonePayload(c.pricesJson());

		assertEquals(c.from(), payload.from());
		assertEquals(c.to(), payload.to());

		var slots = payload.zonePrices();
		assertEquals(c.slots().size(), slots.size());
		for (var i = 0; i < c.slots().size(); i++) {
			assertEquals(c.slots().get(i).at(), slots.get(i).at());
			assertEquals(c.slots().get(i).netCtPerKwh(), slots.get(i).netCtPerKwh(), 0.0001);
		}
	}

	// zone-price payload for the unlinked fallback customer
	@SuppressWarnings("unchecked")
	private SyncableRabotPriceData fetchZonePayload(String pricesJson) throws Exception {
		final var ctx = newSut(pricesJson);
		ctx.mock().setVerifiedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);

		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		var payload = entry.value();
		assertNotNull(payload);
		assertEquals(PriceSource.ZONE, payload.source());
		return payload;
	}

	@Test
	void testTokenCachedAndRefreshedOn401() throws Exception {
		var tokenCounter = new java.util.concurrent.atomic.AtomicInteger();
		var apiCalls = new java.util.concurrent.atomic.AtomicInteger();
		var fetcher = dummyEndpointFetcher();
		fetcher.addEndpointHandler(endpoint -> {
			final var url = endpoint.url();
			if (url.contains("/connect/token")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("access_token", "token-" + tokenCounter.incrementAndGet()) //
						.addProperty("expires_in", 3599) //
						.build().toString());
			}
			if (url.contains("/customers") && !url.contains("/contracts") && !url.contains("/link")) {
				return HttpResponse.ok(customersJson(CUSTOMER_NUMBER, true));
			}
			if (url.contains("/customers/link")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("authorizationUrl", "https://auth.rabot-charge.de/link?xyz") //
						.build().toString());
			}
			if (url.contains("/day-ahead-prices/limited")) {
				var auth = endpoint.properties().get("Authorization");
				if (apiCalls.incrementAndGet() == 1) {
					throw new HttpError.ResponseError(HttpStatus.UNAUTHORIZED, null);
				}
				if (!"Bearer token-2".equals(auth)) {
					throw new IllegalStateException("expected refreshed token, got " + auth);
				}
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.add("data", JsonUtils.buildJsonObject() //
								.addProperty("from", "2026-01-01 00:00") //
								.addProperty("to", "2026-01-02 00:00") //
								.add("prices", JsonUtils.buildJsonArray().build()) //
								.build()) //
						.build().toString());
			}
			throw new IllegalStateException("unexpected " + url);
		});
		var executor = dummyBridgeHttpExecutor();
		var factory = ofBridgeImpl(() -> fetcher, () -> executor);
		var sut = new RabotChargeBackendApiImpl(new SubscriptionManagerImpl(), factory,
				new RabotChargeBackendApiImpl.Settings("https://auth.example/connect/token",
						"https://api.example/partner/v1", "id", "secret", "", 5, 16),
				new DummyDebugExecutor());

		linkAndRegister(sut, executor, CUSTOMER_NUMBER, EDGE_ID);
		pump(executor);

		assertEquals(2, tokenCounter.get());
		assertEquals(2, apiCalls.get());
	}

	private void pumpExecutor() {
		pump(this.executor);
	}

	// consent-verified registration of a cleartext customer number; returns the
	// minted token
	private static String linkAndRegister(RabotChargeBackendApiImpl sut, DummyBridgeHttpExecutor executor,
			String customerNumber, String edgeId) throws Exception {
		final var linkFuture = sut.getCustomerLink("https://openems.example/redirect", edgeId);
		pump(executor);
		linkFuture.get();
		final var registration = sut.registerCustomer(customerNumber, null, edgeId);
		// the registration resolves the link nonce at the rabot api first
		pump(executor);
		return registration.get();
	}

	private static String tokenCustomerNumber(String token) throws OpenemsNamedException {
		final var payload = Base64.getUrlDecoder().decode(token.substring(0, token.indexOf('.')));
		return JsonUtils.getAsString(JsonUtils.parseToJsonObject(new String(payload, StandardCharsets.UTF_8)), "cn");
	}

	@SuppressWarnings("unchecked")
	private static DynamicSyncableSubscriptionHandler<SyncableRabotPriceData> subscribe(SutContext ctx, String edgeId) {
		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(edgeId);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		return (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();
	}

	record CacheWindowCase(String name, Duration fromOffset, Duration slotsUntilOffset, int expectedPolls,
			int expectedPriceFetches) {
	}

	static Stream<CacheWindowCase> cacheWindowCases() {
		return Stream.of(//
				new CacheWindowCase("truncatedWindowExpiresAtLastSlotEnd", Duration.ofHours(-2),
						Duration.ofMinutes(-30), 2, 2), //
				new CacheWindowCase("fullWindowIsServedFromCache", Duration.ofHours(-1), Duration.ofHours(1), 1, 1), //
				// empty prices list -> never cached, and no costs are fetched for it
				new CacheWindowCase("emptyWindowIsNotCached", Duration.ofHours(-1), Duration.ofHours(-2), 0, 2));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cacheWindowCases")
	void cacheWindowDecidesRefetch(CacheWindowCase c) throws Exception {
		var now = Instant.now();
		var from = now.plus(c.fromOffset());
		var to = now.plus(Duration.ofHours(47));
		var slots = new ArrayList<Instant>();
		for (var at = from; at.isBefore(now.plus(c.slotsUntilOffset())); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		var ctx = newSut(dayAheadPricesJson(from, to, slots));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		// second edge of the same customer, registered with its token
		ctx.sut().registerCustomer("", craftCustomerToken(CUSTOMER_NUMBER, "edge1"), "edge1").get();
		pump(ctx.executor());

		assertEquals(c.expectedPriceFetches(), ctx.priceFetchCount().get());
		var costsFetches = ctx.requestedUrls().stream().filter(url -> url.contains("/costs")).count();
		assertEquals(c.expectedPolls(), costsFetches);
	}

	@Test
	@SuppressWarnings("unchecked")
	void emptyPriceWindowKeepsLastPushedPrices() throws Exception {
		final var pricesJson = new java.util.concurrent.atomic.AtomicReference<>(MARKET_PRICES_JSON);
		final var ctx = newSut(pricesJson::get, "");

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		final var entryBefore = handler.getEntry().getValue();
		assertNotNull(entryBefore);
		assertEquals(PriceSource.CONTRACT, entryBefore.value().source());

		pricesJson.set(dayAheadPricesJson(Instant.now().minus(Duration.ofHours(1)),
				Instant.now().plus(Duration.ofHours(47)), List.of()));
		ctx.sut().pollAllCustomers();
		pump(ctx.executor());

		assertSame(entryBefore, handler.getEntry().getValue());
		assertEquals(1, ctx.requestedUrls().stream().filter(url -> url.contains("/costs")).count());
	}

	@Test
	void concurrentZoneFallbackPollsAreDeduplicated() {
		final var ctx = newSut(MARKET_PRICES_JSON);

		// two edges subscribe without registration while the first poll is in flight
		for (var edgeId : new String[] { "edge0", "edge1" }) {
			final var edgeClient = mock(EdgeClient.class);
			when(edgeClient.getEdgeId()).thenReturn(edgeId);
			ctx.subscriptionManager().subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		}
		pump(ctx.executor());

		assertEquals(1, ctx.priceFetchCount().get());
	}

	@Test
	void zonePricesAreFetchedOnceForMultipleCustomers() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(1));
		final var to = now.plus(Duration.ofHours(47));
		final var slots = new ArrayList<Instant>();
		for (var at = from; at.isBefore(now.plus(Duration.ofHours(1))); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		final var ctx = newSut(dayAheadPricesJson(from, to, slots));

		// two different customers: the zone prices are customer-independent
		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, "edge0");
		ctx.mock().setVerifiedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);
		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, "edge1");
		pump(ctx.executor());

		assertEquals(1, ctx.priceFetchCount().get());
	}

	@Test
	void linkedCustomerStateIsRefetchedAfterAVerification() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, "edge0");
		pump(ctx.executor());
		assertEquals(1, ctx.customerListFetchCount());

		// a token registration verifies nothing and reuses the cached linked state
		ctx.sut().registerCustomer("", craftCustomerToken(CUSTOMER_NUMBER, "edge1"), "edge1").get();
		pump(ctx.executor());
		assertEquals(1, ctx.customerListFetchCount());

		// a verified registration must not keep serving the cached linked state
		ctx.mock().setVerifiedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);
		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, "edge2");
		pump(ctx.executor());
		assertEquals(2, ctx.customerListFetchCount());
	}

	@Test
	void forcedDailyPollIsNotSwallowedByInFlightPoll() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		ctx.executor().update();

		// the forced daily poll must not join the in-flight non-forced poll
		ctx.sut().pollAllCustomers();
		pump(ctx.executor());

		var costsFetches = ctx.requestedUrls().stream().filter(url -> url.contains("/costs")).count();
		assertEquals(2, costsFetches);
		assertEquals(2, ctx.priceFetchCount().get());
	}

	@Test
	void windowEndSchedulesRefreshPoll() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(1));
		final var slots = new ArrayList<Instant>();
		for (var at = from; at.isBefore(now.plus(Duration.ofHours(1))); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		final var ctx = newSut(dayAheadPricesJson(from, now.plus(Duration.ofHours(47)), slots));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var registration = ctx.sut().getRegistration(EDGE_ID);
		assertNotNull(registration);
		final var refresh = registration.windowRefresh.get();
		assertNotNull(refresh);
		final var expectedDelayMs = Duration.between(Instant.now(), registration.getWindowTo()).toMillis();
		final var delayMs = refresh.getDelay(TimeUnit.MILLISECONDS);
		assertTrue(delayMs > 0 && delayMs <= expectedDelayMs + 2_000, //
				"refresh delay " + delayMs + " ms should match the window end in ~" + expectedDelayMs + " ms");
	}

	@Test
	void windowRefreshPollsExpiredWindow() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(2));
		final var ctx = newSut(dayAheadPricesJson(from, now.plus(Duration.ofHours(47)), List.of(from)));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertEquals(1, ctx.priceFetchCount().get());

		final var registration = ctx.sut().getRegistration(EDGE_ID);
		registration.setWindowFrom(now.minus(Duration.ofHours(1)));
		registration.setWindowTo(now.minus(Duration.ofMinutes(30)));

		ctx.sut().handleWindowRefresh(registration);
		pump(ctx.executor());
		assertEquals(2, ctx.priceFetchCount().get());
	}

	@Test
	void windowRefreshIsNoOpWhileWindowValid() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(1));
		final var slots = new ArrayList<Instant>();
		for (var at = from; at.isBefore(now.plus(Duration.ofHours(1))); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		final var ctx = newSut(dayAheadPricesJson(from, now.plus(Duration.ofHours(47)), slots));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertEquals(1, ctx.priceFetchCount().get());

		ctx.sut().handleWindowRefresh(ctx.sut().getRegistration(EDGE_ID));
		pump(ctx.executor());
		assertEquals(1, ctx.priceFetchCount().get());
	}

	@Test
	void windowRefreshSkipsDroppedRegistration() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(1));
		final var slots = new ArrayList<Instant>();
		for (var at = from; at.isBefore(now.plus(Duration.ofHours(1))); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		final var ctx = newSut(dayAheadPricesJson(from, now.plus(Duration.ofHours(47)), slots));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertEquals(1, ctx.priceFetchCount().get());

		final var dropped = ctx.sut().getRegistration(EDGE_ID);
		ctx.sut().registerCustomer("", null, EDGE_ID).get();
		assertNull(ctx.sut().getRegistration(EDGE_ID));

		ctx.sut().handleWindowRefresh(dropped);
		pump(ctx.executor());
		assertEquals(1, ctx.priceFetchCount().get());
	}

	private static void pump(DummyBridgeHttpExecutor executor) {
		for (int i = 0; i < 10; i++) {
			executor.update();
		}
	}

	@Test
	void unlinkedEdgeIsServedZonePricesOfExpiredWindow() throws Exception {
		// the api delivers no slot for the current quarter any more (evening): the
		// pushed window ends in the past
		final var now = Instant.now();
		final var slots = new ArrayList<Instant>();
		for (var at = now.minus(Duration.ofHours(4)); at
				.isBefore(now.minus(Duration.ofHours(2))); at = at.plus(Duration.ofMinutes(15))) {
			slots.add(at);
		}
		final var ctx = newSut(
				dayAheadPricesJson(now.minus(Duration.ofHours(24)), now.minus(Duration.ofHours(2)), slots));

		// an edge without a customer registration falls back to the zone prices
		final var handler = subscribe(ctx, EDGE_ID);
		pump(ctx.executor());

		final var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertEquals(PriceSource.ZONE, entry.value().source());
		assertTrue(entry.value().costComponents().isEmpty());
		assertEquals(slots.size(), entry.value().zonePrices().size());
		assertEquals(10.0, entry.value().zonePrices().getFirst().netCtPerKwh(), 0.0001);
	}

	@Test
	void expiredWindowIsRetriedOnSlotCadence() throws Exception {
		// an expired window must not wait an hour: the api publishes the next quarter
		// soon, and until then the pushed prices end in the past
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(2));
		final var ctx = newSut(dayAheadPricesJson(from, now.plus(Duration.ofHours(47)), List.of(from)));

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var registration = ctx.sut().getRegistration(EDGE_ID);
		assertNotNull(registration);
		assertTrue(registration.expiredWindowRetryPending.get());
		final var retryDelayMs = retryDelayMillis(ctx.sut(), registration);
		assertTrue(retryDelayMs <= Duration.ofMinutes(16).toMillis(),
				"retry delay " + retryDelayMs + " ms should stay within the slot cadence");
	}

	@Test
	void expiredWindowRetryIsNotBlockedByPendingCostsRetry() throws Exception {
		final var now = Instant.now();
		final var from = now.minus(Duration.ofHours(2));
		final var to = now.plus(Duration.ofHours(47));
		final var prices = new java.util.concurrent.atomic.AtomicReference<>(
				dayAheadPricesJson(from, to, List.of(now.minus(Duration.ofMinutes(5)))));
		final var mock = new RabotMock();
		mock.setCostsFailing(true);
		final var ctx = newSut(prices::get, "", mock);

		// the failing costs arm the hourly retry while the window is still valid
		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		final var registration = ctx.sut().getRegistration(EDGE_ID);
		assertNotNull(registration);
		assertTrue(registration.retryPending.get());
		assertFalse(registration.expiredWindowRetryPending.get());

		// the window ends and the api has no newer slot yet
		prices.set(dayAheadPricesJson(from, to, List.of(from)));
		clearZonePricesCache(ctx.sut());
		registration.setWindowTo(now.minus(Duration.ofSeconds(1)));
		ctx.sut().handleWindowRefresh(registration);
		pump(ctx.executor());

		assertTrue(registration.expiredWindowRetryPending.get());
	}

	// the zone prices are cached until the last delivered slot ends
	private static void clearZonePricesCache(RabotChargeBackendApiImpl sut) throws Exception {
		final var cacheField = RabotChargeBackendApiImpl.class.getDeclaredField("cachedZonePrices");
		cacheField.setAccessible(true);
		cacheField.set(sut, null);
	}

	@Test
	void linkPushesContractPricesImmediately() throws Exception {
		// an edge that started unlinked keeps its zone-only registration; the link is
		// granted during the same backend run (the link check would otherwise be
		// served from the 5-minute linked cache)
		final var ctx = newSut(MARKET_PRICES_JSON);
		ctx.mock().setVerifiedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);
		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var handler = subscribe(ctx, EDGE_ID);
		pump(ctx.executor());
		final var zoneEntry = handler.getEntry().getValue();
		assertNotNull(zoneEntry);
		assertEquals(PriceSource.ZONE, zoneEntry.value().source());

		// rabot reports the customer as linked now
		ctx.mock().setLinkedCustomerNumber(UNLINKED_CUSTOMER_NUMBER);
		linkAndRegister(ctx.sut(), ctx.executor(), UNLINKED_CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		pump(ctx.executor());

		final var registration = ctx.sut().getRegistration(EDGE_ID);
		assertNotNull(registration);
		assertTrue(registration.isLinked());
		final var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertEquals(PriceSource.CONTRACT, entry.value().source());
		assertFalse(entry.value().costComponents().isEmpty());
	}

	// delay of the armed retry, read from the registration's scheduler side
	private static long retryDelayMillis(RabotChargeBackendApiImpl sut, CustomerRegistration registration)
			throws Exception {
		final var schedulerField = RabotChargeBackendApiImpl.class.getDeclaredField("scheduler");
		schedulerField.setAccessible(true);
		final var scheduler = (java.util.concurrent.ScheduledThreadPoolExecutor) schedulerField.get(sut);
		final var queueMethod = java.util.concurrent.ScheduledThreadPoolExecutor.class.getMethod("getQueue");
		queueMethod.setAccessible(true);
		@SuppressWarnings("unchecked")
		final var queue = (java.util.concurrent.BlockingQueue<Runnable>) queueMethod.invoke(scheduler);
		for (var task : queue) {
			if (task instanceof java.util.concurrent.ScheduledFuture<?> future) {
				final var delayMs = future.getDelay(TimeUnit.MILLISECONDS);
				if (delayMs > 0 && delayMs <= Duration.ofHours(2).toMillis()) {
					return delayMs;
				}
			}
		}
		throw new AssertionError("no retry armed for " + registration.customerNumber);
	}

	@Test
	void cleartextRegistrationWithoutLinkFlowIsRejected() {
		final var ctx = newSut(MARKET_PRICES_JSON);
		final var thrown = assertThrows(java.util.concurrent.ExecutionException.class,
				() -> ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID).get());
		assertTrue(thrown.getCause() instanceof OpenemsNamedException ne
				&& ne.getError() == OpenemsError.BACKEND_RABOT_NO_PENDING_LINK_FLOW);
	}

	@Test
	void cleartextRegistrationOfCustomerBoundToAnotherEdgeIsRejected() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		final var linkFuture = ctx.sut().getCustomerLink("https://openems.example/redirect", "edge1");
		pump(ctx.executor());
		linkFuture.get();

		final var registration = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, "edge1");
		pump(ctx.executor());
		final var thrown = assertThrows(java.util.concurrent.ExecutionException.class, registration::get);
		assertTrue(thrown.getCause() instanceof OpenemsNamedException ne
				&& ne.getError() == OpenemsError.BACKEND_RABOT_CUSTOMER_ALREADY_BOUND);

		assertEquals(CUSTOMER_NUMBER, ctx.sut().getRegistration(EDGE_ID).customerNumber);
		assertNull(ctx.sut().getRegistration("edge1"));
	}

	@Test
	void unregisterFreesCustomerNumberForAnotherEdge() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertNull(ctx.sut().registerCustomer("", null, EDGE_ID).get());

		assertNotNull(linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, "edge1"));
		assertEquals(CUSTOMER_NUMBER, ctx.sut().getRegistration("edge1").customerNumber);
	}

	@Test
	void linkRequestCarriesTheConsentNonce() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		final var linkFuture = ctx.sut().getCustomerLink("https://openems.example/redirect", EDGE_ID);
		pump(ctx.executor());
		linkFuture.get();

		final var linkBody = ctx.requests().stream() //
				.filter(request -> request.url().contains("/customers/link")) //
				.map(RecordedRequest::body) //
				.findFirst().orElseThrow();
		final var nonce = JsonUtils.getAsString(JsonUtils.parseToJsonObject(linkBody), "externalCustomerId");
		assertFalse(nonce.isBlank());

		// the registration resolves exactly this nonce at the rabot api
		final var registration = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID);
		pump(ctx.executor());
		registration.get();
		assertTrue(ctx.requestedUrls().stream().anyMatch(url -> url.contains("filter.externalId=" + nonce)));
	}

	@Test
	void registrationUsesTheNumberVerifiedThroughTheConsent() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		final var verifiedCustomerNumber = "88888888";
		ctx.mock().setVerifiedCustomerNumber(verifiedCustomerNumber);

		// the edge claims another customer number; the verified one wins
		final var token = linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		assertEquals(verifiedCustomerNumber, ctx.sut().getRegistration(EDGE_ID).customerNumber);
		assertEquals(verifiedCustomerNumber, tokenCustomerNumber(token));
	}

	@Test
	void retryWithoutLinkFlowKeepsTheVerifiedBinding() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		final var token = linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		final var verifications = ctx.verificationCount();

		// the response of the first registration got lost: the edge repeats the request
		final var retryToken = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID).get();

		assertEquals(token, retryToken);
		assertEquals(CUSTOMER_NUMBER, ctx.sut().getRegistration(EDGE_ID).customerNumber);
		assertEquals(verifications, ctx.verificationCount());
	}

	@Test
	void failedVerificationKeepsTheLinkFlowForARetry() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		ctx.mock().getVerificationFailures().set(1);

		final var linkFuture = ctx.sut().getCustomerLink("https://openems.example/redirect", EDGE_ID);
		pump(ctx.executor());
		linkFuture.get();

		final var failed = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID);
		pump(ctx.executor());
		assertThrows(java.util.concurrent.ExecutionException.class, failed::get);
		assertNull(ctx.sut().getRegistration(EDGE_ID));

		// the link consent is still verifiable, so no new link flow is needed
		final var retry = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID);
		pump(ctx.executor());
		assertNotNull(retry.get());
		assertEquals(CUSTOMER_NUMBER, ctx.sut().getRegistration(EDGE_ID).customerNumber);
	}

	@Test
	void registrationWithoutConsentIsRejectedAndKeepsTheZonePrices() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		// the nonce never went through a consent at rabot
		ctx.mock().setVerifiedCustomerNumber(null);
		final var handler = subscribe(ctx, EDGE_ID);
		pump(ctx.executor());

		final var linkFuture = ctx.sut().getCustomerLink("https://openems.example/redirect", EDGE_ID);
		pump(ctx.executor());
		linkFuture.get();

		final var registration = ctx.sut().registerCustomer(CUSTOMER_NUMBER, null, EDGE_ID);
		pump(ctx.executor());
		final var thrown = assertThrows(java.util.concurrent.ExecutionException.class, registration::get);
		assertTrue(thrown.getCause() instanceof OpenemsNamedException ne
				&& ne.getError() == OpenemsError.BACKEND_RABOT_LINK_FLOW_NOT_VERIFIED);
		assertNull(ctx.sut().getRegistration(EDGE_ID));

		pump(ctx.executor());
		final var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertNotNull(entry.value());
		assertEquals(PriceSource.ZONE, entry.value().source());
	}

	@Test
	void customerLinkIsRemovedWhenTheLastEdgeLeaves() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());
		assertEquals(0, ctx.linkDeleteCount());

		ctx.sut().registerCustomer("", null, EDGE_ID).get();
		pump(ctx.executor());

		assertEquals(1, ctx.linkDeleteCount());
		assertTrue(ctx.requests().stream() //
				.filter(request -> request.method() == HttpMethod.DELETE) //
				.anyMatch(request -> request.url().endsWith("/customers/" + CUSTOMER_NUMBER + "/link")));
	}

	@Test
	void customerLinkIsKeptWhileAnotherEdgeUsesTheCustomer() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);
		linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		pump(ctx.executor());

		ctx.sut().registerCustomer("", craftCustomerToken(CUSTOMER_NUMBER, "edge1"), "edge1").get();
		pump(ctx.executor());

		ctx.sut().registerCustomer("", null, EDGE_ID).get();
		pump(ctx.executor());
		// the rabot link belongs to the customer, not to the edge that left
		assertEquals(0, ctx.linkDeleteCount());

		ctx.sut().registerCustomer("", null, "edge1").get();
		pump(ctx.executor());
		assertEquals(1, ctx.linkDeleteCount());
	}

	@Test
	void linkFlowTtlIsFifteenMinutes() {
		final var startedAt = Instant.parse("2026-01-01T10:00:00Z");
		assertTrue(RabotChargeBackendApiImpl.isLinkFlowFresh(startedAt, startedAt.plus(Duration.ofMinutes(14))));
		assertFalse(RabotChargeBackendApiImpl.isLinkFlowFresh(startedAt, startedAt.plus(Duration.ofMinutes(16))));
	}

	@Test
	void customerTokenRoundtripAndTamper() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON);

		final var token = linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		assertNotNull(token);

		// reconnect with the token works; no new token is minted
		assertNull(ctx.sut().registerCustomer("", token, EDGE_ID).get());

		final var tampered = token.substring(0, token.length() - 2) + "xx";
		final var thrown = assertThrows(java.util.concurrent.ExecutionException.class,
				() -> ctx.sut().registerCustomer("", tampered, EDGE_ID).get());
		assertTrue(thrown.getCause() instanceof OpenemsNamedException ne //
				&& ne.getCode() == OpenemsError.COMMON_AUTHENTICATION_FAILED.getCode());

		// a token bound to another edge is rejected with the specific error
		final var otherEdgeToken = craftCustomerToken(CUSTOMER_NUMBER, "edge1");
		final var otherEdgeThrown = assertThrows(java.util.concurrent.ExecutionException.class,
				() -> ctx.sut().registerCustomer("", otherEdgeToken, EDGE_ID).get());
		assertTrue(otherEdgeThrown.getCause() instanceof OpenemsNamedException ne //
				&& ne.getCode() == OpenemsError.COMMON_AUTHENTICATION_FAILED.getCode() //
				&& Arrays.toString(ne.getParams()).contains("bound to another edge"));

		assertNull(ctx.sut().registerCustomer("", null, EDGE_ID).get());
	}

	@Test
	void dedicatedCustomerTokenSecretIsUsedForSigning() throws Exception {
		final var ctx = newSut(MARKET_PRICES_JSON, "dedicated-token-secret");

		final var token = linkAndRegister(ctx.sut(), ctx.executor(), CUSTOMER_NUMBER, EDGE_ID);
		assertNotNull(token);
		assertNull(ctx.sut().registerCustomer("", token, EDGE_ID).get());

		final var legacyToken = craftCustomerToken(CUSTOMER_NUMBER, EDGE_ID);
		final var thrown = assertThrows(java.util.concurrent.ExecutionException.class,
				() -> ctx.sut().registerCustomer("", legacyToken, EDGE_ID).get());
		assertTrue(thrown.getCause() instanceof OpenemsNamedException ne //
				&& ne.getCode() == OpenemsError.COMMON_AUTHENTICATION_FAILED.getCode());
	}

	@Test
	@SuppressWarnings("unchecked")
	void tokenOnlyRegistrationAfterBackendRestartGetsContractPrices() throws Exception {
		// fresh instance: only the persisted token is available
		final var ctx = newSut(MARKET_PRICES_JSON);

		final var token = craftCustomerToken(CUSTOMER_NUMBER, EDGE_ID);
		ctx.sut().registerCustomer("", token, EDGE_ID).get();
		pump(ctx.executor());

		final var edgeClient = mock(EdgeClient.class);
		when(edgeClient.getEdgeId()).thenReturn(EDGE_ID);
		final var subscription = ctx.subscriptionManager()
				.subscribe(new SyncableSubscriptionKey(new SyncableKey.RabotPrices()), edgeClient);
		final var handler = (DynamicSyncableSubscriptionHandler<SyncableRabotPriceData>) subscription.clientHandler();

		final var entry = handler.getEntry().getValue();
		assertNotNull(entry);
		assertEquals(PriceSource.CONTRACT, entry.value().source());
		assertEquals(9, entry.value().costComponents().size());
		assertTrue(ctx.requestedUrls().stream() //
				.anyMatch(url -> url.contains("/customers/" + CUSTOMER_NUMBER + "/contracts/15333823/costs")));
	}

	// crafts a customer token like mintCustomerToken does
	private static String craftCustomerToken(String customerNumber, String edgeId) {
		return craftCustomerToken(JsonUtils.buildJsonObject() //
				.addProperty("cn", customerNumber) //
				.addProperty("edge", edgeId) //
				.build());
	}

	private static String craftCustomerToken(JsonObject payload) {
		final var payloadBytes = payload.toString().getBytes(StandardCharsets.UTF_8);
		try {
			final var mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec("dummy_client_secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			final var hmac = Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(payloadBytes));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes) + "." + hmac;
		} catch (GeneralSecurityException e) {
			throw new RuntimeException(e);
		}
	}

	// day-ahead prices response with naive Europe/Berlin timestamps, as the rabot
	// API returns them
	private static String dayAheadPricesJson(Instant from, Instant to, List<Instant> slots) {
		var zone = ZoneId.of("Europe/Berlin");
		var formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
		var prices = JsonUtils.buildJsonArray();
		for (var at : slots) {
			prices.add(JsonUtils.buildJsonObject() //
					.addProperty("at", formatter.format(at.atZone(zone))) //
					.addProperty("price", 10.0) //
					.build());
		}
		var data = JsonUtils.buildJsonObject() //
				.addProperty("from", formatter.format(from.atZone(zone))) //
				.addProperty("to", formatter.format(to.atZone(zone))) //
				.addProperty("pricesUnit", "Cent/Kwh") //
				.addProperty("pricesKind", "Net") //
				.add("prices", prices.build()) //
				.build();
		return JsonUtils.buildJsonObject() //
				.add("data", data) //
				.build().toString();
	}

	private record RecordedRequest(HttpMethod method, String url, String body) {
	}

	private static final class RabotMock {

		private String verifiedCustomerNumber = CUSTOMER_NUMBER;
		private String linkedCustomerNumber = CUSTOMER_NUMBER;
		private final AtomicInteger verificationFailures = new AtomicInteger();
		private volatile boolean costsFailing;

		boolean isCostsFailing() {
			return this.costsFailing;
		}

		void setCostsFailing(boolean costsFailing) {
			this.costsFailing = costsFailing;
		}

		String getVerifiedCustomerNumber() {
			return this.verifiedCustomerNumber;
		}

		void setVerifiedCustomerNumber(String customerNumber) {
			this.verifiedCustomerNumber = customerNumber;
		}

		String getLinkedCustomerNumber() {
			return this.linkedCustomerNumber;
		}

		void setLinkedCustomerNumber(String customerNumber) {
			this.linkedCustomerNumber = customerNumber;
		}

		AtomicInteger getVerificationFailures() {
			return this.verificationFailures;
		}
	}

	private record SutContext(RabotChargeBackendApiImpl sut, DummyBridgeHttpExecutor executor,
			SubscriptionManagerImpl subscriptionManager, List<RecordedRequest> requests, AtomicInteger priceFetchCount,
			RabotMock mock) {

		List<String> requestedUrls() {
			return this.requests.stream().map(RecordedRequest::url).toList();
		}

		long linkDeleteCount() {
			return this.requests.stream() //
					.filter(request -> request.method() == HttpMethod.DELETE) //
					.filter(request -> request.url().endsWith("/link")) //
					.count();
		}

		long customerListFetchCount() {
			return this.requests.stream() //
					.filter(request -> request.url().contains("/customers?")) //
					.filter(request -> !request.url().contains("filter.externalId=")) //
					.count();
		}

		long verificationCount() {
			return this.requests.stream() //
					.filter(request -> request.url().contains("filter.externalId=")) //
					.count();
		}
	}

	private static SutContext newSut(String pricesJson) {
		return newSut(() -> pricesJson, "", new RabotMock());
	}

	private static SutContext newSut(String pricesJson, String customerTokenSecret) {
		return newSut(() -> pricesJson, customerTokenSecret, new RabotMock());
	}

	private static SutContext newSut(java.util.function.Supplier<String> pricesJson, String customerTokenSecret) {
		return newSut(pricesJson, customerTokenSecret, new RabotMock());
	}

	private static SutContext newSut(java.util.function.Supplier<String> pricesJson, String customerTokenSecret,
			RabotMock mock) {
		final var requests = java.util.Collections.synchronizedList(new java.util.ArrayList<RecordedRequest>());
		final var priceFetchCount = new AtomicInteger();
		final var fetcher = dummyEndpointFetcher();
		fetcher.addEndpointHandler(endpoint -> {
			final var url = endpoint.url();
			requests.add(new RecordedRequest(endpoint.method(), url, endpoint.body()));
			if (url.contains("/connect/token")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("access_token", "mock_partner_token") //
						.addProperty("expires_in", 3599) //
						.build().toString());
			}
			if (url.contains("/customers/link")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("authorizationUrl", "https://auth.rabot-charge.de/link?xyz") //
						.build().toString());
			}
			if (url.endsWith("/link")) {
				return HttpResponse.ok(JsonUtils.buildJsonObject() //
						.addProperty("data", true) //
						.build().toString());
			}
			if (url.contains("/costs")) {
				if (mock.isCostsFailing()) {
					throw new HttpError.ResponseError(HttpStatus.INTERNAL_SERVER_ERROR, null);
				}
				return HttpResponse.ok(COSTS_JSON);
			}
			if (url.contains("/contracts")) {
				return HttpResponse.ok(CONTRACTS_JSON);
			}
			if (url.contains("/day-ahead-prices/limited")) {
				priceFetchCount.incrementAndGet();
				return HttpResponse.ok(pricesJson.get());
			}
			if (url.contains("filter.externalId=")) {
				if (mock.getVerificationFailures().get() > 0) {
					mock.getVerificationFailures().decrementAndGet();
					throw new HttpError.ResponseError(HttpStatus.INTERNAL_SERVER_ERROR, null);
				}
				return HttpResponse.ok(mock.getVerifiedCustomerNumber() == null ? emptyCustomersJson()
						: customersJson(mock.getVerifiedCustomerNumber(), true));
			}
			if (url.contains("/customers")) {
				return HttpResponse.ok(mock.getLinkedCustomerNumber() == null ? emptyCustomersJson()
						: customersJson(mock.getLinkedCustomerNumber(), true));
			}
			throw new IllegalStateException("Unexpected url: " + url);
		});
		final var executor = dummyBridgeHttpExecutor();
		final var factory = ofBridgeImpl(() -> fetcher, () -> executor);
		final var subscriptionManager = new SubscriptionManagerImpl();
		final var sut = new RabotChargeBackendApiImpl(subscriptionManager, factory,
				new RabotChargeBackendApiImpl.Settings("https://auth.rabot-charge.de/connect/token",
						"https://api.rabot-charge.de/partner/v1", "dummy_client_id", "dummy_client_secret",
						customerTokenSecret, 5, 16),
				new DummyDebugExecutor());
		return new SutContext(sut, executor, subscriptionManager, requests, priceFetchCount, mock);
	}

	private static class DummyDebugExecutor extends DebugExecutor {

		public DummyDebugExecutor() {
			super("", null);
		}

		@Override
		public <T, E extends Exception> CompletableFuture<T> submit(String id, ThrowingSupplier<T, E> command) {
			try {
				return CompletableFuture.completedFuture(command.get());
			} catch (Exception e) {
				return CompletableFuture.failedFuture(e);
			}
		}

		@Override
		public <E extends Exception> CompletableFuture<Void> submit(String id, ThrowingRunnable<E> command) {
			try {
				command.run();
				return CompletableFuture.completedFuture(null);
			} catch (Exception e) {
				return CompletableFuture.failedFuture(e);
			}
		}
	}

}
