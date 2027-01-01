package io.openems.edge.timeofusetariff.rabotcharge;

import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSource;
import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.timeofusetariff.api.TimeOfUseTariff;

public interface TimeOfUseTariffRabotCharge extends TimeOfUseTariff, OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		/**
		 * Where the current prices come from: contract-specific prices or the zone
		 * price fallback.
		 */
		PRICE_SOURCE(Doc.of(PriceSource.values())//
				.translationKey(TimeOfUseTariffRabotCharge.class, "priceSource")), //
		;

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
	 * Internal method to set the 'nextValue' on {@link ChannelId#PRICE_SOURCE}
	 * Channel.
	 *
	 * @param value the next value
	 */
	public default void _setPriceSource(PriceSource value) {
		this.getPriceSourceChannel().setNextValue(value);
	}

	/**
	 * Gets the price source value. See {@link ChannelId#PRICE_SOURCE}.
	 *
	 * @return the Channel {@link Value}
	 */
	public default Value<PriceSource> getPriceSource() {
		return this.getPriceSourceChannel().value();
	}

	/**
	 * Gets the Channel for {@link ChannelId#PRICE_SOURCE}.
	 *
	 * @return the Channel
	 */
	public default Channel<PriceSource> getPriceSourceChannel() {
		return this.channel(ChannelId.PRICE_SOURCE);
	}

}
