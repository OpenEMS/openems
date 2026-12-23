package io.openems.edge.energy.optimizer.app;

import static io.openems.common.utils.JsonUtils.buildJsonArray;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.edge.common.type.Phase;
import io.openems.edge.evse.api.common.ApplyPhaseSwitch;
import io.openems.edge.evse.api.common.ApplySetPoint;

public class EvseParamsBuilder {
	private final String id;
	private int minCurrent = 6;
	private int maxCurrent = 16;
	private int capacity = 50000;
	private Phase.SingleOrThreePhase activePhase;
	private boolean autoPhaseSwitchEnabled = false;
	private final ImmutableList.Builder<JsonElement> tasks = ImmutableList.builder();

	public EvseParamsBuilder(String id) {
		this.id = id;
		this.setActivePhase(Phase.SingleOrThreePhase.THREE_PHASE);
	}

	public EvseParamsBuilder setActivePhase(Phase.SingleOrThreePhase phase) {
		this.activePhase = phase;
		return this;
	}

	public EvseParamsBuilder setMinCurrent(int minCurrentInAmpere) {
		this.minCurrent = minCurrentInAmpere;
		return this;
	}

	public EvseParamsBuilder setMaxCurrent(int maxCurrentInAmpere) {
		this.maxCurrent = maxCurrentInAmpere;
		return this;
	}

	public EvseParamsBuilder setCapacity(int capacityInWh) {
		this.capacity = capacityInWh;
		return this;
	}

	/**
	 * Enables automatic phase switching for the EVSE.
	 *
	 * @return this
	 */
	public EvseParamsBuilder enableAutoPhaseSwitch() {
		this.autoPhaseSwitchEnabled = true;
		return this;
	}

	/**
	 * Adds a daily smart event to the EVSE.
	 *
	 * @param time       the start time of the event, in format "HH:mm:ss" (e.g.,
	 *                   "08:00:00")
	 * @param whToCharge the amount of energy to charge in [Wh]
	 * @return this
	 */
	public EvseParamsBuilder addDailySmartEvent(String time, int whToCharge) {
		this.tasks.add(buildJsonObject() //
				.addProperty("@type", "Task") //
				.addProperty("start", time) //
				.addProperty("duration", "PT0M") //
				.add("recurrenceRules", buildJsonArray() //
						.add(buildJsonObject() //
								.addProperty("frequency", "daily") //
								.build())
						.build())
				.add("openems.io:payload", buildJsonObject() //
						.addProperty("class", "Smart") //
						.addProperty("whToCharge", whToCharge) //
						.build())
				.build());
		return this;
	}

	private JsonObject createApplySetPoint(Phase.SingleOrThreePhase phase) {
		final var setPoint = new ApplySetPoint.Ability.Ampere(phase, 0, 0);
		return buildJsonObject() //
				.addProperty("class", "Watt") //
				.addProperty("phase", phase.name()) //
				.addProperty("min", setPoint.toPower(this.minCurrent)) //
				.addProperty("max", setPoint.toPower(this.maxCurrent)) //
				.addProperty("step", 1) //
				.build();
	}

	private JsonObject buildApplySetPoint() {
		return this.createApplySetPoint(this.activePhase);
	}

	private JsonObject buildApplyPhaseSwitch() {
		final var direction = switch (this.activePhase) {
		case SINGLE_PHASE -> ApplyPhaseSwitch.PhaseSwitchDirection.TO_THREE_PHASE;
		case THREE_PHASE -> ApplyPhaseSwitch.PhaseSwitchDirection.TO_SINGLE_PHASE;
		};

		return buildJsonObject() //
				.addProperty("direction", direction.name()) //
				.add("phaseSwitchAbility", buildJsonObject() // )
						.addProperty("class", "Internal") //
						.build()) //
				.add("oppositePhaseApplySetPoint", this.createApplySetPoint(this.activePhase.getOppositePhase())) //
				.build();
	}

	private JsonArray buildTasks() {
		final var tasksList = this.tasks.build();
		final var array = buildJsonArray();
		for (var task : tasksList) {
			array.add(task);
		}

		return array.build();
	}

	public JsonObject build() {
		return buildJsonObject() //
				.addProperty("ctrlSingleId", this.id) //
				.addProperty("chargePointId", "evseChargePoint0") //
				.addProperty("mode", "ZERO") //
				.addProperty("activePower", 0) //
				.addProperty("sessionEnergy", 0) //
				.addProperty("sessionEnergyLimit", (Integer) null) //
				.addProperty("history", "") //
				.addProperty("phaseSwitching", this.autoPhaseSwitchEnabled ? "AUTOMATIC" : "DISABLE") //
				.add("combinedAbilities", buildJsonObject() //
						.add("chargePointAbilities", buildJsonObject() //
								.add("applySetPoint", this.buildApplySetPoint()) //
								.add("phaseSwitch", this.buildApplyPhaseSwitch()) //
								.addProperty("isEvConnected", true) //
								.addProperty("isReadyForCharging", true) //
								.build()) //
						.add("electricVehicleAbilities", buildJsonObject() //
								.add("singlePhaseLimit", buildJsonObject() //
										.addProperty("class", "Watt") //
										.addProperty("phase", "SINGLE_PHASE") //
										.addProperty("min", 1380) //
										.addProperty("max", 7360) //
										.addProperty("step", 1) //
										.build()) //
								.add("threePhaseLimit", buildJsonObject() //
										.addProperty("class", "Watt") //
										.addProperty("phase", "THREE_PHASE") //
										.addProperty("min", 4140) //
										.addProperty("max", 11040) //
										.addProperty("step", 1) //
										.build()) //
								.addProperty("capacity", this.capacity) //
								.addProperty("canInterrupt", true) //
								.build()) //
						.addProperty("isReadyForCharging", true) //
						.add("applySetPoint", this.buildApplySetPoint()) //
						.add("phaseSwitch", this.buildApplyPhaseSwitch()) //
						.build()) //
				.add("tasks", this.buildTasks()) //
				.build();
	}

}
