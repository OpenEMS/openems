package io.openems.edge.controller.evse.userevent;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.GathererUtils.filterIsInstance;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.Objects;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.UserEventPayload;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.EshContext;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.RunContext;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.ScheduleContext;

public class EvseSmartUserEventDef implements
		UserEventDefinition<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext, EvseUserEventManager.ScheduleContext> {

	public static final String KEY = "Smart";

	public record Payload(int whToCharge) implements UserEventPayload<Payload> {

		public static JsonSerializer<Payload> serializer() {
			return jsonObjectSerializer(json -> {
				return new Payload(json.getInt("whToCharge"));
			}, obj -> {
				return buildJsonObject() //
						.addProperty("whToCharge", obj.whToCharge()) //
						.build();
			});
		}
	}

	private boolean shouldApplySmartEvent(ZonedDateTime endDate, Clock clock) {
		var allowedUntil = LocalDate.now(clock).plusDays(2).atStartOfDay(clock.getZone());
		return endDate.isBefore(allowedUntil);
	}

	@Override
	public String getKey() {
		return KEY;
	}

	@Override
	public void schedule(StoredUserEvent stored, ScheduleBuilder<RunContext, EshContext, ScheduleContext> builder,
			EvseUserEventManager.ScheduleContext scheduleContext) {
		final var clock = scheduleContext.clock();
		final var nextEndTime = stored.getTask().recurrenceRules().stream() //
				.map(r -> r.getNextOccurrence(clock, stored.getTask().start(), ZonedDateTime.now(clock))) //
				.filter(Objects::nonNull) //
				.min(ZonedDateTime::compareTo) //
				.orElse(null);

		if (nextEndTime == null || !this.shouldApplySmartEvent(nextEndTime, clock)) {
			return;
		}
		if (hadChargeSessionAlreadyCompletedThisSmartEvent(scheduleContext.evseState().chargeSession(), stored)) {
			return;
		}

		final var start = LocalDateTime.now(clock);
		final var whToCharge = stored.decodePayload(Payload.serializer()).whToCharge();

		builder.scheduleOneTimeEvent(start, nextEndTime.toLocalDateTime(),
				ScheduleBuilder.EventFactory.of(this, 1,
						data -> new EvseSmartUserEvent(whToCharge, data.end().toInstant(), clock,
								new EvseSmartUserEvent.Key(stored.getTask().uid(), data.end().toLocalDate()))));
	}

	private static boolean hadChargeSessionAlreadyCompletedThisSmartEvent(ChargeSession chargeSession,
			StoredUserEvent stored) {
		return chargeSession.getCompletedUserEvents().stream() //
				.gather(filterIsInstance(ScheduledUserEvent.Key.class)) //
				.anyMatch(e -> e.storedEventId().equals(stored.getTask().uid()));
	}
}
