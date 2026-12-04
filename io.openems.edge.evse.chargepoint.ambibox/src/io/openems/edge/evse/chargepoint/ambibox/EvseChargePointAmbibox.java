package io.openems.edge.evse.chargepoint.ambibox;

import static io.openems.common.channel.Level.FAULT;
import static io.openems.common.channel.Level.WARNING;
import static io.openems.common.channel.PersistencePriority.HIGH;
import static io.openems.common.channel.Unit.AMPERE;
import static io.openems.common.channel.Unit.DEGREE_CELSIUS;
import static io.openems.common.channel.Unit.PERCENT;
import static io.openems.common.channel.Unit.VOLT;
import static io.openems.common.channel.Unit.WATT;
import static io.openems.common.channel.Unit.WATT_HOURS;
import static io.openems.common.types.OpenemsType.BOOLEAN;
import static io.openems.common.types.OpenemsType.FLOAT;
import static io.openems.common.types.OpenemsType.INTEGER;
import static io.openems.common.types.OpenemsType.LONG;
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
		 * Power DC in [W]; positive value = charging the EV. Via MQTT topic 'powerDc'
		 * (the charger reports a negative value while charging, the sign is inverted).
		 */
		POWER_DC(Doc.of(INTEGER)//
				.unit(WATT)), //

		/**
		 * Current DC in [A]; positive value = charging the EV. Via MQTT topic
		 * 'currentDc' (sign inverted, see {@link ChannelId#POWER_DC}).
		 */
		CURRENT_DC(Doc.of(FLOAT)//
				.unit(AMPERE)), //

		/**
		 * Voltage DC in [V]. Via MQTT topic 'voltageDc'.
		 */
		VOLTAGE_DC(Doc.of(FLOAT)//
				.unit(VOLT)), //

		/**
		 * Inverter temperature in [°C]. Via MQTT topic 'inverterTemperature'.
		 */
		INVERTER_TEMPERATURE(Doc.of(FLOAT)//
				.unit(DEGREE_CELSIUS)), //

		/**
		 * State of Charge of the EV battery in [%]. Via MQTT topic 'soc'.
		 */
		EV_SOC(Doc.of(INTEGER)//
				.unit(PERCENT)), //

		/**
		 * An Electric-Vehicle is connected. Via MQTT topic 'evConnected'.
		 */
		EV_CONNECTED(Doc.of(BOOLEAN)//
				.persistencePriority(HIGH)), //

		/**
		 * Session state of the charger as reported via MQTT topic 'sessionState'
		 * (e.g. STOPPED, CHARGE_LOOP, ERROR).
		 */
		SESSION_STATE(Doc.of(STRING)//
				.persistencePriority(HIGH)), //

		/**
		 * Control mode of the charger as reported via MQTT topic 'controlMode' (e.g.
		 * DISABLED, LIMITABLE, CONTROLLABLE). Set-points are only accepted in
		 * CONTROLLABLE mode.
		 */
		CONTROL_MODE(Doc.of(STRING)//
				.persistencePriority(HIGH)), //

		/**
		 * Charger is asleep. Via MQTT topic 'sleep'.
		 */
		SLEEP(Doc.of(BOOLEAN)), //

		/**
		 * Energy charged in the current session in [Wh]. Via MQTT topic
		 * 'energyAcImportSession'.
		 */
		ENERGY_SESSION(Doc.of(LONG)//
				.unit(WATT_HOURS)), //

		/**
		 * A replug of the Electric-Vehicle is required. Via MQTT topic
		 * 'replugRequired'.
		 */
		REPLUG_REQUIRED(Doc.of(BOOLEAN)), //

		/**
		 * Wake up is currently blocked by the charger. Via MQTT topic 'wakeUpBlocked'.
		 */
		WAKE_UP_BLOCKED(Doc.of(BOOLEAN)), //

		/**
		 * Session state is ERROR; see {@link ChannelId#SESSION_STATE}.
		 */
		STATE_SESSION_ERROR(Doc.of(FAULT)//
				.text("Charging session error - replug the EV")), //

		/**
		 * A replug of the Electric-Vehicle is required; see
		 * {@link ChannelId#REPLUG_REQUIRED}.
		 */
		STATE_REPLUG_REQUIRED(Doc.of(WARNING)//
				.text("Replug of the EV required")), //

		/**
		 * Control mode is not CONTROLLABLE while the component is not read-only; the
		 * charger ignores set-points in this mode. See {@link ChannelId#CONTROL_MODE}.
		 */
		STATE_NOT_CONTROLLABLE(Doc.of(WARNING)//
				.text("Charger control mode is not CONTROLLABLE - set-points are ignored. "
						+ "Enable external/EMS control on the device")); //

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
	 * Gets the Channel for {@link ChannelId#CONTROL_MODE}.
	 *
	 * @return the Channel
	 */
	public Channel<String> getControlModeChannel() {
		return this.channel(ChannelId.CONTROL_MODE);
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
