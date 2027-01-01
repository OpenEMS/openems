package io.openems.edge.thermometer.core;

import io.openems.common.channel.Level;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.thermometer.api.Thermometer;

/**
 * A {@link Thermometer} that exposes the value of any other Channel.
 *
 * <p>
 * See {@link ThermometerFromChannelImpl} for the implementation.
 */
public interface ThermometerFromChannel extends Thermometer, OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		/**
		 * The configured source Component or Channel could not be resolved.
		 *
		 * <ul>
		 * <li>Interface: ThermometerFromChannel
		 * <li>Type: State
		 * </ul>
		 */
		SOURCE_CHANNEL_NOT_FOUND(Doc.of(Level.WARNING)//
				.translationKey(ThermometerFromChannel.class, "sourceChannelNotFound")), //
		/**
		 * The source Channel does not carry a temperature unit, so the value cannot be
		 * converted automatically.
		 *
		 * <ul>
		 * <li>Interface: ThermometerFromChannel
		 * <li>Type: State
		 * </ul>
		 */
		WRONG_SOURCE_UNIT(Doc.of(Level.WARNING)//
				.translationKey(ThermometerFromChannel.class, "wrongSourceUnit")); //

		private final Doc doc;

		private ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}
}
