package io.openems.edge.evse.chargepoint.ambibox;

import static io.openems.common.channel.Level.FAULT;
import static io.openems.common.channel.Level.WARNING;
import static io.openems.common.channel.PersistencePriority.HIGH;
import static io.openems.common.channel.Unit.PERCENT;
import static io.openems.common.channel.Unit.WATT;
import static io.openems.common.types.OpenemsType.BOOLEAN;
import static io.openems.common.types.OpenemsType.INTEGER;
import static io.openems.common.types.OpenemsType.STRING;

import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.meter.api.ElectricityMeter;

public abstract class EvseChargePointAmbibox extends AbstractOpenemsComponent
		implements EvseChargePoint, ElectricityMeter {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {

		/**
		 * Power DC in [W]; positive value = charging the EV. Via MQTT topic
		 * 'measurement/powerDc'.
		 */
		POWER_DC(Doc.of(INTEGER)//
				.unit(WATT)), //

		/**
		 * State of Charge of the EV battery in [%]. Via MQTT topic 'session/soc'.
		 */
		EV_SOC(Doc.of(INTEGER)//
				.unit(PERCENT)), //

		/**
		 * An Electric-Vehicle is connected. Via MQTT topic 'session/connected'.
		 */
		EV_CONNECTED(Doc.of(BOOLEAN)//
				.persistencePriority(HIGH)), //

		/**
		 * Session state of the charger as reported via MQTT topic 'session/state'.
		 */
		SESSION_STATE(Doc.of(STRING)//
				.persistencePriority(HIGH)), //

		/**
		 * A replug of the Electric-Vehicle is required. Via MQTT topic
		 * 'session/replugRequired'.
		 */
		REPLUG_REQUIRED(Doc.of(BOOLEAN)), //

		/**
		 * Wake up is currently blocked by the charger. Via MQTT topic
		 * 'session/wakeUpBlocked'.
		 */
		WAKE_UP_BLOCKED(Doc.of(BOOLEAN)), //

		/**
		 * Session state is an error; see {@link ChannelId#SESSION_STATE}.
		 */
		STATE_SESSION_ERROR(Doc.of(FAULT)//
				.text("Charging session error - replug the EV")), //

		/**
		 * A replug of the Electric-Vehicle is required; see
		 * {@link ChannelId#REPLUG_REQUIRED}.
		 */
		STATE_REPLUG_REQUIRED(Doc.of(WARNING)//
				.text("Replug of the EV required")); //

		private final Doc doc;

		private ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}

	protected EvseChargePointAmbibox(io.openems.edge.common.channel.ChannelId[] firstInitialChannelIds,
			io.openems.edge.common.channel.ChannelId[]... furtherInitialChannelIds) {
		super(firstInitialChannelIds, furtherInitialChannelIds);
	}

	/**
	 * Gets the Channel for {@link ChannelId#EV_CONNECTED}.
	 *
	 * @return the Channel
	 */
	public Channel<Boolean> getEvConnectedChannel() {
		return this.channel(ChannelId.EV_CONNECTED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#SESSION_STATE}.
	 *
	 * @return the Channel
	 */
	public Channel<String> getSessionStateChannel() {
		return this.channel(ChannelId.SESSION_STATE);
	}

	/**
	 * Gets the Channel for {@link ChannelId#REPLUG_REQUIRED}.
	 *
	 * @return the Channel
	 */
	public Channel<Boolean> getReplugRequiredChannel() {
		return this.channel(ChannelId.REPLUG_REQUIRED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#WAKE_UP_BLOCKED}.
	 *
	 * @return the Channel
	 */
	public Channel<Boolean> getWakeUpBlockedChannel() {
		return this.channel(ChannelId.WAKE_UP_BLOCKED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#STATE_SESSION_ERROR}.
	 *
	 * @return the Channel
	 */
	public Channel<Boolean> getStateSessionErrorChannel() {
		return this.channel(ChannelId.STATE_SESSION_ERROR);
	}

}
