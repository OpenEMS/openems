package io.openems.edge.controller.ess.single.userevent;

import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

public class EssManualOneShotEventDef implements UserEventDefinition<EssUserEvent, EssUserEventScheduleContext> {

	public static final int PRIORITY = 100;
	static final Duration DEFAULT_DURATION = Duration.ofHours(24);

	private final Logger log = LoggerFactory.getLogger(EssManualOneShotEventDef.class);

	@Override
	public String getKey() {
		return EssManualOneShotPayload.KEY;
	}

	@Override
	public void schedule(StoredUserEvent stored, ScheduleBuilder<EssUserEvent, EssUserEventScheduleContext> builder,
			EssUserEventScheduleContext scheduleContext) {
		final EssManualOneShotPayload payload;
		try {
			payload = stored.decodePayload(EssManualOneShotPayload.serializer());
		} catch (Exception e) {
			this.log.warn("Failed to decode ManualOneShot payload for task [{}]: {}", stored.getTask().uid(),
					e.getMessage());
			return;
		}

		final var clock = scheduleContext.clock();
		final var task = stored.getTask();
		final LocalDateTime start = task.start() != null //
				? task.start() //
				: LocalDateTime.now(clock);
		final Duration duration = task.duration() != null && !task.duration().isZero() && !task.duration().isNegative() //
				? task.duration() //
				: DEFAULT_DURATION;
		final LocalDateTime end = start.plus(duration);

		builder.scheduleOneTimeEvent(start, end, ScheduleBuilder.EventFactory.of(this, PRIORITY, //
				_ -> new EssManualOneShotEvent(task.uid(), payload)));
	}
}
