package io.openems.edge.controller.evse.userevent;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.UserEventDefinition;
import io.openems.edge.common.userevent.UserEventPayload;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.EshContext;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.RunContext;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager.ScheduleContext;

public class EvseManualUserEventDef implements
		UserEventDefinition<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext, EvseUserEventManager.ScheduleContext> {

	public static final String KEY = "Manual";

	public record Payload(Mode mode) implements UserEventPayload<Payload> {

		public static JsonSerializer<Payload> serializer() {
			return jsonObjectSerializer(json -> {
				return new Payload(json.getEnum("mode", Mode.class));
			}, obj -> {
				return buildJsonObject() //
						.addProperty("mode", obj.mode()) //
						.build();
			});
		}
	}

	@Override
	public String getKey() {
		return KEY;
	}

	@Override
	public void schedule(StoredUserEvent stored, ScheduleBuilder<RunContext, EshContext, ScheduleContext> builder,
			EvseUserEventManager.ScheduleContext scheduleContext) {
		final var start = stored.getTask().start().toLocalTime();
		final var end = stored.getTask().start().plus(stored.getTask().duration()).toLocalTime();
		final var recurrenceRules = stored.getTask().recurrenceRules().toArray(JSCalendar.RecurrenceRule[]::new);
		final var mode = stored.decodePayload(Payload.serializer()).mode();

		builder.scheduleRepeatingEvent(start, end, recurrenceRules,
				ScheduleBuilder.EventFactory.of(this, 2, data -> new EvseManualUserEvent(mode,
						new EvseManualUserEvent.Key(stored.getTask().uid(), data.end()))));
	}

}
