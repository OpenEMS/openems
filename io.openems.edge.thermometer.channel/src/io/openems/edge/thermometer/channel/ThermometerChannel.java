package io.openems.edge.thermometer.channel;

import io.openems.common.channel.Level;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.channel.StateChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.thermometer.api.Thermometer;

/**
 * A {@link Thermometer} that mirrors the value of any other Channel.
 *
 * <p>
 * See {@link ThermometerChannelImpl} for the implementation.
 */
public interface ThermometerChannel extends Thermometer, OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		/**
		 * The configured source Channel-Address could not be resolved.
		 *
		 * <ul>
		 * <li>Interface: ThermometerChannel
		 * <li>Type: State
		 * </ul>
		 */
		SOURCE_CHANNEL_NOT_FOUND(Doc.of(Level.WARNING) //
				.text("The configured source Channel could not be found")), //
		/**
		 * The source Channel does not carry a temperature unit, so the value cannot be
		 * converted automatically. Configure the source unit explicitly.
		 *
		 * <ul>
		 * <li>Interface: ThermometerChannel
		 * <li>Type: State
		 * </ul>
		 */
		WRONG_SOURCE_UNIT(Doc.of(Level.WARNING) //
				.text("The source Channel has no temperature unit; configure the source unit explicitly")); //

		private final Doc doc;

		private ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}

	/**
	 * Gets the Channel for {@link ChannelId#SOURCE_CHANNEL_NOT_FOUND}.
	 *
	 * @return the Channel
	 */
	public default StateChannel getSourceChannelNotFoundChannel() {
		return this.channel(ChannelId.SOURCE_CHANNEL_NOT_FOUND);
	}

	/**
	 * Gets the Source-Channel-Not-Found Warning State. See
	 * {@link ChannelId#SOURCE_CHANNEL_NOT_FOUND}.
	 *
	 * @return the Channel {@link Value}
	 */
	public default Value<Boolean> getSourceChannelNotFound() {
		return this.getSourceChannelNotFoundChannel().value();
	}

	/**
	 * Internal method to set the 'nextValue' on
	 * {@link ChannelId#SOURCE_CHANNEL_NOT_FOUND} Channel.
	 *
	 * @param value the next value
	 */
	public default void _setSourceChannelNotFound(boolean value) {
		this.getSourceChannelNotFoundChannel().setNextValue(value);
	}

	/**
	 * Gets the Channel for {@link ChannelId#WRONG_SOURCE_UNIT}.
	 *
	 * @return the Channel
	 */
	public default StateChannel getWrongSourceUnitChannel() {
		return this.channel(ChannelId.WRONG_SOURCE_UNIT);
	}

	/**
	 * Gets the Wrong-Source-Unit Warning State. See
	 * {@link ChannelId#WRONG_SOURCE_UNIT}.
	 *
	 * @return the Channel {@link Value}
	 */
	public default Value<Boolean> getWrongSourceUnit() {
		return this.getWrongSourceUnitChannel().value();
	}

	/**
	 * Internal method to set the 'nextValue' on {@link ChannelId#WRONG_SOURCE_UNIT}
	 * Channel.
	 *
	 * @param value the next value
	 */
	public default void _setWrongSourceUnit(boolean value) {
		this.getWrongSourceUnitChannel().setNextValue(value);
	}

}
