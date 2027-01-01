package io.openems.edge.controller.evse.userevent;

import java.time.ZonedDateTime;
import java.util.UUID;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.energy.api.handler.Fitness;

public class EvseManualUserEvent extends EvseUserEvent {

	private final Mode mode;
	private final Key key;

	public EvseManualUserEvent(Mode mode, Key key) {
		this.mode = mode;
		this.key = key;
	}

	public Mode getMode() {
		return this.mode;
	}

	@Override
	public ScheduledUserEvent.Key getKey() {
		return this.key;
	}

	@Override
	public boolean isExecutionPossible(EvseUserEventManager.RunContext runContext) {
		return runContext.isEvConnected();
	}

	@Override
	public void run(EvseUserEventManager.RunContext context, ScheduleEditor scheduleEditor) {
		context.applyMode(this.mode);
	}

	@Override
	public void buildEshDetails(EvseUserEventManager.EshContext context) {
		// Empty
	}

	@Override
	public void evaluateWholeEshRun(Fitness.Builder fitness) {
		// Empty
	}

	@Override
	public OneTasksEvseApiPayload createOneTasksEvseApiPayload() {
		return new OneTasksEvseApiPayload.Manual(this.mode);
	}

	public record Key(UUID storedEventId, ZonedDateTime end) implements ScheduledUserEvent.Key {
	}
}
