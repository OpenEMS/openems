package io.openems.edge.evse.chargepoint.ambibox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.openems.edge.bridge.mqtt.api.BridgeMqtt;
import io.openems.edge.bridge.mqtt.api.BridgeMqtt.MqttSubscription;
import io.openems.edge.bridge.mqtt.api.MqttMessage;
import io.openems.edge.bridge.mqtt.api.QoS;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;
import io.openems.edge.meter.api.ElectricityMeter;

class EvseChargePointAmbiboxTest {

	private static final String PREFIX = "ambibox/cp0";

	private EvseChargePointAmbiboxImpl sut;
	private ComponentTest test;
	private BridgeMqtt mqttBridge;
	private Consumer<MqttMessage> messageHandler;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setup() throws Exception {
		this.mqttBridge = mock(BridgeMqtt.class);
		when(this.mqttBridge.isConnected()).thenReturn(true);
		var subscription = mock(MqttSubscription.class);
		when(this.mqttBridge.subscribe(anyString(), any(QoS.class), any(Consumer.class))).thenReturn(subscription);

		this.sut = new EvseChargePointAmbiboxImpl();
		this.test = new ComponentTest(this.sut) //
				.addReference("setMqttBridge", this.mqttBridge) //
				.activate(MyConfig.create() //
						.setId("evseChargePoint0") //
						.setMqttId("mqtt0") //
						.setTopicPrefix(PREFIX) //
						.setMaxHwPower(11000) //
						.setMinDcPower(600) //
						.setEfficiency(0.95) //
						.build());

		var captor = ArgumentCaptor.forClass(Consumer.class);
		verify(this.mqttBridge).subscribe(eq(PREFIX + "/#"), any(QoS.class), captor.capture());
		this.messageHandler = captor.getValue();
	}

	private void receive(String subtopic, String payload) {
		this.messageHandler.accept(new MqttMessage(PREFIX + "/" + subtopic, //
				payload.getBytes(StandardCharsets.UTF_8), QoS.AT_LEAST_ONCE, false));
	}

	private void applySetPoint(int watt) {
		this.sut.apply(ChargePointActions.from(this.sut.getChargePointAbilities()) //
				.setApplySetPointInWatt(watt) //
				.build());
	}

	@Test
	void testMeasurementsAndSession() throws Exception {
		this.receive("measurement/powerAc", "10434");
		this.receive("measurement/powerDc", "9800");
		this.receive("measurement/voltageAc", "231.5");
		this.receive("measurement/currentAc", "15.1");
		this.receive("measurement/frequency", "50.02");
		this.receive("measurement/energyImport", "123456");
		this.receive("session/soc", "55");
		this.receive("session/connected", "true");
		this.receive("session/state", "Charge loop");
		this.receive("session/replugRequired", "false");
		this.receive("session/wakeUpBlocked", "false");

		this.test //
				.next(new TestCase() //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 10434) //
						.output(EvseChargePointAmbibox.ChannelId.POWER_DC, 9800) //
						.output(ElectricityMeter.ChannelId.VOLTAGE, 231500) //
						.output(ElectricityMeter.ChannelId.CURRENT, 15100) //
						.output(ElectricityMeter.ChannelId.FREQUENCY, 50020) //
						.output(ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY, 123456L) //
						.output(EvseChargePointAmbibox.ChannelId.EV_SOC, 55) //
						.output(EvseChargePointAmbibox.ChannelId.EV_CONNECTED, true) //
						.output(EvseChargePointAmbibox.ChannelId.SESSION_STATE, "Charge loop") //
						.output(EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, false) //
						.output(EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, true));

		this.test.deactivate();
	}

	@Test
	void testApplySetPointPublishesDcLimit() throws Exception {
		this.receive("session/connected", "true");
		this.receive("session/state", "Charge loop"); // isCharging -> no wakeUp
		this.receive("session/replugRequired", "false");
		this.receive("session/wakeUpBlocked", "false");
		this.test.next(new TestCase());

		this.applySetPoint(6900);

		// 6900 W AC * 0.95 = 6555 W DC
		verify(this.mqttBridge).publish(PREFIX + "/control/limitChargePower", "6555");
		verify(this.mqttBridge, never()).publish(eq(PREFIX + "/control/wakeUp"), anyString());

		this.test.deactivate();
	}

	@Test
	void testApplySetPointClampsToMinDcPower() throws Exception {
		this.receive("session/connected", "true");
		this.receive("session/state", "Stopped"); // not charging -> wakeUp expected
		this.receive("session/replugRequired", "false");
		this.receive("session/wakeUpBlocked", "false");
		this.test.next(new TestCase());

		this.applySetPoint(100); // 100 * 0.95 = 95 W DC -> clamped to minDcPower 600

		verify(this.mqttBridge).publish(PREFIX + "/control/limitChargePower", "600");
		verify(this.mqttBridge).publish(PREFIX + "/control/wakeUp", "1");

		this.test.deactivate();
	}

	@Test
	void testStopOnlyWhileCharging() throws Exception {
		this.receive("session/connected", "true");
		this.receive("session/state", "Charge loop");
		this.test.next(new TestCase());

		this.applySetPoint(0);
		verify(this.mqttBridge).publish(PREFIX + "/control/stopCharge", "true");

		// not charging -> no stopCharge (would throw the charger into error during
		// session start-up)
		this.receive("session/state", "Session setup");
		this.test.next(new TestCase());
		this.applySetPoint(0);
		verify(this.mqttBridge, never()).publish(eq(PREFIX + "/control/limitChargePower"), eq("0"));

		this.test.deactivate();
	}

	@Test
	void testSessionErrorState() throws Exception {
		this.receive("session/connected", "true");
		this.receive("session/state", "Error");
		this.receive("session/replugRequired", "true");

		this.test //
				.next(new TestCase() //
						.output(EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, true) //
						.output(EvseChargePointAmbibox.ChannelId.STATE_REPLUG_REQUIRED, true) //
						.output(EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, true) //
						.output(EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, false));

		assertFalse(this.sut.getIsReadyForCharging());

		this.test.deactivate();
	}

	@Test
	void testReadOnlyDoesNotPublish() throws Exception {
		var sut = new EvseChargePointAmbiboxImpl();
		var test = new ComponentTest(sut) //
				.addReference("setMqttBridge", this.mqttBridge) //
				.activate(MyConfig.create() //
						.setId("evseChargePoint0") //
						.setMqttId("mqtt0") //
						.setTopicPrefix(PREFIX) //
						.setReadOnly(true) //
						.build());
		test.next(new TestCase());

		sut.apply(ChargePointActions.from(sut.getChargePointAbilities()) //
				.setApplySetPointInWatt(6900) //
				.build());
		verify(this.mqttBridge, never()).publish(anyString(), anyString());

		test.deactivate();
	}

	@Test
	void testWakeUpNotSentWhenBlocked() throws Exception {
		this.receive("session/connected", "true");
		this.receive("session/state", "Stopped");
		this.receive("session/replugRequired", "false");
		this.receive("session/wakeUpBlocked", "true");
		this.test.next(new TestCase());

		this.applySetPoint(6900);

		verify(this.mqttBridge).publish(PREFIX + "/control/limitChargePower", "6555");
		verify(this.mqttBridge, never()).publish(eq(PREFIX + "/control/wakeUp"), anyString());

		assertTrue(this.sut.getChargePointAbilities().isEvConnected());

		this.test.deactivate();
	}

}
