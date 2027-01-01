package io.openems.edge.thermometer.core;

import static io.openems.common.test.TestUtils.createDummyClock;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.channel.Unit;
import io.openems.common.types.OpenemsType;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.AbstractDummyOpenemsComponent;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.thermometer.api.Thermometer;
import io.openems.edge.thermometer.test.DummyThermometer;

class ThermometerFromChannelImplTest {

	@Test
	void testAutoDecidegree() throws Exception {
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("temp0/Temperature"), //
				new DummyThermometer("temp0")) //
				.next(new TestCase() //
						// DummyThermometer TEMPERATURE is already in [0.1 °C] -> pass through
						.input("temp0", Thermometer.ChannelId.TEMPERATURE, 235) //
						.output(Thermometer.ChannelId.TEMPERATURE, 235) //
						.outputReadValue(Thermometer.ChannelId.TEMPERATURE, 235)) //
				.deactivate();
	}

	@Test
	void testDegreeCelsiusConversion() throws Exception {
		// Treat the source value as whole °C -> convert to 0.1 °C (x10)
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("temp0/Temperature") //
						.setSourceUnit(InputUnit.DEGREE_CELSIUS), //
				new DummyThermometer("temp0")) //
				.next(new TestCase() //
						.input("temp0", Thermometer.ChannelId.TEMPERATURE, 23) //
						.output(Thermometer.ChannelId.TEMPERATURE, 230) //
						.outputReadValue(Thermometer.ChannelId.TEMPERATURE, 230)) //
				.deactivate();
	}

	@Test
	void testSourceNotFound() throws Exception {
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("temp0/Temperature")) //
				.next(new TestCase() //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@Test
	void testInvalidSourceChannelAddress() throws Exception {
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("invalid")) //
				.next(new TestCase() //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
						.output(ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Watt", "NoUnit" })
	void testWrongSourceUnit(String sourceChannel) throws Exception {
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("source0/" + sourceChannel), //
				new DummySourceComponent("source0")) //
				.next(new TestCase() //
						.input("source0", sourceChannel, 100) //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false) //
						.output(ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, true) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@Test
	void testNonNumericSourceValue() throws Exception {
		prepareTest(//
				c -> c //
						.setSourceChannelAddress("source0/Text"), //
				new DummySourceComponent("source0")) //
				.next(new TestCase() //
						.input("source0", "Text", "not a number") //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false) //
						.output(ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	/**
	 * Prepares an activated {@link ComponentTest} with the given config and
	 * optional source Components.
	 *
	 * @param configCallback callback to customize the {@link MyConfig.Builder}
	 * @param components     optional source Components to add
	 * @return the activated {@link ComponentTest}
	 * @throws Exception on error
	 */
	private static ComponentTest prepareTest(Consumer<MyConfig.Builder> configCallback, OpenemsComponent... components)
			throws Exception {
		final var clock = createDummyClock();
		final var sut = new ThermometerFromChannelImpl();
		var test = new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager(clock));
		for (var component : components) {
			test.addComponent(component);
		}
		var config = MyConfig.create() //
				.setId("thermometer0");
		configCallback.accept(config);
		return test.activate(config.build());
	}

	private static class DummySourceComponent extends AbstractDummyOpenemsComponent<DummySourceComponent> {

		enum ChannelId implements io.openems.edge.common.channel.ChannelId {
			WATT(Doc.of(OpenemsType.INTEGER).unit(Unit.WATT)), //
			NO_UNIT(Doc.of(OpenemsType.INTEGER)), //
			TEXT(Doc.of(OpenemsType.STRING)), //
			;

			private final Doc doc;

			ChannelId(Doc doc) {
				this.doc = doc;
			}

			@Override
			public Doc doc() {
				return this.doc;
			}
		}

		protected DummySourceComponent(String id) {
			super(id, //
					OpenemsComponent.ChannelId.values(), //
					ChannelId.values());
		}

		@Override
		protected DummySourceComponent self() {
			return this;
		}
	}
}
