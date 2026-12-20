package io.openems.edge.controller.ess.single.userevent;

import java.time.Clock;

import io.openems.edge.common.userevent.context.UserEventScheduleContext;

public record EssUserEventScheduleContext(Clock clock) implements UserEventScheduleContext {
}
