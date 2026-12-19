package io.openems.edge.controller.ess.single.userevent;

import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.List;

import io.openems.common.utils.DateUtils;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.manager.UserEventManager;

public class EssUserEventManager extends UserEventManager<EssUserEvent, EssUserEventScheduleContext> {

	private static final Duration SCHEDULE_HORIZON = Duration.ofHours(48);

	public EssUserEventManager(Clock clock) {
		super(clock, List.of(new EssManualOneShotEventDef(), new EssSmartOneShotEventDef()));
	}

	@Override
	protected EssUserEventScheduleContext buildScheduleContext() {
		return new EssUserEventScheduleContext(this.clock);
	}

	@Override
	protected TimeSpan buildTimeSpan() {
		final var start = DateUtils.roundDownToQuarter(ZonedDateTime.now(this.clock)).toInstant();
		return TimeSpan.between(start, start.plus(SCHEDULE_HORIZON));
	}
}
