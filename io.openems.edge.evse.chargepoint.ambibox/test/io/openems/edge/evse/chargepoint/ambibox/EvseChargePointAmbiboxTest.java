package io.openems.edge.evse.chargepoint.ambibox;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
				.addReference("mqttBridge", this.mqttBridge) //
				.activate(MyConfig.create() //
						.setId("evseChargePoint0") //
						.setMqttId("mqtt0") //
						.build());

		var captor = ArgumentCaptor.forClass(Consumer.class);
		verify(this.mqttBridge).subscribe(eq(MqttTopic.PREFIX + "#"), any(QoS.class), captor.capture());
		this.messageHandler = captor.getValue();
	}

	private void receive(String subtopic, String payload) {
		this.messageHandler.accept(new MqttMessage(MqttTopic.PREFIX + subtopic, //
				payload.getBytes(StandardCharsets.UTF_8), QoS.AT_LEAST_ONCE, false));
	}

	private void applySetPoint(int watt) {
		this.sut.apply(ChargePointActions.from(this.sut.getChargePointAbilities()) //
				.setApplySetPointInWatt(watt) //
				.build());
	}

	@Test
	void testMeasurementsAndSession() throws Exception {
		// the charger reports power/current negative while charging -> sign inverted
		this.receive("powerAc", "-10434");
		this.receive("powerDc", "-9800");
		this.receive("currentDc", "-28.7");
		this.receive("voltageDc", "342.9");
		this.receive("voltageAc", "231.5");
		this.receive("voltageAc1", "235.8");
		this.receive("voltageAc2", "233.3");
		this.receive("voltageAc3", "226.4");
		this.receive("currentAc", "15.1");
		this.receive("currentAc1", "15.0");
		this.receive("currentAc2", "15.2");
		this.receive("currentAc3", "14.8");
		this.receive("frequency", "50.02");
		this.receive("energyAcImport", "123456");
		this.receive("energyAcExport", "789");
		this.receive("energyAcImportSession", "640");
		this.receive("inverterTemperature", "13.0");
		this.receive("soc", "55");
		this.receive("evConnected", "true");
		this.receive("sessionState", "CHARGE_LOOP");
		this.receive("controlMode", "CONTROLLABLE");
		this.receive("sleep", "false");
		this.receive("replugRequired", "false");
		this.receive("wakeUpBlocked", "false");

		this.test //
				.next(new TestCase() //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 10434) //
						.output(EvseChargePointAmbibox.ChannelId.POWER_DC, 9800) //
						.output(EvseChargePointAmbibox.ChannelId.CURRENT_DC, 28700) //
						.output(EvseChargePointAmbibox.ChannelId.VOLTAGE_DC, 342900) //
						.output(ElectricityMeter.ChannelId.VOLTAGE, 231500) //
						.output(ElectricityMeter.ChannelId.VOLTAGE_L1, 235800) //
						.output(ElectricityMeter.ChannelId.VOLTAGE_L2, 233300) //
						.output(ElectricityMeter.ChannelId.VOLTAGE_L3, 226400) //
						.output(ElectricityMeter.ChannelId.CURRENT, 15100) //
						.output(ElectricityMeter.ChannelId.CURRENT_L1, 15000) //
						.output(ElectricityMeter.ChannelId.CURRENT_L2, 15200) //
						.output(ElectricityMeter.ChannelId.CURRENT_L3, 14800) //
						.output(ElectricityMeter.ChannelId.FREQUENCY, 50020) //
						.output(ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY, 123456L) //
						.output(ElectricityMeter.ChannelId.ACTIVE_CONSUMPTION_ENERGY, 789L) //
						.output(EvseChargePointAmbibox.ChannelId.ENERGY_SESSION, 640L) //
						.output(EvseChargePointAmbibox.ChannelId.INVERTER_TEMPERATURE, 13) //
						.output(EvseChargePointAmbibox.ChannelId.EV_SOC, 55) //
						.output(EvseChargePointAmbibox.ChannelId.EV_CONNECTED, true) //
						.output(EvseChargePointAmbibox.ChannelId.SESSION_STATE, SessionState.CHARGE_LOOP) //
						.output(EvseChargePointAmbibox.ChannelId.CONTROL_MODE, ControlMode.CONTROLLABLE) //
						.output(EvseChargePointAmbibox.ChannelId.STATE_CONTROL_DISABLED, false) //
						.output(EvseChargePointAmbibox.ChannelId.SLEEP, false) //
						.output(EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, false) //
						.output(EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, true));

		this.test.deactivate();
	}

	@Test
	void testNotControllableState() throws Exception {
		// Idle charger reports DISABLED while no EV is connected -> no warning
		this.receive("evConnected", "false");
		this.receive("controlMode", "DISABLED");

		this.test //
				.next(new TestCase() //
						.output(EvseChargePointAmbibox.ChannelId.CONTROL_MODE, ControlMode.DISABLED) //
						.output(EvseChargePointAmbibox.ChannelId.STATE_CONTROL_DISABLED, false));

		// EV connected and charger DISABLED -> warning
		this.receive("evConnected", "true");
		this.receive("controlMode", "DISABLED");

		this.test //
				.next(new TestCase() //
						.output(EvseChargePointAmbibox.ChannelId.STATE_CONTROL_DISABLED, true));

		// EV unplugged -> warning cleared immediately, even though the charger does not
		// re-publish controlMode while idle
		this.receive("evConnected", "false");

		this.test //
				.next(new TestCase() //
						.output(EvseChargePointAmbibox.ChannelId.STATE_CONTROL_DISABLED, false));

		this.test.deactivate();
	}

	@Test
	void testApplySetPointPublishesDcLimit() throws Exception {
		this.receive("evConnected", "true");
		this.receive("sessionState", "CHARGE_LOOP"); // isCharging -> no wakeUp
		this.receive("replugRequired", "false");
		this.receive("wakeUpBlocked", "false");
		this.test.next(new TestCase());

		this.applySetPoint(6900);

		// 6900 W AC * 0.95 = 6555 W DC, published retained
		verify(this.mqttBridge).publish(MqttTopic.CONTROL_LIMIT_CHARGE_POWER, "6555", QoS.AT_LEAST_ONCE, true);
		verify(this.mqttBridge, never()).publish(eq(MqttTopic.CONTROL_WAKE_UP), anyString(), any(QoS.class),
				anyBoolean());

		this.test.deactivate();
	}

	@Test
	void testApplySetPointClampsToMinDcPower() throws Exception {
		this.receive("evConnected", "true");
		this.receive("sessionState", "STOPPED"); // not charging -> wakeUp expected
		this.receive("replugRequired", "false");
		this.receive("wakeUpBlocked", "false");
		this.test.next(new TestCase());

		this.applySetPoint(100); // 100 * 0.95 = 95 W DC -> clamped to minDcPower 600

		verify(this.mqttBridge).publish(MqttTopic.CONTROL_LIMIT_CHARGE_POWER, "600", QoS.AT_LEAST_ONCE, true);
		verify(this.mqttBridge).publish(MqttTopic.CONTROL_WAKE_UP, "true", QoS.AT_LEAST_ONCE, false);

		this.test.deactivate();
	}

	@Test
	void testStopOnlyWhileCharging() throws Exception {
		this.receive("evConnected", "true");
		this.receive("sessionState", "CHARGE_LOOP");
		this.test.next(new TestCase());

		this.applySetPoint(0);
		verify(this.mqttBridge).publish(MqttTopic.CONTROL_STOP_CHARGE, "true", QoS.AT_LEAST_ONCE, false);

		// not charging -> no stopCharge (would throw the charger into error during
		// session start-up)
		this.receive("sessionState", "SESSION_SETUP");
		this.test.next(new TestCase());
		this.applySetPoint(0);
		// still exactly one stopCharge (from the CHARGE_LOOP phase above)
		verify(this.mqttBridge, times(1)).publish(eq(MqttTopic.CONTROL_STOP_CHARGE), anyString(), any(QoS.class),
				anyBoolean());

		this.test.deactivate();
	}

	@Test
	void testSessionErrorState() throws Exception {
		this.receive("evConnected", "true");
		this.receive("sessionState", "ERROR");
		this.receive("replugRequired", "true");

		this.test //
				.next(new TestCase() //
						.output(EvseChargePointAmbibox.ChannelId.STATE_SESSION_ERROR, true) //
						.output(EvseChargePointAmbibox.ChannelId.REPLUG_REQUIRED, true) //
						.output(EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, false));

		assertFalse(this.sut.getIsReadyForCharging());

		this.test.deactivate();
	}

	@Test
	void testReadOnlyDoesNotPublish() throws Exception {
		var sut = new EvseChargePointAmbiboxImpl();
		var test = new ComponentTest(sut) //
				.addReference("mqttBridge", this.mqttBridge) //
				.activate(MyConfig.create() //
						.setId("evseChargePoint0") //
						.setMqttId("mqtt0") //
						.setReadOnly(true) //
						.build());
		test.next(new TestCase());

		sut.apply(ChargePointActions.from(sut.getChargePointAbilities()) //
				.setApplySetPointInWatt(6900) //
				.build());
		verify(this.mqttBridge, never()).publish(anyString(), anyString(), any(QoS.class), anyBoolean());

		test.deactivate();
	}

	@Test
	void testWakeUpNotSentWhenBlocked() throws Exception {
		this.receive("evConnected", "true");
		this.receive("sessionState", "STOPPED");
		this.receive("replugRequired", "false");
		this.receive("wakeUpBlocked", "true");
		this.test.next(new TestCase());

		this.applySetPoint(6900);

		verify(this.mqttBridge).publish(MqttTopic.CONTROL_LIMIT_CHARGE_POWER, "6555", QoS.AT_LEAST_ONCE, true);
		verify(this.mqttBridge, never()).publish(eq(MqttTopic.CONTROL_WAKE_UP), anyString(), any(QoS.class),
				anyBoolean());

		assertTrue(this.sut.getChargePointAbilities().isEvConnected());

		this.test.deactivate();
	}

}
