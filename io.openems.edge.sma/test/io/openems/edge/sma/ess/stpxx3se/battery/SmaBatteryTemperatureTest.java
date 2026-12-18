package io.openems.edge.sma.ess.stpxx3se.battery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.openems.edge.battery.api.Battery;
import io.openems.edge.bridge.modbus.api.task.FC3ReadRegistersTask;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;

public class SmaBatteryTemperatureTest {

	@ParameterizedTest
	@CsvSource({ "30, 3", "-30, -3", "0, 0", "-2147483648, " })
	public void testBatteryTemperature(int raw, Integer expected) throws Exception {
		var battery = new SmaBatteryImpl() {
			@Override
			public Integer getUnitId() {
				return 3;
			}
		};
		var tasks = battery.defineModbusProtocol().getTaskManager().getTasks();
		assertEquals(6, tasks.size());
		var task = tasks.stream().filter(t -> t.getStartAddress() == 30843).findFirst().orElseThrow();
		assertTrue(task instanceof FC3ReadRegistersTask);
		assertEquals(114, task.getLength());
		var bridge = new DummyModbusBridge("modbus0");
		for (var address = 30843; address <= 30956; address++) {
			bridge.withRegister(address, 0);
		}
		bridge.withRegisters(30843, 0, 12000, 0, 43, 0x1234, 0x5678, raw >>> 16, raw & 0xFFFF, 0, 52000);
		task.execute(bridge);
		assertEquals(expected, battery.channel(SmaBattery.ChannelId.BATTERY_TEMPERATURE).getNextValue().orElse(null));
		assertEquals(12, battery.channel(Battery.ChannelId.CURRENT).getNextValue().get());
		assertEquals(43, battery.channel(Battery.ChannelId.SOC).getNextValue().get());
		assertEquals(520, battery.channel(Battery.ChannelId.VOLTAGE).getNextValue().get());
	}
}
