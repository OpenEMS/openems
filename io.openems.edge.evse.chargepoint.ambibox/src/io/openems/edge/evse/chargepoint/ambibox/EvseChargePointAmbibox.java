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
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.meter.api.ElectricityMeter;

public interface EvseChargePointAmbibox extends EvseChargePoint, ElectricityMeter {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {

		POWER_DC(Doc.of(INTEGER)//
				.unit(WATT)//
				.text("Power DC in [W]; positive value = charging the EV. Via MQTT topic 'powerDc' (the charger reports a negative value while charging, the sign is inverted).")), //

		CURRENT_DC(Doc.of(FLOAT)//
				.unit(AMPERE)//
				.text("Current DC in [A]; positive value = charging the EV. Via MQTT topic 'currentDc' (sign inverted, see POWER_DC).")), //

		VOLTAGE_DC(Doc.of(FLOAT)//
				.unit(VOLT)//
				.text("Voltage DC in [V]. Via MQTT topic 'voltageDc'.")), //

		INVERTER_TEMPERATURE(Doc.of(FLOAT)//
				.unit(DEGREE_CELSIUS)//
				.text("Inverter temperature in [°C]. Via MQTT topic 'inverterTemperature'.")), //

		EV_SOC(Doc.of(INTEGER)//
				.unit(PERCENT)//
				.text("State of Charge of the EV battery in [%]. Via MQTT topic 'soc'.")), //

		EV_CONNECTED(Doc.of(BOOLEAN)//
				.persistencePriority(HIGH)//
				.text("An Electric-Vehicle is connected. Via MQTT topic 'evConnected'.")), //

		SESSION_STATE(Doc.of(STRING)//
				.persistencePriority(HIGH)//
				.text("Session state of the charger as reported via MQTT topic 'sessionState' (e.g. STOPPED, CHARGE_LOOP, ERROR).")), //

		CONTROL_MODE(Doc.of(ControlMode.values())//
				.persistencePriority(HIGH)//
				.text("Control mode of the charger as reported via MQTT topic 'controlMode'. The 'limitChargePower' limit is accepted in LIMITABLE and CONTROLLABLE; only DISABLED ignores it.")), //

		SLEEP(Doc.of(BOOLEAN)//
				.text("Charger is asleep. Via MQTT topic 'sleep'.")), //

		ENERGY_SESSION(Doc.of(LONG)//
				.unit(WATT_HOURS)//
				.text("Energy charged in the current session in [Wh]. Via MQTT topic 'energyAcImportSession'.")), //

		WAKE_UP_BLOCKED(Doc.of(BOOLEAN)//
				.text("Wake up is currently blocked by the charger. Via MQTT topic 'wakeUpBlocked'.")), //

		STATE_SESSION_ERROR(Doc.of(FAULT)//
				.text("Charging session error - replug the EV (see SESSION_STATE)")), //

		REPLUG_REQUIRED(Doc.of(WARNING)//
				.text("Replug of the EV required")), //

		STATE_CONTROL_DISABLED(Doc.of(WARNING)//
				.text("Charger control mode is DISABLED while the component is not read-only; the charger ignores limits in this mode. LIMITABLE and CONTROLLABLE both accept the 'limitChargePower' limit (see CONTROL_MODE).")); //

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
	 * Gets the Channel for {@link ChannelId#EV_CONNECTED}.
	 *
	 * @return the Channel
	 */
	public default Channel<Boolean> getEvConnectedChannel() {
		return this.channel(ChannelId.EV_CONNECTED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#SESSION_STATE}.
	 *
	 * @return the Channel
	 */
	public default Channel<String> getSessionStateChannel() {
		return this.channel(ChannelId.SESSION_STATE);
	}

	/**
	 * Gets the Channel for {@link ChannelId#CONTROL_MODE}.
	 *
	 * @return the Channel
	 */
	public default Channel<ControlMode> getControlModeChannel() {
		return this.channel(ChannelId.CONTROL_MODE);
	}

	/**
	 * Gets the Channel for {@link ChannelId#REPLUG_REQUIRED}.
	 *
	 * @return the Channel
	 */
	public default Channel<Boolean> getReplugRequiredChannel() {
		return this.channel(ChannelId.REPLUG_REQUIRED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#WAKE_UP_BLOCKED}.
	 *
	 * @return the Channel
	 */
	public default Channel<Boolean> getWakeUpBlockedChannel() {
		return this.channel(ChannelId.WAKE_UP_BLOCKED);
	}

	/**
	 * Gets the Channel for {@link ChannelId#STATE_SESSION_ERROR}.
	 *
	 * @return the Channel
	 */
	public default Channel<Boolean> getStateSessionErrorChannel() {
		return this.channel(ChannelId.STATE_SESSION_ERROR);
	}

}
