package io.openems.edge.controller.evse.single;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static io.openems.edge.evse.api.common.ApplySetPoint.Ability.EMPTY_APPLY_SET_POINT_ABILITY;

import java.time.Clock;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.manager.UserEvents;
import io.openems.edge.controller.evse.single.Types.History;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.evse.api.common.ApplySetPoint;

/**
 * Parameters of one Evse.Controller.Single. Contains configuration settings,
 * runtime parameters and CombinedAbilities of Charge-Point and
 * Electric-Vehicle.
 */
public record Params(//
		/**
		 * Unique Component-ID of Evse.Controller.Single.
		 */
		String ctrlSingleId,
		/**
		 * Unique Component-ID of the EvseChargePoint.
		 */
		String chargePointId,
		/**
		 * Mode configuration of Evse.Controller.Single.
		 */
		Mode mode, //
		/**
		 * The measured ActivePower; possibly null.
		 */
		Integer activePower, //
		/**
		 * Details of the current charge session; can't be null.
		 */
		ChargeSession chargeSession, //
		/**
		 * The configured Session-Energy Limit; possibly null.
		 */
		Integer sessionEnergyLimit, //
		/**
		 * History data
		 */
		History history, //
		/**
		 * Current state of the state machine.
		 */
		EvseSingleState state, //
		/**
		 * PhaseSwitching configuration of Evse.Controller.Single.
		 */
		PhaseSwitching phaseSwitching, //
		/**
		 * The CombinedAbilities of Charge-Point and Electric-Vehicle.
		 */
		CombinedAbilities combinedAbilities, //
		ExternalLimits externalLimits, //
		UserEvents<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext> userEvents //
) {

	public record ExternalLimits(Integer minChargePower, Integer maxChargePower, Integer staticChargePower) {
	}

	public Params(String ctrlSingleId, String chargePointId, Mode mode, Integer activePower,
			ChargeSession chargeSession, Integer sessionEnergyLimit, History history, EvseSingleState state,
			PhaseSwitching phaseSwitching, CombinedAbilities combinedAbilities,
			UserEvents<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext> userEvents) {
		this(ctrlSingleId, chargePointId, mode, activePower, chargeSession, sessionEnergyLimit, history, state,
				phaseSwitching, combinedAbilities, new ExternalLimits(null, null, null), userEvents);
	}

	/**
	 * Return if it's currently possible to do a phase switch.
	 * 
	 * @return true if a phase switch is currently allowed.
	 */
	public boolean canCurrentlyDoPhaseSwitch() {
		if (this.phaseSwitching() == PhaseSwitching.DISABLE) {
			return false;
		}

		final var isNotCharging = this.state == EvseSingleState.CHARGE_PAUSED
				|| this.state == EvseSingleState.CHARGE_DISABLED;

		if (!this.combinedAbilities().electricVehicleAbilities().canInterrupt() && !isNotCharging) {
			return false;
		}

		return true;
	}

	/**
	 * Creates a set point that spans from the min of 1-phase to the max of 3-phase
	 * apply set point. If the charging station does not support a phase switch or
	 * if a phase switch is currently not possible, it returns only the active apply
	 * set point.
	 * 
	 * @return Apply set point
	 */
	public ApplySetPoint.Ability.Watt createApplySetPointForAllPhases() {
		final var currentPhaseSetPoint = this.combinedAbilities().applySetPoint();
		final var oppositePhaseSetPoint = this.getOppositePhaseSwitchApplySetPoint();

		if (this.canCurrentlyDoPhaseSwitch() && this.phaseSwitching() == PhaseSwitching.AUTOMATIC
				&& oppositePhaseSetPoint != null) {
			return new ApplySetPoint.Ability.Watt(//
					null, //
					Math.min(currentPhaseSetPoint.min(), oppositePhaseSetPoint.min()), //
					Math.max(currentPhaseSetPoint.max(), oppositePhaseSetPoint.max()), //
					currentPhaseSetPoint.step());
		}

		return currentPhaseSetPoint;
	}

	private ApplySetPoint.Ability.Watt getOppositePhaseSwitchApplySetPoint() {
		if (this.combinedAbilities().phaseSwitch() == null) {
			return null;
		}

		final var oppositeApplySetPoint = this.combinedAbilities().phaseSwitch().oppositePhaseApplySetPoint();
		if (oppositeApplySetPoint == null || oppositeApplySetPoint.equals(EMPTY_APPLY_SET_POINT_ABILITY)) {
			return null;
		}
		return oppositeApplySetPoint;
	}

	/**
	 * Applies the external charge-power limits to an apply set-point.
	 *
	 * @param mode              the effective mode
	 * @param baseApplySetPoint the apply set-point before external limits
	 * @return the limited apply set-point
	 */
	public ApplySetPoint.Ability.Watt applyExternalSetPoint(Mode mode, ApplySetPoint.Ability.Watt baseApplySetPoint) {
		var min = baseApplySetPoint.min();
		var max = baseApplySetPoint.max();
		if (this.externalLimits.maxChargePower() != null) {
			max = Math.clamp(this.externalLimits.maxChargePower(), min, max);
		}
		if (mode.isSurplusOrMinimum() && this.externalLimits.minChargePower() != null) {
			min = Math.clamp(this.externalLimits.minChargePower(), baseApplySetPoint.min(), max);
		}
		if (this.externalLimits.staticChargePower() != null && this.externalLimits.staticChargePower() > 0) {
			final var staticChargePower = Math.clamp(this.externalLimits.staticChargePower(), min, max);
			min = staticChargePower;
			max = staticChargePower;
		}

		return new ApplySetPoint.Ability.Watt(baseApplySetPoint.phase(), min, max, baseApplySetPoint.step());
	}

	/**
	 * Returns whether an external set-point disallows charging.
	 *
	 * @return true if charging is externally disabled
	 */
	public boolean isExternalChargeDisallowed() {
		return this.externalLimits.maxChargePower() != null && this.externalLimits.maxChargePower() <= 0
				|| this.externalLimits.staticChargePower() != null && this.externalLimits.staticChargePower() <= 0;
	}

	/**
	 * Returns whether an external static charge-power set-point is active.
	 *
	 * @return true if a positive static set-point is active
	 */
	public boolean hasExternalStaticChargePower() {
		return this.externalLimits.staticChargePower() != null && this.externalLimits.staticChargePower() > 0;
	}

	public static JsonSerializer<Params> serializer(Clock clock) {
		return jsonObjectSerializer(json -> {
			final var combinedAbilities = json.getObject("combinedAbilities", CombinedAbilities.serializer());
			final var chargeSession = ChargeSession.create(clock, json.getInt("sessionEnergy"));
			final var tasks = json.getObjectOrNull("tasks", JSCalendar.Tasks.serializer(clock, //
					StoredUserEvent.GenericPayload.serializer()));
			final var eventManager = EvseUserEventManager.byTasks(tasks, clock, //
					new EvseUserEventManager.EvseState(//
							combinedAbilities.chargePointAbilities().isEvConnected(), chargeSession));

			return new Params(//
					json.getString("ctrlSingleId"), //
					json.getString("chargePointId"), //
					json.getEnum("mode", Mode.class), //
					json.getOptionalInt("activePower").orElse(null), //
					chargeSession, //
					json.getOptionalInt("sessionEnergyLimit").orElse(null), //
					new History(), // TODO
					json.getOptionalEnum("state", EvseSingleState.class).orElse(null),
					json.getEnum("phaseSwitching", PhaseSwitching.class), //
					combinedAbilities, //
					new ExternalLimits(//
							json.getOptionalInt("externalMinChargePower").orElse(null), //
							json.getOptionalInt("externalMaxChargePower").orElse(null), //
							json.getOptionalInt("externalStaticChargePower").orElse(null)), //
					eventManager); //
		}, obj -> {
			return buildJsonObject() //
					.addProperty("ctrlSingleId", obj.ctrlSingleId) //
					.addProperty("chargePointId", obj.chargePointId) //
					.addProperty("mode", obj.mode) //
					.addProperty("activePower", obj.activePower) //
					.addProperty("sessionEnergy", obj.chargeSession.getChargedWh()) //
					.addProperty("sessionEnergyLimit", obj.sessionEnergyLimit) //
					.addProperty("history", "") // TODO
					.addProperty("state", obj.state) //
					.addProperty("phaseSwitching", obj.phaseSwitching) //
					.add("combinedAbilities", CombinedAbilities.serializer().serialize(obj.combinedAbilities)) //
					.addProperty("externalMinChargePower", obj.externalLimits.minChargePower()) //
					.addProperty("externalMaxChargePower", obj.externalLimits.maxChargePower()) //
					.addProperty("externalStaticChargePower", obj.externalLimits.staticChargePower()) //
					.build();
		});
	}
}
