package io.openems.edge.timeofusetariff.rabotcharge;

import static io.openems.common.test.TestUtils.createDummyClock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.RabotCustomerLinkRequest;
import io.openems.common.jsonrpc.request.RabotRegisterCustomerRequest;
import io.openems.common.jsonrpc.response.RabotCustomerLinkResponse;
import io.openems.common.jsonrpc.response.RabotRegisterCustomerResponse;
import io.openems.common.jsonrpc.syncable.SyncableEntry;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSlot;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSource;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.oauth.ConnectionState;
import io.openems.edge.common.services.syncable.DummySyncableRepository;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyOAuthBackend;
import io.openems.edge.controller.api.backend.dummy.DummyControllerApiBackend;

public class TimeOfUseTariffRabotChargeImplTest {

	private static final ZoneId UTC = ZoneId.of("UTC");

	@Test
	public void testBackendFlowRegisterAndComputePrices() throws Exception {
		final var clock = createDummyClock();

		final var registeredRequest = new AtomicReference<RabotRegisterCustomerRequest>();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequest.set(r);
				return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
			}
			if (request instanceof RabotCustomerLinkRequest) {
				return CompletableFuture.completedFuture(
						new RabotCustomerLinkResponse(request.getId(), "https://auth.rabot-charge.de/link?xyz"));
			}
			return CompletableFuture.failedFuture(new RuntimeException("unexpected request"));
		});
		final var syncableRepository = new DummySyncableRepository();
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", syncableRepository) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("test-token") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							assertNotNull(registeredRequest.get());
							assertEquals("", registeredRequest.get().getCustomerNumber());
							assertEquals("test-token", registeredRequest.get().getCustomerToken());

							var from = LocalDate.now(UTC).minusDays(1).atStartOfDay(UTC).toInstant();
							var to = from.plusSeconds(2 * 24 * 3600);
							var payload = SyncableRabotPriceData.contract(from, to,
									List.of(new PriceSlot(from, 15.9630)),
									Map.of("variableGridFee", 11.8643, "concessionFee", 2.8441));
							var key = new SyncableKey.RabotPrices();
							syncableRepository.setEntry(key, new SyncableEntry<>(key, payload, from));

							assertEquals(337.0437, sut.getPrices().toMap().get(from), 0.001);
						}));

		assertEquals(ConnectionState.CONNECTED, sut.getOAuthConnectionState().asEnum());
		assertEquals(PriceSource.CONTRACT, sut.getPriceSource().asEnum());
	}

	@Test
	public void testZoneFallbackPayload() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(
				request -> CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId())));
		final var syncableRepository = new DummySyncableRepository();

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", syncableRepository) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("test-token") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var from = LocalDate.now(UTC).minusDays(1).atStartOfDay(UTC).toInstant();
							var to = from.plusSeconds(2 * 24 * 3600);
							var payload = SyncableRabotPriceData.zoneOnly(from, to,
									List.of(new PriceSlot(from, 15.9630)));
							var key = new SyncableKey.RabotPrices();
							syncableRepository.setEntry(key, new SyncableEntry<>(key, payload, from));

							assertEquals(189.9597, sut.getPrices().toMap().get(from), 0.001);
						}));
		assertEquals(PriceSource.ZONE, sut.getPriceSource().asEnum());
	}

	@Test
	public void testDeactivateUnsubscribesFromRabotPrices() throws Exception {
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(
				request -> CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId())));
		final var syncableRepository = new DummySyncableRepository();

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(createDummyClock())) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", syncableRepository) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("test-token") //
						.build()) //
				.deactivate();

		final var from = LocalDate.now(UTC).minusDays(1).atStartOfDay(UTC).toInstant();
		final var payload = SyncableRabotPriceData.zoneOnly(from, from.plusSeconds(2 * 24 * 3600),
				List.of(new PriceSlot(from, 15.9630)));
		final var key = new SyncableKey.RabotPrices();
		syncableRepository.setEntry(key, new SyncableEntry<>(key, payload, from));

		// a leaked listener would only write the next value, so apply it first
		sut.getPriceSourceChannel().nextProcessImage();
		assertNotEquals(PriceSource.ZONE, sut.getPriceSource().asEnum());
	}

	@Test
	public void testConnectCodeRegistersCustomer() throws Exception {
		final var clock = createDummyClock();
		final var registeredRequest = new AtomicReference<RabotRegisterCustomerRequest>();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequest.set(r);
				return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
			}
			if (request instanceof RabotCustomerLinkRequest) {
				return CompletableFuture.completedFuture(
						new RabotCustomerLinkResponse(request.getId(), "https://auth.rabot-charge.de/link?xyz"));
			}
			return CompletableFuture.failedFuture(new RuntimeException("unexpected request"));
		});

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var connectFuture = sut.initiateConnect();
							var response = connectFuture.join();
							sut.connectCode(response.state(), "75741496");
							assertNotNull(registeredRequest.get());
							assertEquals("75741496", registeredRequest.get().getCustomerNumber());
						}));

		assertEquals(ConnectionState.CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testDisconnectResetsPriceSourceAndConnectionState() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(
				request -> CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId())));
		final var syncableRepository = new DummySyncableRepository();

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", syncableRepository) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("test-token") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var from = LocalDate.now(UTC).minusDays(1).atStartOfDay(UTC).toInstant();
							var to = from.plusSeconds(2 * 24 * 3600);
							var payload = SyncableRabotPriceData.contract(from, to,
									List.of(new PriceSlot(from, 15.9630)), Map.of("variableGridFee", 11.8643));
							var key = new SyncableKey.RabotPrices();
							syncableRepository.setEntry(key, new SyncableEntry<>(key, payload, from));
						}))
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							assertEquals(PriceSource.CONTRACT, sut.getPriceSource().asEnum());

							sut.disconnect();
						}));

		assertEquals(ConnectionState.NOT_CONNECTED, sut.getOAuthConnectionState().asEnum());
		assertFalse(sut.getPriceSource().isDefined());
	}

	@Test
	public void testDisconnectInvalidatesPendingConnectFlow() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotCustomerLinkRequest) {
				return CompletableFuture.completedFuture(
						new RabotCustomerLinkResponse(request.getId(), "https://auth.rabot-charge.de/link?xyz"));
			}
			return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
		});

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var response = sut.initiateConnect().join();
							sut.disconnect();

							// a late OAuth callback with the old state must be rejected
							try {
								sut.connectCode(response.state(), "75741496");
								fail("expected RuntimeException");
							} catch (RuntimeException e) {
								assertEquals("No ongoing connection", e.getMessage());
							}
						}));

		assertEquals(ConnectionState.NOT_CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testParsePricesCalculation() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(
				request -> CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId())));
		final var syncableRepository = new DummySyncableRepository();

		final var from = LocalDate.now(UTC).minusDays(1).atStartOfDay(UTC).toInstant();
		final var to = from.plusSeconds(2 * 24 * 3600);
		final var slots = List.of(//
				new PriceSlot(from, 15.9630), //
				new PriceSlot(from.plusSeconds(900), 14.8470), //
				new PriceSlot(from.plusSeconds(1800), 14.3890));
		final var feesGross = 11.8643 + 2.8441;
		final var costs = Map.of("variableGridFee", 11.8643, "concessionFee", 2.8441);
		final var payload = SyncableRabotPriceData.contract(from, to, slots, costs);

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", syncableRepository) //
				.addReference("backendConnectionStateListener",
						new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("test-token") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var key = new SyncableKey.RabotPrices();
							syncableRepository.setEntry(key, new SyncableEntry<>(key, payload, from));

							var pricesMap = sut.getPrices().toMap();

							assertEquals(3, pricesMap.size());
							for (var slot : slots) {
								var expected = (slot.netCtPerKwh() * 1.19 + feesGross) * 10;
								assertEquals(expected, pricesMap.get(slot.at()), 0.001);
							}

							assertEquals(337.0437, pricesMap.values().stream().findFirst().orElse(0.0), 0.001);
						}));
	}

	@Test
	public void testReconnectWithoutCustomerSendsUnregister() throws Exception {
		final var clock = createDummyClock();
		final var registeredRequest = new AtomicReference<RabotRegisterCustomerRequest>();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequest.set(r);
			}
			return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
		});
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.build()) //
				.next(new TestCase());

		// no customer configured -> unregister ("") is sent, clearing a stale backend
		// mapping
		assertNotNull(registeredRequest.get());
		assertEquals("", registeredRequest.get().getCustomerNumber());
		assertEquals(ConnectionState.NOT_CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testConnectCodeMigratesToCustomerToken() throws Exception {
		final var clock = createDummyClock();
		final var registeredRequests = new ArrayList<RabotRegisterCustomerRequest>();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequests.add(r);
				return CompletableFuture
						.completedFuture(new RabotRegisterCustomerResponse(request.getId(), "dG9rZW4.YWJiejEyMw"));
			}
			if (request instanceof RabotCustomerLinkRequest) {
				return CompletableFuture.completedFuture(
						new RabotCustomerLinkResponse(request.getId(), "https://auth.rabot-charge.de/link?xyz"));
			}
			return CompletableFuture.failedFuture(new RuntimeException("unexpected request"));
		});
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							var response = sut.initiateConnect().join();
							sut.connectCode(response.state(), "75741496");

							assertEquals(1, registeredRequests.size());
							assertEquals("75741496", registeredRequests.get(0).getCustomerNumber());
							assertEquals("", registeredRequests.get(0).getCustomerToken());

							// reconnect: now the token is sent instead of the plain number
							backendConnectionStateListener.setConnectionState(
									new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());
							assertEquals(2, registeredRequests.size());
							assertEquals("", registeredRequests.get(1).getCustomerNumber());
							assertEquals("dG9rZW4.YWJiejEyMw", registeredRequests.get(1).getCustomerToken());
						}));

		assertEquals(ConnectionState.CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testTokenWrittenToConfigOnlyOnChange() throws Exception {
		final var clock = createDummyClock();
		final var registeredRequests = new ArrayList<RabotRegisterCustomerRequest>();
		final var responseToken = new AtomicReference<>("token-A");
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequests.add(r);
				return CompletableFuture
						.completedFuture(new RabotRegisterCustomerResponse(request.getId(), responseToken.get()));
			}
			return CompletableFuture.failedFuture(new RuntimeException("unexpected request"));
		});
		final var configurationAdmin = new DummyConfigurationAdmin();
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", configurationAdmin) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("token-A") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							// an unchanged response token must not be written to the config again
							// (config update -> re-activation -> registration loop)
							assertEquals(1, registeredRequests.size());
							assertEquals("token-A", registeredRequests.get(0).getCustomerToken());
							assertEquals(0, changeCount(configurationAdmin));

							backendConnectionStateListener.setConnectionState(
									new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());
							assertEquals(2, registeredRequests.size());
							assertEquals(0, changeCount(configurationAdmin));

							responseToken.set("token-B");
							backendConnectionStateListener.setConnectionState(
									new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());
							assertEquals(3, registeredRequests.size());
							assertEquals("token-A", registeredRequests.get(2).getCustomerToken());
							assertEquals(1, changeCount(configurationAdmin));
							assertEquals("token-B", configurationAdmin.getConfiguration("ctrl0", "?") //
									.getProperties().get("customerToken"));

							backendConnectionStateListener.setConnectionState(
									new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());
							assertEquals(4, registeredRequests.size());
							assertEquals("token-B", registeredRequests.get(3).getCustomerToken());
							assertEquals(1, changeCount(configurationAdmin));
						}));

		assertEquals(ConnectionState.CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testRejectedCustomerTokenIsCleared() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest) {
				return CompletableFuture.failedFuture(
						OpenemsError.COMMON_AUTHENTICATION_FAILED.exception("Invalid rabot customer token signature"));
			}
			return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
		});
		final var configurationAdmin = new DummyConfigurationAdmin();
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", configurationAdmin) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("invalid-token") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							// the rejected token is dropped from the config, so a new link flow can start
							assertEquals("", configurationAdmin.getConfiguration("ctrl0", "?") //
									.getProperties().get("customerToken"));
						}));

		assertEquals(ConnectionState.NOT_CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testTransientRegistrationErrorKeepsCustomerToken() throws Exception {
		final var clock = createDummyClock();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest) {
				// non-auth error (e.g. transport problem): must not clear the token
				return CompletableFuture.failedFuture(new RuntimeException("backend not reachable"));
			}
			return CompletableFuture.completedFuture(new GenericJsonrpcResponseSuccess(request.getId()));
		});
		final var configurationAdmin = new DummyConfigurationAdmin();
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", configurationAdmin) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.setCustomerToken("token-A") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							// the token is kept: the error was not an authentication failure
							assertEquals("token-A", configurationAdmin.getConfiguration("ctrl0", "?") //
									.getProperties().get("customerToken"));
							assertEquals(0, changeCount(configurationAdmin));
						}));

		// transient error: state stays VALIDATING instead of flapping to NOT_CONNECTED
		assertEquals(ConnectionState.VALIDATING, sut.getOAuthConnectionState().asEnum());
	}

	@Test
	public void testExpiredLinkFlowDropsStaleCustomerNumber() throws Exception {
		final var clock = createDummyClock();
		final var registeredRequests = new ArrayList<RabotRegisterCustomerRequest>();
		final var backend = new DummyControllerApiBackend("backend0");
		backend.setRequestHandler(request -> {
			if (request instanceof RabotRegisterCustomerRequest r) {
				registeredRequests.add(r);
				// link window at the backend was consumed or expired
				return CompletableFuture
						.failedFuture(OpenemsError.BACKEND_RABOT_NO_PENDING_LINK_FLOW.exception("edge0"));
			}
			if (request instanceof RabotCustomerLinkRequest) {
				return CompletableFuture.completedFuture(
						new RabotCustomerLinkResponse(request.getId(), "https://auth.rabot-charge.de/link?xyz"));
			}
			return CompletableFuture.failedFuture(new RuntimeException("unexpected request"));
		});
		final var backendConnectionStateListener = new io.openems.edge.controller.api.backend.services.DummyBackendConnectionStateListener();
		backendConnectionStateListener.setConnectionState(
				new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());

		final var sut = new TimeOfUseTariffRabotChargeImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("configurationAdmin", new DummyConfigurationAdmin()) //
				.addReference("authBackend", new DummyOAuthBackend()) //
				.addReference("controllerApiBackend", backend) //
				.addReference("syncableRepository", new DummySyncableRepository()) //
				.addReference("backendConnectionStateListener", backendConnectionStateListener) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setbackendOAuthClientIdentifier("rabot_prod") //
						.build()) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							final var response = sut.initiateConnect().join();
							sut.connectCode(response.state(), "75741496");
							// reconnect after the named error must not re-send the stale customer
							// number
							backendConnectionStateListener.setConnectionState(
									new io.openems.edge.controller.api.backend.services.BackendConnectionState.Connected());
							final var last = registeredRequests.getLast();
							assertEquals("", last.getCustomerNumber());
							assertEquals("", last.getCustomerToken());
						}));

		// permanent error: NOT_CONNECTED, so a new OAuth customer-link flow can start
		assertEquals(ConnectionState.NOT_CONNECTED, sut.getOAuthConnectionState().asEnum());
	}

	private static long changeCount(DummyConfigurationAdmin configurationAdmin) throws Exception {
		return ((DummyConfigurationAdmin.DummyConfiguration) configurationAdmin.getConfiguration("ctrl0", "?")) //
				.getChangeCount();
	}
}
