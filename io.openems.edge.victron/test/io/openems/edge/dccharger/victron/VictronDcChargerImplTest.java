package io.openems.edge.dccharger.victron;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import io.openems.common.types.ChannelAddress;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.victron.dccharger.VictronDcCharger;
import io.openems.edge.victron.dccharger.VictronDcChargerImpl;

public class VictronDcChargerImplTest {

	private static final String CHARGER_ID = "charger0";
	private static final String MODBUS_ID = "modbus0";

	private static final ChannelAddress ACTUAL_POWER = new ChannelAddress(CHARGER_ID, "ActualPower");
	private static final ChannelAddress ACTUAL_ENERGY = new ChannelAddress(CHARGER_ID, "ActualEnergy");
	private static final ChannelAddress VOLTAGE = new ChannelAddress(CHARGER_ID, "Voltage");
	private static final ChannelAddress CURRENT = new ChannelAddress(CHARGER_ID, "Current");
	private static final ChannelAddress PV_POWER_TRACKER_0 = new ChannelAddress(CHARGER_ID, "PvPowerTracker0");
	private static final ChannelAddress PV_POWER_TRACKER_1 = new ChannelAddress(CHARGER_ID, "PvPowerTracker1");
	private static final ChannelAddress PV_POWER_TRACKER_2 = new ChannelAddress(CHARGER_ID, "PvPowerTracker2");
	private static final ChannelAddress PV_POWER_TRACKER_3 = new ChannelAddress(CHARGER_ID, "PvPowerTracker3");

	@Test
	public void test() throws Exception {
		new ComponentTest(new VictronDcChargerImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID) //
						.withRegisters(771,
								// BATTERY_VOLTAGE (register 771) - 5200 = 52.00V
								5200,
								// BATTERY_CURRENT (register 772) - 100 = 10.0A
								100,
								// BATTERY_TEMPERATURE (register 773) - 250 = 25.0°C
								250,
								// CHARGER_ON_OFF (register 774)
								1,
								// CHARGE_STATE (register 775)
								3,
								// VOLTAGE (register 776)
								380,
								// CURRENT (register 777)
								15)
						.withRegisters(778,
								// EQUALIZATION_PENDING (register 778)
								0,
								// EQUALIZATION_TIME_REMAINING (register 779)
								0,
								// RELAY_ON_THE_CHARGER (register 780)
								0,
								// DUMMY (register 781)
								0,
								// LOW_BATTERY_VOLTAGE_ALARM (register 782)
								0,
								// HIGH_BATTERY_VOLTAGE_ALARM (register 783)
								0,
								// YIELD_TODAY (register 784) - 500 = 50.0kWh
								500,
								// MAX_CHARGE_POWER_TODAY (register 785)
								3000,
								// YIELD_YESTERDAY (register 786) - 450 = 45.0kWh
								450,
								// MAX_CHARGE_POWER_YESTERDAY (register 787)
								2800,
								// ERROR_CODE (register 788)
								0,
								// 16-bit power and energy (registers 789-790), not read
								0, 0,
								// MPP_OPERATION_MODE (register 791)
								2)
						.withRegisters(3700,
								// PV_VOLTAGE_TRACKER_0 (register 3700) - 38000 = 380.00V
								38000,
								// PV_VOLTAGE_TRACKER_1 (register 3701)
								0,
								// PV_VOLTAGE_TRACKER_2 (register 3702)
								0,
								// PV_VOLTAGE_TRACKER_3 (register 3703)
								0)
						.withRegisters(3708,
								// YIELD_TODAY_TRACKER_0 (register 3708)
								500,
								// YIELD_TODAY_TRACKER_1 (register 3709)
								0,
								// YIELD_TODAY_TRACKER_2 (register 3710)
								0,
								// YIELD_TODAY_TRACKER_3 (register 3711)
								0,
								// YIELD_YESTERDAY_TRACKER_0 (register 3712)
								450,
								// YIELD_YESTERDAY_TRACKER_1 (register 3713)
								0,
								// YIELD_YESTERDAY_TRACKER_2 (register 3714)
								0,
								// YIELD_YESTERDAY_TRACKER_3 (register 3715)
								0,
								// MAX_CHARGE_POWER_TODAY_TRACKER_0 (register 3716)
								3000,
								// MAX_CHARGE_POWER_TODAY_TRACKER_1 (register 3717)
								0,
								// MAX_CHARGE_POWER_TODAY_TRACKER_2 (register 3718)
								0,
								// MAX_CHARGE_POWER_TODAY_TRACKER_3 (register 3719)
								0,
								// MAX_CHARGE_POWER_YESTERDAY_TRACKER_0 (register 3720)
								2800,
								// MAX_CHARGE_POWER_YESTERDAY_TRACKER_1 (register 3721)
								0,
								// MAX_CHARGE_POWER_YESTERDAY_TRACKER_2 (register 3722)
								0,
								// MAX_CHARGE_POWER_YESTERDAY_TRACKER_3 (register 3723)
								0)
						.withRegisters(3724,
								// PV_POWER_TRACKER_0 (register 3724) - 2500W
								2500,
								// PV_POWER_TRACKER_1 (register 3725)
								0,
								// PV_POWER_TRACKER_2 (register 3726)
								0,
								// PV_POWER_TRACKER_3 (register 3727)
								0)
						.withRegisters(3728,
								// ACTUAL_ENERGY (registers 3728-3729) - 1234kWh
								0, 1234,
								// ACTUAL_POWER (register 3730) - 2500W
								2500)) //
				.activate(MyConfig.create() //
						.setId(CHARGER_ID) //
						.setAlias("Victron BlueSolar") //
						.setEnabled(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(229) //
						.build()) //
				.next(new TestCase(), 5) // One LOW priority task per cycle
				.next(new TestCase() //
						.output(ACTUAL_POWER, 2500) //
						.output(ACTUAL_ENERGY, 1_234_000L) // 1234 * 1000 (SCALE_FACTOR_3) = 1234000Wh
						.output(VOLTAGE, 3800) // 380 * 10 (SCALE_FACTOR_1) = 3800mV
						.output(CURRENT, 1500) // 15 * 100 (SCALE_FACTOR_2) = 1500mA
						.output(PV_POWER_TRACKER_0, 2500) //
						.output(PV_POWER_TRACKER_1, 0) //
						.output(PV_POWER_TRACKER_2, 0) //
						.output(PV_POWER_TRACKER_3, 0));
	}

	@Test
	public void testMultiTracker() throws Exception {
		// A charger with several trackers has no single PV voltage: the GX reports 0V
		// and 0xFFFF as current, which is calculated as power / voltage.
		new ComponentTest(new VictronDcChargerImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID) //
						.withRegisters(771,
								// BATTERY_VOLTAGE, BATTERY_CURRENT, BATTERY_TEMPERATURE (registers 771-773)
								5200, 40, 250,
								// CHARGER_ON_OFF, CHARGE_STATE (registers 774-775)
								1, 3,
								// VOLTAGE (register 776)
								0,
								// CURRENT (register 777)
								0xFFFF)
						.withRegisters(778,
								// registers 778-788
								0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
								// 16-bit power and energy (registers 789-790), not read
								2480, 12340,
								// MPP_OPERATION_MODE (register 791)
								2)
						.withRegisters(3700,
								// PV_VOLTAGE_TRACKER_0-3 (registers 3700-3703)
								30000, 30100, 30200, 30300)
						.withRegisters(3708,
								// registers 3708-3723
								0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
						.withRegisters(3724,
								// PV_POWER_TRACKER_0-3 (registers 3724-3727)
								23, 24, 95, 106,
								// ACTUAL_ENERGY (registers 3728-3729) - 1234kWh
								0, 1234,
								// ACTUAL_POWER (register 3730) - 248W
								248)) //
				.activate(MyConfig.create() //
						.setId(CHARGER_ID) //
						.setAlias("Victron SmartSolar MPPT RS") //
						.setEnabled(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(100) //
						.build()) //
				.next(new TestCase(), 5) // One LOW priority task per cycle
				.next(new TestCase() //
						.output(VOLTAGE, 0) //
						.output(CURRENT, null) //
						.output(PV_POWER_TRACKER_0, 23) //
						.output(PV_POWER_TRACKER_1, 24) //
						.output(PV_POWER_TRACKER_2, 95) //
						.output(PV_POWER_TRACKER_3, 106));
	}

	@Test
	public void testPowerAndEnergyAbove16Bit() throws Exception {
		// 11000W and 70000kWh exceed the 16-bit registers 789 (0.1W) and 790 (0.1kWh)
		new ComponentTest(new VictronDcChargerImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID) //
						.withRegisters(771,
								// registers 771-777
								5200, 2000, 250, 1, 3, 0, 0xFFFF)
						.withRegisters(778,
								// registers 778-788
								0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
								// 16-bit power and energy (registers 789-790), truncated
								110_000 % 65_536, 700_000 % 65_536,
								// MPP_OPERATION_MODE (register 791)
								2)
						.withRegisters(3700,
								// registers 3700-3703
								40000, 40000, 40000, 40000)
						.withRegisters(3708,
								// registers 3708-3723
								0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
						.withRegisters(3724,
								// PV_POWER_TRACKER_0-3 (registers 3724-3727)
								2750, 2750, 2750, 2750,
								// ACTUAL_ENERGY (registers 3728-3729) - 70000kWh
								1, 70_000 - 65_536,
								// ACTUAL_POWER (register 3730) - 11000W
								11_000)) //
				.activate(MyConfig.create() //
						.setId(CHARGER_ID) //
						.setAlias("Victron SmartSolar MPPT RS") //
						.setEnabled(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(100) //
						.build()) //
				.next(new TestCase(), 5) // One LOW priority task per cycle
				.next(new TestCase() //
						.output(ACTUAL_POWER, 11_000) //
						.output(ACTUAL_ENERGY, 70_000_000L));
	}

	@Test
	public void testChannelIds() {
		var channelIds = VictronDcCharger.ChannelId.values();
		for (var channelId : channelIds) {
			assertNotNull(channelId.doc(), "ChannelId " + channelId.name() + " should have a doc");
		}
	}

	@Test
	public void testDebugLog() throws Exception {
		var charger = new VictronDcChargerImpl();
		assertNotNull(charger);
	}

}
