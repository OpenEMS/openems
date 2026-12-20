package io.openems.edge.battery.fenecon.home;

import static io.openems.edge.battery.fenecon.home.BatteryFeneconHome.ChannelId.NUMBER_OF_MODULES_PER_TOWER;
import static io.openems.edge.battery.fenecon.home.BatteryFeneconHome.ChannelId.RACK_NUMBER_OF_BATTERY_BCU;
import static io.openems.edge.battery.fenecon.home.BatteryFeneconHomeHardwareType.BATTERY_52;
import static io.openems.edge.battery.fenecon.home.BatteryFeneconHomeHardwareType.BATTERY_64;
import static io.openems.edge.battery.fenecon.home.BatteryFeneconHomeHardwareType.BATTERY_71;
import static io.openems.edge.battery.fenecon.home.BcuRegisterLayout.V1;
import static io.openems.edge.battery.fenecon.home.BcuRegisterLayout.V2;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import io.openems.common.channel.Unit;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.startstop.StartStopConfig;
import io.openems.edge.common.test.AbstractComponentTest;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummySerialNumberStorage;
import io.openems.edge.io.test.DummyInputOutput;

public class BatteryFeneconHomeRegisterLayoutTest {

	private static final int VERSION_0_1 = 0x0001;
	private static final int VERSION_0_2 = 0x0002;
	private static final int HARDWARE_TYPE_71 = 710; // value / 10 = 71

	@Test
	void testLayoutSelection() {
		final var v01 = new TwoPartVersion(0, 1);
		final var v02 = new TwoPartVersion(0, 2);
		final var v10 = new TwoPartVersion(1, 0);

		assertEquals(V1, BcuRegisterLayout.from(BATTERY_71, v01));
		assertEquals(V2, BcuRegisterLayout.from(BATTERY_71, v02));
		assertEquals(V2, BcuRegisterLayout.from(BATTERY_71, v10));
		assertEquals(V1, BcuRegisterLayout.from(BATTERY_71, TwoPartVersion.ZERO));

		// Other hardware types keep the old layout, independent of the version
		assertEquals(V1, BcuRegisterLayout.from(BATTERY_52, v02));
		assertEquals(V1, BcuRegisterLayout.from(BATTERY_64, v10));

		// Unknown values
		assertEquals(V1, BcuRegisterLayout.from(null, v02));
		assertEquals(V1, BcuRegisterLayout.from(BATTERY_71, null));
	}

	@Test
	void testReadTowerRegistersV2() throws Exception {
		final var sut = new BatteryFeneconHomeImpl();
		final var bridge = createBridge(VERSION_0_2);
		createComponentTest(sut, bridge) //
				.next(new AbstractComponentTest.TestCase(), 8) //
				.next(new TestCase("Initialize Tower 0") //
						.input(RACK_NUMBER_OF_BATTERY_BCU, 1) //
						.input(NUMBER_OF_MODULES_PER_TOWER, 5)) //
				.next(new TestCase(), 2) //
				.next(new TestCase("Verify V2 registers") //
						.output("battery0", "Tower0BatterySelfDischargingRate", 50) //
						.output("battery0", "Tower0BatterySelfDischargingRateEvolution", 10) //
						.output("battery0", "Tower0BatteryChargeAndDischargeRoundTripEfficiency", 94) //
						.output("battery0", "Tower0CellOhmicResistance", 1000) //
						.output("battery0", "Tower0ModuleOhmicResistance", 5) //
						.output("battery0", "Tower0PackOhmicResistance", 70) //
						.output("battery0", "Tower0DeepDischargeEventCounter", 5) //
						.output("battery0", "Tower0OverChargeEventCounter", 3) //
						.output("battery0", "Tower0ExtremeHighTemperatureTime", 100L) //
						.output("battery0", "Tower0ExtremeLowTemperatureTime", 200L) //
						.output("battery0", "Tower0HighTemperatureTime", 300L) //
						.output("battery0", "Tower0LowTemperatureTime", 400L) //
						.output("battery0", "Tower0AccChargeCapacity", 10000L) //
						.output("battery0", "Tower0AccDischargeCapacity", 9000L) //
						.output("battery0", "Tower0AccEnergy", 36300L) //
						.output("battery0", "Tower0AccCapacity", 19000L) //
						.output("battery0", "Tower0EuRemainingCapacity", 64000) //
						.output("battery0", "Tower0RemainingPowerCapabilityAt20Soc", 5000) //
						.output("battery0", "Tower0RemainingPowerCapabilityAt80Soc", 6000) //
						.onAfterProcessImage(() -> {
							assertUnit(Unit.TENTHOUSANDTH, sut, "Tower0BatterySelfDischargingRateEvolution");
							assertUnit(Unit.MICROOHM, sut, "Tower0CellOhmicResistance");
							assertUnit(Unit.MILLIOHM, sut, "Tower0ModuleOhmicResistance");
							assertUnit(Unit.MILLIOHM, sut, "Tower0PackOhmicResistance");
							assertUnit(Unit.WATT_HOURS, sut, "Tower0AccEnergy");
							assertUnit(Unit.MILLIAMPERE_HOURS, sut, "Tower0AccCapacity");
							assertUnit(Unit.MILLIAMPERE_HOURS, sut, "Tower0EuRemainingCapacity");
							assertUnit(Unit.WATT, sut, "Tower0RemainingPowerCapabilityAt20Soc");
							assertUnit(Unit.WATT, sut, "Tower0RemainingPowerCapabilityAt80Soc");
							// Registers removed in V2.4 are not created at all
							assertChannelNotExists(sut, "Tower0RemainingEnergy");
							assertChannelNotExists(sut, "Tower0AccDeepDischargeTime");
							assertChannelNotExists(sut, "Tower0OverCurrentChargeTime");
						})) //
				.deactivate();
	}

	@Test
	void testSwitchLayoutAfterFirmwareUpdate() throws Exception {
		final var sut = new BatteryFeneconHomeImpl();
		final var bridge = createBridge(VERSION_0_1);
		createComponentTest(sut, bridge) //
				.next(new TestCase(), 8) //
				.next(new TestCase("Initialize Tower 0") //
						.input(RACK_NUMBER_OF_BATTERY_BCU, 1) //
						.input(NUMBER_OF_MODULES_PER_TOWER, 5)) //
				.next(new TestCase(), 2) //
				.next(new TestCase("Version 0.1 -> V1 layout") //
						.output("battery0", "Tower0BatteryChargeAndDischargeRoundTripEfficiency", 1)) //
				.next(new TestCase("Firmware update to 0.2") //
						.onBeforeProcessImage(() -> bridge.withRegister(10000, VERSION_0_2))) //
				.next(new TestCase(), 3) //
				.next(new TestCase("Version 0.2 -> V2 layout") //
						.output("battery0", "Tower0BatteryChargeAndDischargeRoundTripEfficiency", 94) //
						.output("battery0", "Tower0AccEnergy", 36300L) //
						.output("battery0", "Tower0RemainingEnergy", null)) //
				.deactivate();
	}

	private static ComponentTest createComponentTest(BatteryFeneconHomeImpl sut, DummyModbusBridge bridge)
			throws Exception {
		return new ComponentTest(sut) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("setModbus", bridge) //
				.addReference("serialNumberStorage", new DummySerialNumberStorage()) //
				.addComponent(new DummyInputOutput("io0")) //
				.activate(MyConfig.create() //
						.setId("battery0") //
						.setModbusId("modbus0") //
						.setModbusUnitId(0) //
						.setStartStop(StartStopConfig.START) //
						.setBatteryStartUpRelay("io0/InputOutput4") //
						.build());
	}

	/**
	 * Creates a {@link DummyModbusBridge} with a BATTERY_71 and registers in the
	 * layout of Ampace Protocol V2.4.
	 *
	 * @param bmsVersion the BCU BMS software version register value
	 * @return the {@link DummyModbusBridge}
	 */
	private static DummyModbusBridge createBridge(int bmsVersion) {
		final var bcu = new int[80]; // 10000 - 10079
		bcu[0] = bmsVersion;
		bcu[19] = HARDWARE_TYPE_71;
		bcu[24] = 5; // NUMBER_OF_MODULES_PER_TOWER

		bcu[53] = 50; // Self-Discharging-Rate
		bcu[54] = 10; // Self-Discharge-Rate Evolution
		bcu[55] = 940; // Round-Trip-Efficiency
		bcu[56] = 100; // Cell Ohmic Resistance
		bcu[57] = 5; // Module Ohmic Resistance
		bcu[58] = 70; // Pack Ohmic Resistance
		bcu[59] = 5; // Deep-Discharge-Event-Counter
		bcu[60] = 3; // Over-Charge-Event-Counter
		bcu[62] = 100; // 61-62: Extreme High Temperature Time
		bcu[64] = 200; // 63-64: Extreme Low Temperature Time
		bcu[66] = 300; // 65-66: High Temperature Charge Time
		bcu[68] = 400; // 67-68: Low Temperature Charge Time
		bcu[70] = 100; // 69-70: Acc Charge Capacity
		bcu[72] = 90; // 71-72: Acc Discharge Capacity
		bcu[74] = 363; // 73-74: Acc Energy
		bcu[76] = 190; // 75-76: Acc Capacity
		bcu[77] = 640; // EU Remaining Capacity
		bcu[78] = 50; // Remaining Power Capability 20% SOC
		bcu[79] = 60; // Remaining Power Capability 80% SOC

		return new DummyModbusBridge("modbus0") //
				.withRegisters(10000, bcu) //
				// BMS_CONTROL=ON (inverted), DUMMY, EMS_POWER_CONSUMPTION
				.withRegisters(44000, 0x0000, 0x0000, 0x01F4) //
				.withRegisters(500, new int[29]);
	}

	private static void assertUnit(Unit expected, BatteryFeneconHomeImpl sut, String channelId) {
		assertEquals(expected, sut.channel(channelId).channelDoc().getUnit());
	}

	private static void assertChannelNotExists(BatteryFeneconHomeImpl sut, String channelId) {
		assertFalse(sut.channels().stream().anyMatch(c -> c.channelId().id().equals(channelId)));
	}
}