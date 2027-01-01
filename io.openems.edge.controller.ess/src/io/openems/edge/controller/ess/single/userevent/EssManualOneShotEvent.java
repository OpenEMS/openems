package io.openems.edge.controller.ess.single.userevent;

import java.util.UUID;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;

public class EssManualOneShotEvent extends EssUserEvent {

	public record Key(UUID storedEventId) implements ScheduledUserEvent.Key {
	}

	private final Key key;
	private final EssManualOneShotPayload payload;

	public EssManualOneShotEvent(UUID storedEventId, EssManualOneShotPayload payload) {
		this.key = new Key(storedEventId);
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
		if (this.isTargetSocReached(context.getSoc()) || !this.isGridInteractionAllowed(context)) {
			scheduleEditor.markEventAsCompleted();
			return;
		}
		context.setAction(this.payload.direction().forceMode, this.payload.power());
	}

	private boolean isTargetSocReached(Integer soc) {
		if (soc == null) {
			return false;
		}
		return switch (this.payload.direction()) {
		case CHARGE -> soc >= this.payload.targetSoc();
		case DISCHARGE -> soc <= this.payload.targetSoc();
		};
	}

	private boolean isGridInteractionAllowed(EssUserEventRunContext context) {
		return switch (this.payload.direction()) {
		case CHARGE -> context.isChargeFromGridAllowed();
		case DISCHARGE -> context.isDischargeToGridAllowed();
		};
	}
}
