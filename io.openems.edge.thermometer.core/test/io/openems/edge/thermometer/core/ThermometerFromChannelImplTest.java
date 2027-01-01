package io.openems.edge.thermometer.core;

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
import io.openems.edge.thermometer.api.Thermometer;
import io.openems.edge.thermometer.test.DummyThermometer;

class ThermometerFromChannelImplTest {

	@Test
	void testAutoDecidegree() throws Exception {
		prepareTest(//
				c -> c //
						.setSourceComponentId("temp0") //
						.setSourceChannelId("Temperature"), //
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
		// Source is in [°C] -> convert to [0.1 °C] (x10)
		prepareTest(//
				c -> c //
						.setSourceComponentId("source0") //
						.setSourceChannelId("DegreeCelsius"), //
				new DummySourceComponent("source0", DummySourceComponent.ChannelId.DEGREE_CELSIUS)) //
				.next(new TestCase() //
						.input("source0", "DegreeCelsius", 23) //
						.output(ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false) //
						.output(Thermometer.ChannelId.TEMPERATURE, 230) //
						.outputReadValue(Thermometer.ChannelId.TEMPERATURE, 230)) //
				.deactivate();
	}

	@Test
	void testSourceNotFound() throws Exception {
		// No source Component is bound
		prepareTest(//
				c -> c //
						.setSourceComponentId("temp0") //
						.setSourceChannelId("Temperature")) //
				.next(new TestCase() //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@Test
	void testChannelNotFound() throws Exception {
		// Source Component is bound, but the configured Channel does not exist
		prepareTest(//
				c -> c //
						.setSourceComponentId("source0") //
						.setSourceChannelId("Unknown"), //
				new DummySourceComponent("source0", DummySourceComponent.ChannelId.WATT)) //
				.next(new TestCase() //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Watt", "NoUnit" })
	void testWrongSourceUnit(String sourceChannel) throws Exception {
		prepareTest(//
				c -> c //
						.setSourceComponentId("source0") //
						.setSourceChannelId(sourceChannel), //
				new DummySourceComponent("source0", DummySourceComponent.ChannelId.values())) //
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
						.setSourceComponentId("source0") //
						.setSourceChannelId("Text"), //
				new DummySourceComponent("source0", DummySourceComponent.ChannelId.TEXT)) //
				.next(new TestCase() //
						.input("source0", "Text", "not a number") //
						.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false) //
						.output(ThermometerFromChannel.ChannelId.WRONG_SOURCE_UNIT, false) //
						.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	@Test
	void testAsyncChannelCreated() throws Exception {
		// The source Channel is created asynchronously, i.e. after the source
		// Component was bound. The Cycle-event fallback resolves it once it appears.
		final var source = new DummySourceComponent("source0"); // no Channels yet
		final var test = prepareTest(//
				c -> c //
						.setSourceComponentId("source0") //
						.setSourceChannelId("DegreeCelsius"), //
				source);
		test.next(new TestCase() //
				.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
				.output(Thermometer.ChannelId.TEMPERATURE, null));
		source.addChannelLater(DummySourceComponent.ChannelId.DEGREE_CELSIUS);
		test.next(new TestCase() //
				.input("source0", "DegreeCelsius", 23) //
				.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, false) //
				.output(Thermometer.ChannelId.TEMPERATURE, 230) //
				.outputReadValue(Thermometer.ChannelId.TEMPERATURE, 230)) //
				.deactivate();
	}

	@Test
	void testSourceUnbound() throws Exception {
		final var source = new DummyThermometer("temp0");
		final var test = prepareTest(//
				c -> c //
						.setSourceComponentId("temp0") //
						.setSourceChannelId("Temperature"), //
				source);
		test.next(new TestCase() //
				.input("temp0", Thermometer.ChannelId.TEMPERATURE, 235) //
				.output(Thermometer.ChannelId.TEMPERATURE, 235));
		((ThermometerFromChannelImpl) test.getSut()).unbindSource(source);
		test.next(new TestCase() //
				.output(ThermometerFromChannel.ChannelId.SOURCE_CHANNEL_NOT_FOUND, true) //
				.output(Thermometer.ChannelId.TEMPERATURE, null)) //
				.deactivate();
	}

	/**
	 * Prepares an activated {@link ComponentTest} with the given config and
	 * optional source Components that are bound via {@code bindSource}.
	 *
	 * @param configCallback callback to customize the {@link MyConfig.Builder}
	 * @param sources        optional source Components to bind
	 * @return the activated {@link ComponentTest}
	 * @throws Exception on error
	 */
	private static ComponentTest prepareTest(Consumer<MyConfig.Builder> configCallback, OpenemsComponent... sources)
			throws Exception {
		final var sut = new ThermometerFromChannelImpl();
		var test = new ComponentTest(sut);
		for (var source : sources) {
			test.addReference("bindSource", source);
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
			DEGREE_CELSIUS(Doc.of(OpenemsType.INTEGER).unit(Unit.DEGREE_CELSIUS)), //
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

		protected DummySourceComponent(String id, io.openems.edge.common.channel.ChannelId... channelIds) {
			super(id, //
					OpenemsComponent.ChannelId.values(), //
					channelIds);
		}

		/**
		 * Adds a Channel after Component activation, simulating an asynchronously
		 * created Channel.
		 *
		 * @param channelId the Channel-ID
		 */
		public void addChannelLater(io.openems.edge.common.channel.ChannelId channelId) {
			this.addChannel(channelId);
		}

		@Override
		protected DummySourceComponent self() {
			return this;
		}
	}
}
