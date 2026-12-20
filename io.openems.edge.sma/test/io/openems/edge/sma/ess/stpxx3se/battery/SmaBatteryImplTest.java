package io.openems.edge.sma.ess.stpxx3se.battery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.openems.common.channel.Level;
import io.openems.edge.battery.api.Battery;
import io.openems.edge.bridge.modbus.api.ModbusComponent;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.startstop.StartStop;
import io.openems.edge.common.startstop.StartStoppable;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.sma.ess.enums.BatteryState;
import io.openems.edge.sma.ess.enums.SetControlMode;

public class SmaBatteryImplTest {

	@Test
	public void test() throws Exception {
		new ComponentTest(new SmaBatteryImpl()) //
				.addReference("setModbus", newModbusBridge() //
						.withRegisters(30843, 0, 12000, 0, 43, 0x1234, 0x5678, 0, 30, 0, 52000) //
						.withRegisters(30955, 0, 2291)) // BAT_STATUS = Standby //
				.activate(MyConfig.create() //
						.setId("batteryInverter0") //
						.setModbusId("modbus0") //
						.setModbusUnitId(3) //
						.build())
				// LOW priority read tasks run round-robin, one per cycle
				.next(new TestCase(), 2) //
				.next(new TestCase("Strict-Mode: all channels covered as Input or Output") //
						.activateStrictMode() //
						// OpenemsComponent + ModbusComponent
						.output(OpenemsComponent.ChannelId.STATE, Level.OK) //
						.output(ModbusComponent.ChannelId.MODBUS_COMMUNICATION_FAILED, false) //
						// StartStoppable
						.output(StartStoppable.ChannelId.START_STOP, StartStop.UNDEFINED) //
						// Battery
						.output(Battery.ChannelId.CURRENT, 12) //
						.output(Battery.ChannelId.SOC, 43) //
						.output(Battery.ChannelId.VOLTAGE, 520) //
						.output(Battery.ChannelId.CAPACITY, 0) //
						.output(Battery.ChannelId.CHARGE_MAX_VOLTAGE, 103) //
						.output(Battery.ChannelId.CHARGE_MAX_CURRENT, 0) //
						.output(Battery.ChannelId.DISCHARGE_MIN_VOLTAGE, 95) //
						.output(Battery.ChannelId.DISCHARGE_MAX_CURRENT, 0) //
						.output(Battery.ChannelId.SOH, null) //
						.output(Battery.ChannelId.MIN_CELL_TEMPERATURE, null) //
						.output(Battery.ChannelId.MAX_CELL_TEMPERATURE, null) //
						.output(Battery.ChannelId.MIN_CELL_VOLTAGE, null) //
						.output(Battery.ChannelId.MAX_CELL_VOLTAGE, null) //
						.output(Battery.ChannelId.INNER_RESISTANCE, null) //
						// SmaBattery
						.output(SmaBattery.ChannelId.BATTERY_TEMPERATURE, 3) //
						.output(SmaBattery.ChannelId.BAT_STATUS, BatteryState.STANDBY) //
						.output(SmaBattery.ChannelId.CUR_BAT_CHA, 0) //
						.output(SmaBattery.ChannelId.CUR_BAT_DSCH, 0) //
						.output(SmaBattery.ChannelId.BAT_CHRG, 0L) //
						.output(SmaBattery.ChannelId.BAT_DSCH, 0L) //
						.output(SmaBattery.ChannelId.ACT_BAT_CHRG, 0L) //
						.output(SmaBattery.ChannelId.ACT_BAT_DSCH, 0L) //
						.output(SmaBattery.ChannelId.BATTERY_ERROR, false) //
						.output(SmaBattery.ChannelId.BATTERY_WARNING, false) //
						.output(SmaBattery.ChannelId.SET_ACTIVE_POWER, null) //
						.output(SmaBattery.ChannelId.SET_CONTROL_MODE, SetControlMode.UNDEFINED) //
						.output(SmaBattery.ChannelId.SET_REACTIVE_POWER, null)) //
				.deactivate();
	}

	@ParameterizedTest
	@CsvSource({ "30, 3", "-30, -3", "0, 0", "-2147483648, " })
	public void testBatteryTemperature(int raw, Integer expected) throws Exception {
		new ComponentTest(new SmaBatteryImpl()) //
				.addReference("setModbus", newModbusBridge() //
						.withRegisters(30843, 0, 12000, 0, 43, 0x1234, 0x5678, raw >>> 16, raw & 0xFFFF, 0, 52000)) //
				.activate(MyConfig.create() //
						.setId("batteryInverter0") //
						.setModbusId("modbus0") //
						.setModbusUnitId(3) //
						.build())
				.next(new TestCase() //
						.output(SmaBattery.ChannelId.BATTERY_TEMPERATURE, expected) //
						.output(Battery.ChannelId.CURRENT, 12) //
						.output(Battery.ChannelId.SOC, 43) //
						.output(Battery.ChannelId.VOLTAGE, 520)) //
				.deactivate();
	}

	private static DummyModbusBridge newModbusBridge() {
		var bridge = new DummyModbusBridge("modbus0");
		// zero all registers of all FC03 read tasks (unset registers would fail the read)
		zeroRegisters(bridge, 30843, 30956);
		zeroRegisters(bridge, 31391, 31404);
		zeroRegisters(bridge, 32251, 32258);
		zeroRegisters(bridge, 34661, 34668);
		zeroRegisters(bridge, 40187, 40188);
		return bridge;
	}

	private static void zeroRegisters(DummyModbusBridge bridge, int from, int to) {
		for (var address = from; address <= to; address++) {
			bridge.withRegister(address, 0);
		}
	}
}
