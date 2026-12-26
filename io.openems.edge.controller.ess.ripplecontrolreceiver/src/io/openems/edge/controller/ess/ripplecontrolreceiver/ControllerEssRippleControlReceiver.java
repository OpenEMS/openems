package io.openems.edge.controller.ess.ripplecontrolreceiver;

import static io.openems.common.channel.PersistencePriority.HIGH;
import static io.openems.common.types.OpenemsType.INTEGER;
import static io.openems.common.types.OpenemsType.LONG;

import io.openems.common.channel.Unit;
import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.channel.IntegerReadChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.api.Controller;

public interface ControllerEssRippleControlReceiver extends Controller, OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {

		RESTRICTION_MODE(Doc.of(EssRestrictionLevel.values())//
				.persistencePriority(HIGH)), //

		CUMULATED_RESTRICTION_TIME(Doc.of(LONG)//
				.unit(Unit.CUMULATED_SECONDS)//
				.persistencePriority(HIGH)), //

		/**
		 * Allowed grid feed-in during a restriction.
		 *
		 * <p>
		 * Reference power (installed PV peak power of _meta, otherwise MaxApparentPower
		 * of the Ess) multiplied by the {@link EssRestrictionLevel}. Null if there is
		 * no restriction or no reference power.
		 */
		GRID_FEED_IN_LIMIT(Doc.of(INTEGER)//
				.unit(Unit.WATT)//
				.persistencePriority(HIGH)//
				.text("Allowed grid feed-in during a restriction")), //

		/**
		 * AC active power limit applied to the configured Ess during a restriction.
		 */
		ESS_ACTIVE_POWER_LIMIT(Doc.of(INTEGER)//
				.unit(Unit.WATT)//
				.text("AC active power limit applied to the configured Ess during a restriction")); //

		private final Doc doc;

		ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}

	}

	/**
	 * Gets the Channel for {@link ChannelId#RESTRICTION_MODE}.
	 *
	 * @return the Channel
	 */
	default Channel<Boolean> getRestrictionModeChannel() {
		return this.channel(ChannelId.RESTRICTION_MODE);
	}

	/**
	 * Gets the restriction mode. See {@link ChannelId#RESTRICTION_MODE}.
	 *
	 * @return the Channel {@link Value}
	 */
	default EssRestrictionLevel getRestrictionMode() {
		return this.getRestrictionModeChannel().value().asEnum();
	}

	/**
	 * Gets the Channel for {@link ChannelId#GRID_FEED_IN_LIMIT}.
	 *
	 * @return the Channel
	 */
	default IntegerReadChannel getGridFeedInLimitChannel() {
		return this.channel(ChannelId.GRID_FEED_IN_LIMIT);
	}

	/**
	 * Gets the allowed grid feed-in during a restriction in [W]. See
	 * {@link ChannelId#GRID_FEED_IN_LIMIT}.
	 *
	 * @return the Channel {@link Value}
	 */
	default Value<Integer> getGridFeedInLimit() {
		return this.getGridFeedInLimitChannel().value();
	}

	/**
	 * Gets the Channel for {@link ChannelId#ESS_ACTIVE_POWER_LIMIT}.
	 *
	 * @return the Channel
	 */
	default IntegerReadChannel getEssActivePowerLimitChannel() {
		return this.channel(ChannelId.ESS_ACTIVE_POWER_LIMIT);
	}

	/**
	 * Represents the current {@link EssRestrictionLevel}.
	 * 
	 * <p>
	 * This is determined by the external ripple control signals.
	 * </p>
	 * 
	 * @return the current restriction level.
	 */
	EssRestrictionLevel essRestrictionLevel();

	/**
	 * Calculates the allowed grid feed-in power for the current
	 * {@link EssRestrictionLevel}, i.e. the reference power multiplied by its
	 * limitation factor (0/30/60 %).
	 *
	 * <p>
	 * The reference should be the installed PV peak power; the MaxApparentPower of
	 * the inverter is only a fallback if it is unknown. Combining it with other
	 * limits is up to the caller.
	 *
	 * <p>
	 * Note: this calculation is planned to move to Meta, so that all grid limits
	 * are provided centrally.
	 *
	 * @param maxReferencePower the installed PV peak power in [Wp]
	 * @return the allowed grid feed-in power in [W]
	 */
	default int getDynamicGridFeedInLimit(int maxReferencePower) {
		return (int) (maxReferencePower * this.essRestrictionLevel().getLimitationFactor());
	}
}
