package io.openems.edge.controller.ess.single.userevent;

import java.time.LocalDateTime;
import java.util.UUID;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

public class EssSmartOneShotEvent extends EssUserEvent {

	public static final Fitness.CustomConstraint SMART_ONE_SHOT_ENERGY_MISSING = new Fitness.CustomConstraint(//
			"smartOneShotEnergyMissing", //
			Fitness.CustomConstraint.Position.AFTER_HARD_CONSTRAINT_VIOLATIONS, //
			Fitness.CustomConstraint.Direction.LOWER_IS_BETTER);

	public record Key(UUID storedEventId) implements ScheduledUserEvent.Key {
	}

	private final Key key;
	private final LocalDateTime endTime;
	private final EssSmartOneShotPayload payload;

	public EssSmartOneShotEvent(UUID storedEventId, LocalDateTime endTime, EssSmartOneShotPayload payload) {
		this.key = new Key(storedEventId);
		this.endTime = endTime;
		this.payload = payload;
	}

	@Override
	public Key getKey() {
		return this.key;
	}

	@Override
	public boolean isExecutionPossible(EssUserEventRunContext context) {
		return true;
	}

	@Override
	public void run(EssUserEventRunContext context, ScheduleEditor scheduleEditor) {
		if (!this.isGridInteractionAllowed(context)) {
			scheduleEditor.markEventAsCompleted();
			return;
		}
		// Smart one-shot does not override the scheduled mode at runtime;
		// the optimizer chooses the cheapest modes to reach targetSoc by endTime.
	}

	@Override
	public void evaluatePeriod(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow ef,
			Fitness.Builder fitness) {
		final var start = period.time().toLocalDateTime();
		final var end = start.plus(period.duration().duration);
		if (!start.isBefore(this.endTime) || end.isBefore(this.endTime)) {
			return;
		}
		final int targetEnergyWh = (int) Math.round(gsc.goc.ess().totalEnergy() * (this.payload.targetSoc() / 100.0));
		final int energyAfterPeriod = gsc.ess.getInitialEnergy() - ef.getEss();
		final int missingEnergyWh = switch (this.payload.direction()) {
		case CHARGE -> Math.max(0, targetEnergyWh - energyAfterPeriod);
		case DISCHARGE -> Math.max(0, energyAfterPeriod - targetEnergyWh);
		};
		fitness.addCustomConstraint(SMART_ONE_SHOT_ENERGY_MISSING, missingEnergyWh);
	}

	private boolean isGridInteractionAllowed(EssUserEventRunContext context) {
		return switch (this.payload.direction()) {
		case CHARGE -> context.isChargeFromGridAllowed();
		case DISCHARGE -> context.isDischargeToGridAllowed();
		};
	}
}
