package io.openems.edge.evse.bridge.ocpp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.java_websocket.protocols.Protocol;
import org.junit.jupiter.api.Test;

import eu.chargetime.ocpp.model.core.BootNotificationRequest;
import eu.chargetime.ocpp.model.core.ChargingProfile;
import eu.chargetime.ocpp.model.core.ChargingProfileKindType;
import eu.chargetime.ocpp.model.core.ChargingProfilePurposeType;
import eu.chargetime.ocpp.model.core.ChargingRateUnitType;
import eu.chargetime.ocpp.model.core.ChargingSchedule;
import eu.chargetime.ocpp.model.core.ChargingSchedulePeriod;
import eu.chargetime.ocpp.model.smartcharging.SetChargingProfileRequest;
import io.openems.common.test.TestUtils;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.evse.bridge.ocpp.api.OcppEventListener;

class BridgeOcppImplTest {

	private static class ChargePoint extends WebSocketClient {

		private final List<String> receivedMessages = new CopyOnWriteArrayList<>();

		public ChargePoint(String url) {
			super(URI.create(url), new Draft_6455(List.of(), List.of(new Protocol("ocpp1.6"))));
		}

		@Override
		public void onOpen(ServerHandshake handshake) {
		}

		@Override
		public void onMessage(String message) {
			this.receivedMessages.add(message);
		}

		@Override
		public void onClose(int code, String reason, boolean remote) {
		}

		@Override
		public void onError(Exception ex) {
		}
	}

	private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
		for (var i = 0; i < 100 && !condition.getAsBoolean(); i++) {
			Thread.sleep(100);
		}
		assertTrue(condition.getAsBoolean());
	}

	private static ChargePoint connect(String url) throws InterruptedException {
		// The server opens its port asynchronously
		for (var i = 0; i < 50; i++) {
			var chargePoint = new ChargePoint(url);
			if (chargePoint.connectBlocking(2, TimeUnit.SECONDS)) {
				return chargePoint;
			}
			chargePoint.close();
			Thread.sleep(100);
		}
		throw new AssertionError("Unable to connect to " + url);
	}

	@Test
	void testConnectBootAndSetChargingProfile() throws Exception {
		final var port = TestUtils.findRandomOpenPortOnAllLocalInterfaces();
		final var sut = new BridgeOcppImpl();
		final var test = new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.activate(MyConfig.create() //
						.setId("ocpp0") //
						.setPort(port) //
						.build());

		final var connected = new AtomicBoolean(false);
		final var disconnected = new AtomicBoolean(false);
		final var bootNotification = new AtomicReference<BootNotificationRequest>();
		sut.addChargePointListener("cp0", new OcppEventListener() {
			@Override
			public void onConnected(String chargeBoxId) {
				connected.set(true);
			}

			@Override
			public void onDisconnected(String chargeBoxId) {
				disconnected.set(true);
			}

			@Override
			public void onBootNotification(String chargeBoxId, BootNotificationRequest request) {
				bootNotification.set(request);
			}
		});

		final var url = "ws://127.0.0.1:" + port + "/cp0";
		ChargePoint chargePoint = null;
		try {
			chargePoint = connect(url);
			final var cp = chargePoint;
			waitUntil(() -> sut.isConnected("cp0"));
			waitUntil(connected::get);

			// charge point sends BootNotification
			cp.send(
					"[2,\"1\",\"BootNotification\",{\"chargePointVendor\":\"Ambibox\",\"chargePointModel\":\"ambiCHARGE Home\"}]");
			waitUntil(() -> bootNotification.get() != null);
			assertEquals("Ambibox", bootNotification.get().getChargePointVendor());
			// charge point receives the confirmation
			waitUntil(() -> cp.receivedMessages.stream().anyMatch(m -> m.contains("[3,\"1\"")));

			// bridge sends SetChargingProfile (4140 W, TxDefaultProfile, Absolute, W)
			var period = new ChargingSchedulePeriod(0, 4140.0);
			var schedule = new ChargingSchedule(ChargingRateUnitType.W, new ChargingSchedulePeriod[] { period });
			var profile = new ChargingProfile(1, 0, ChargingProfilePurposeType.TxDefaultProfile,
					ChargingProfileKindType.Absolute, schedule);
			// the raw mock charge point does not answer requests, so only assert that
			// it receives the SetChargingProfile frame
			sut.send("cp0", new SetChargingProfileRequest(1, profile));
			waitUntil(() -> cp.receivedMessages.stream()
					.anyMatch(m -> m.contains("SetChargingProfile") && m.contains("4140")));

			// disconnect
			cp.closeBlocking();
			waitUntil(() -> !sut.isConnected("cp0"));
			waitUntil(disconnected::get);
			assertFalse(sut.isConnected("cp0"));
		} finally {
			if (chargePoint != null) {
				chargePoint.close();
			}
			test.deactivate();
		}
	}

}
