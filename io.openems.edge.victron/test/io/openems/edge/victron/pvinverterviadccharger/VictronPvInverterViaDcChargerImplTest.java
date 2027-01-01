package io.openems.edge.victron.pvinverterviadccharger;

import org.junit.jupiter.api.Test;

import io.openems.common.types.ChannelAddress;
import io.openems.common.types.MeterType;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;

public class VictronPvInverterViaDcChargerImplTest {

	private static final String PV_INVERTER_ID = "pvInverter0";
	private static final String MODBUS_ID = "modbus0";

	private static final ChannelAddress ACTIVE_POWER = new ChannelAddress(PV_INVERTER_ID, "ActivePower");
	private static final ChannelAddress ACTIVE_PRODUCTION_ENERGY = new ChannelAddress(PV_INVERTER_ID,
			"ActiveProductionEnergy");
	private static final ChannelAddress PV_POWER_TRACKER_0 = new ChannelAddress(PV_INVERTER_ID, "PvPowerTracker0");
	private static final ChannelAddress PV_POWER_TRACKER_1 = new ChannelAddress(PV_INVERTER_ID, "PvPowerTracker1");
	private static final ChannelAddress PV_POWER_TRACKER_2 = new ChannelAddress(PV_INVERTER_ID, "PvPowerTracker2");
	private static final ChannelAddress PV_POWER_TRACKER_3 = new ChannelAddress(PV_INVERTER_ID, "PvPowerTracker3");

	@Test
	public void test() throws Exception {
		new ComponentTest(new VictronPvInverterViaDcChargerImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID) //
						.withRegisters(771,
								// BATTERY_VOLTAGE, BATTERY_CURRENT, BATTERY_TEMPERATURE (registers 771-773)
								5200, 40, 250,
								// CHARGER_ON_OFF, CHARGE_STATE (registers 774-775)
								1, 3,
								// VOLTAGE (register 776)
								0)
						.withRegisters(778,
								// registers 778-788
								0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
								// 16-bit power and energy (registers 789-790), truncated
								110_000 % 65_536, 700_000 % 65_536,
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
								2750, 2750, 2750, 2750,
								// ACTIVE_PRODUCTION_ENERGY (registers 3728-3729) - 70000kWh
								1, 70_000 - 65_536,
								// ACTIVE_POWER (register 3730) - 11000W
								11_000)) //
				.activate(MyConfig.create() //
						.setId(PV_INVERTER_ID) //
						.setAlias("Victron SmartSolar MPPT RS") //
						.setEnabled(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(100) //
						.setType(MeterType.PRODUCTION) //
						.build()) //
				.next(new TestCase(), 5) // One LOW priority task per cycle
				.next(new TestCase() //
						.output(ACTIVE_POWER, 11_000) //
						.output(ACTIVE_PRODUCTION_ENERGY, 70_000_000L) //
						.output(PV_POWER_TRACKER_0, 2750) //
						.output(PV_POWER_TRACKER_1, 2750) //
						.output(PV_POWER_TRACKER_2, 2750) //
						.output(PV_POWER_TRACKER_3, 2750));
	}

}
