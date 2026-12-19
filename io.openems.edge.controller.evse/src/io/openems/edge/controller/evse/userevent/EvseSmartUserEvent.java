package io.openems.edge.controller.evse.userevent;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.energy.api.handler.Fitness;

public class EvseSmartUserEvent extends EvseUserEvent {

	public static final Fitness.CustomConstraint EVSE_MISSING_CHARGE_WH = new Fitness.CustomConstraint(
			"EVSE_MISSING_CHARGE_WH", //
			Fitness.CustomConstraint.Position.AFTER_HARD_CONSTRAINT_VIOLATIONS, //
			Fitness.CustomConstraint.Direction.LOWER_IS_BETTER);

	private final int totalWhToCharge;
	private final Instant end;
	private final Clock clock;
	private final Key key;

	private int alreadyChargedWh;

	public EvseSmartUserEvent(int totalWhToCharge, Instant end, Clock clock, Key key) {
		this.totalWhToCharge = totalWhToCharge;
		this.end = end;
		this.clock = clock;
		this.key = key;
	}

	public int getTotalWhToCharge() {
		return this.totalWhToCharge;
	}

	public int getRemainingWhToCharge() {
		return Math.max(0, this.totalWhToCharge - this.alreadyChargedWh);
	}

	public int getAlreadyChargedWh() {
		return this.alreadyChargedWh;
	}

	@Override
	public Key getKey() {
		return this.key;
	}

	@Override
	public boolean isExecutionPossible(EvseUserEventManager.RunContext runContext) {
		return runContext.isEvConnected();
	}

	@Override
	public void run(EvseUserEventManager.RunContext context, ScheduleEditor scheduleEditor) {
		int remainingCharge = this.getRemainingWhToCharge();
		if (remainingCharge == 0) {
			scheduleEditor.markEventAsCompleted();
			return;
		}

		if (this.calculateTheoreticalChargableWhUntilEnd(context) < remainingCharge) {
			// Not enough time to charge the remaining energy until the end of the event
			// -> Force charging
			context.applyMode(Mode.FORCE);
			return;
		}

		context.applyModeFromEsh();
	}

	@Override
	public void trackChargedEnergy(int newlyChargedEnergyInWh, ScheduleEditor scheduleEditor) {
		this.alreadyChargedWh += newlyChargedEnergyInWh;
		if (this.alreadyChargedWh >= this.totalWhToCharge) {
			scheduleEditor.markEventAsCompleted();
		}
	}

	private int calculateTheoreticalChargableWhUntilEnd(EvseUserEventManager.RunContext context) {
		final var remainingTime = Duration.between(this.clock.instant(), this.end);
		if (remainingTime.isNegative()) {
			return 0;
		}

		final var ability = context.getApplySetPointForAllPhases();
		final var whPerMinute = ability.toPower(ability.max()) / 60.0;
		return (int) Math.round(remainingTime.toMinutes() * whPerMinute);
	}

	@Override
	public void buildEshDetails(EvseUserEventManager.EshContext context) {
		context.addModesToOptimizer();
	}

	@Override
	public void evaluateWholeEshRun(Fitness.Builder fitness) {
		fitness.addCustomConstraint(EVSE_MISSING_CHARGE_WH, Math.max(0, this.totalWhToCharge - this.alreadyChargedWh));
	}

	@Override
	public void applyStateFromExistingEvent(ScheduledUserEvent existingEvent) {
		var existing = (EvseSmartUserEvent) existingEvent;
		this.alreadyChargedWh = existing.getAlreadyChargedWh();
	}

	@Override
	public OneTasksEvseApiPayload createOneTasksEvseApiPayload() {
		return new OneTasksEvseApiPayload.Smart(this.totalWhToCharge, this.alreadyChargedWh,
				this.end.atZone(this.clock.getZone()));
	}

	public record Key(UUID storedEventId, LocalDate endDate) implements ScheduledUserEvent.Key {
	}

}
