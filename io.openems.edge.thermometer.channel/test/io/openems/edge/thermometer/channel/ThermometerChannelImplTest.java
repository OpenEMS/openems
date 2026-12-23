package io.openems.edge.thermometer.channel;

import static io.openems.common.test.TestUtils.createDummyClock;

import org.junit.Test;

import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.thermometer.api.Thermometer;
import io.openems.edge.thermometer.test.DummyThermometer;

public class ThermometerChannelImplTest {

	@Test
	public void testAutoDecidegree() throws Exception {
		final var clock = createDummyClock();
		final var sut = new ThermometerChannelImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addComponent(new DummyThermometer("temp0")) //
				.activate(MyConfig.create() //
						.setId("thermometer0") //
						.setSourceChannelAddress("temp0/Temperature") //
						.setSourceUnit(InputUnit.AUTO) //
						.build()) //
				.next(new TestCase() //
						// DummyThermometer TEMPERATURE is already in [0.1 °C] -> pass through
						.input("temp0", Thermometer.ChannelId.TEMPERATURE, 235) //
						.output(Thermometer.ChannelId.TEMPERATURE, 235)) //
				.deactivate();
	}

	@Test
	public void testDegreeCelsiusConversion() throws Exception {
		final var clock = createDummyClock();
		final var sut = new ThermometerChannelImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addComponent(new DummyThermometer("temp0")) //
				.activate(MyConfig.create() //
						.setId("thermometer0") //
						.setSourceChannelAddress("temp0/Temperature") //
						// Treat the source value as whole °C -> convert to 0.1 °C (x10)
						.setSourceUnit(InputUnit.DEGREE_CELSIUS) //
						.build()) //
				.next(new TestCase() //
						.input("temp0", Thermometer.ChannelId.TEMPERATURE, 23) //
						.output(Thermometer.ChannelId.TEMPERATURE, 230)) //
				.deactivate();
	}

	@Test
	public void testSourceNotFound() throws Exception {
		final var clock = createDummyClock();
		final var sut = new ThermometerChannelImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.activate(MyConfig.create() //
						.setId("thermometer0") //
						.setSourceChannelAddress("temp0/Temperature") //
						.setSourceUnit(InputUnit.AUTO) //
						.build()) //
				.next(new TestCase() //
						.output(ThermometerChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}
}
