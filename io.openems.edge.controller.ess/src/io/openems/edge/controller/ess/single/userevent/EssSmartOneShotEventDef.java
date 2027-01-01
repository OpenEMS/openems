package io.openems.edge.controller.ess.single.userevent;

import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

public class EssSmartOneShotEventDef implements UserEventDefinition<EssUserEvent, EssUserEventScheduleContext> {

	public static final int PRIORITY = 50;

	private final Logger log = LoggerFactory.getLogger(EssSmartOneShotEventDef.class);

	@Override
	public String getKey() {
		return EssSmartOneShotPayload.KEY;
	}

	@Override
	public void schedule(StoredUserEvent stored, ScheduleBuilder<EssUserEvent, EssUserEventScheduleContext> builder,
			EssUserEventScheduleContext scheduleContext) {
		final EssSmartOneShotPayload payload;
		try {
			payload = stored.decodePayload(EssSmartOneShotPayload.serializer());
		} catch (Exception e) {
			this.log.warn("Failed to decode SmartOneShot payload for task [{}]: {}", stored.getTask().uid(),
					e.getMessage());
			return;
		}

		final var clock = scheduleContext.clock();
		final var task = stored.getTask();
		final LocalDateTime start = task.start() != null //
				? task.start() //
				: LocalDateTime.now(clock);
		final Duration duration = task.duration();
		if (duration == null || duration.isZero() || duration.isNegative()) {
			this.log.warn("Skipping SmartOneShot task [{}]: positive duration is required", task.uid());
			return;
		}
		final LocalDateTime end = start.plus(duration);

		builder.scheduleOneTimeEvent(start, end, ScheduleBuilder.EventFactory.of(this, PRIORITY,
				_ -> new EssSmartOneShotEvent(task.uid(), end, payload)));
	}
}
