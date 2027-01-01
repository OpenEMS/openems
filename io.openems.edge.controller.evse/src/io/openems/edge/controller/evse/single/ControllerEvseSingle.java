package io.openems.edge.controller.evse.single;

import static io.openems.common.channel.AccessMode.READ_WRITE;
import static io.openems.common.channel.PersistencePriority.HIGH;
import static io.openems.common.channel.Unit.UNIX_TIMESTAMP_SECONDS;
import static io.openems.common.channel.Unit.WATT;
import static io.openems.common.channel.Unit.WATT_HOURS;
import static io.openems.common.types.OpenemsType.INTEGER;
import static io.openems.common.types.OpenemsType.LONG;

import io.openems.common.channel.Level;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.channel.IntegerDoc;
import io.openems.edge.common.channel.IntegerReadChannel;
import io.openems.edge.common.channel.IntegerWriteChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;

public interface ControllerEvseSingle extends OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		STATE_MACHINE(Doc.of(EvseSingleState.values())//
				.text("Current State of State-Machine")//
				.persistencePriority(HIGH)), //

		ACTUAL_MODE(Doc.of(Mode.values())//
				.persistencePriority(HIGH)), //

		SESSION_ENERGY(Doc.of(INTEGER)//
				.unit(WATT_HOURS)//
				.persistencePriority(HIGH)), //

		PROBABLE_NEXT_PHASE_SWITCH_EPOCH_SECONDS(Doc.of(LONG)//
				.unit(UNIX_TIMESTAMP_SECONDS)//
				.text("Unix epoch seconds for the next probable automatic phase switch")//
				.persistencePriority(HIGH)), //

		EXTERNAL_MIN_CHARGE_POWER(new IntegerDoc() //
				.unit(WATT) //
				.accessMode(READ_WRITE) //
				.text("Externally requested minimum charge power in [W]")), //

		EXTERNAL_MAX_CHARGE_POWER(new IntegerDoc() //
				.unit(WATT) //
				.accessMode(READ_WRITE) //
				.text("Externally requested maximum charge power in [W]")), //

		EXTERNAL_STATIC_CHARGE_POWER(new IntegerDoc() //
				.unit(WATT) //
				.accessMode(READ_WRITE) //
				.text("Externally requested static charge power in [W]")), //

		PHASE_SWITCH_FAILED(Doc.of(Level.WARNING)) //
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
	 * Gets the Controller {@link Params}.
	 * 
	 * @return the {@link Params}
	 */
	Params getParams();

	/**
	 * Apply {@link ChargePointActions}.
	 * 
	 * @param mode    the {@link Mode}
	 * @param actions the {@link ChargePointActions}
	 */
	void apply(Mode mode, ChargePointActions actions);

	/**
	 * Gets the Channel for {@link ChannelId#SESSION_ENERGY}.
	 *
	 * @return the Channel
	 */
	default IntegerReadChannel getSessionEnergyChannel() {
		return this.channel(ChannelId.SESSION_ENERGY);
	}

	/**
	 * Gets the Channel for {@link ChannelId#EXTERNAL_MIN_CHARGE_POWER}.
	 *
	 * @return the Channel
	 */
	public default IntegerWriteChannel getExternalMinChargePowerChannel() {
		return this.channel(ChannelId.EXTERNAL_MIN_CHARGE_POWER);
	}

	/**
	 * Gets the Channel for {@link ChannelId#EXTERNAL_MAX_CHARGE_POWER}.
	 *
	 * @return the Channel
	 */
	public default IntegerWriteChannel getExternalMaxChargePowerChannel() {
		return this.channel(ChannelId.EXTERNAL_MAX_CHARGE_POWER);
	}

	/**
	 * Gets the Channel for {@link ChannelId#EXTERNAL_STATIC_CHARGE_POWER}.
	 *
	 * @return the Channel
	 */
	public default IntegerWriteChannel getExternalStaticChargePowerChannel() {
		return this.channel(ChannelId.EXTERNAL_STATIC_CHARGE_POWER);
	}

	/**
	 * Gets the Energy that was charged during the current in [Wh]. See
	 * {@link ChannelId#SESSION_ENERGY}.
	 *
	 * @return the Channel {@link Value}
	 */
	default Value<Integer> getSessionEnergy() {
		return this.getSessionEnergyChannel().value();
	}

	/**
	 * Internal method to set the 'nextValue' on {@link ChannelId#SESSION_ENERGY}
	 * Channel.
	 *
	 * @param value the next value
	 */
	default void _setSessionEnergy(int value) {
		this.getSessionEnergyChannel().setNextValue(value);
	}

	/**
	 * Gets the {@link EvseUserEventManager} for this Controller.
	 *
	 * @return the {@link EvseUserEventManager}
	 */
	EvseUserEventManager getUserEventManager();

	/**
	 * Gets the {@link ChargeSessionManager} for this Controller.
	 *
	 * @return the {@link ChargeSessionManager}
	 */
	ChargeSessionManager getChargeSessionManager();

	/**
	 * Returns an implementation for {@link ClusterCommands} that can be used by the
	 * cluster controller to send commands to this single controller.
	 * 
	 * <p>
	 * Should not be used outside the cluster controller.
	 * 
	 * @return an implementation of {@link ClusterCommands}
	 */
	ClusterCommands getCommandsForCluster();

	interface ClusterCommands {
		/**
		 * Increases the charge session energy for this single ctrl by using the
		 * reported session energy from the charge point and returns the increase in
		 * [Wh].
		 * 
		 * @return the increase in charge session energy in [Wh]
		 */
		int increaseChargeSessionEnergy();
	}
}
