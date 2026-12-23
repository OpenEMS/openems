package io.openems.edge.controller.evse.single.api;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonSerializer;

import java.time.ZonedDateTime;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.jsonrpc.serialization.PolymorphicSerializer;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.userevent.EvseManualUserEventDef;
import io.openems.edge.controller.evse.userevent.EvseSmartUserEventDef;

public interface OneTasksEvseApiPayload {

	public record Manual(Mode mode) implements OneTasksEvseApiPayload {

		public static JsonSerializer<Manual> serializer() {
			return JsonSerializerUtil.jsonObjectSerializer(//
					json -> new Manual(json.getEnum("mode", Mode.class)), //
					obj -> JsonUtils.buildJsonObject() //
							.addProperty("class", EvseManualUserEventDef.KEY) //
							.addProperty("mode", obj.mode) //
							.build());
		}
	}

	public record Smart(int totalWhToCharge, int alreadyChargedWh, ZonedDateTime end)
			implements OneTasksEvseApiPayload {

		public static JsonSerializer<Smart> serializer() {
			return JsonSerializerUtil.jsonObjectSerializer(//
					json -> new Smart(//
							json.getInt("totalWhToCharge"), //
							json.getInt("alreadyChargedWh"), //
							json.getZonedDateTime("end")), //
					obj -> JsonUtils.buildJsonObject() //
							.addProperty("class", EvseSmartUserEventDef.KEY) //
							.addProperty("totalWhToCharge", obj.totalWhToCharge) //
							.addProperty("alreadyChargedWh", obj.alreadyChargedWh) //
							.addProperty("end", obj.end) //
							.build());
		}
	}

	public static JsonSerializer<OneTasksEvseApiPayload> serializer() {
		final var polymorphicSerializer = PolymorphicSerializer.<OneTasksEvseApiPayload>create() //
				.add(Manual.class, Manual.serializer(), Manual.class.getSimpleName()) //
				.add(Smart.class, Smart.serializer(), Smart.class.getSimpleName()) //
				.build();

		return jsonSerializer(OneTasksEvseApiPayload.class, json -> {
			return json.polymorphic(polymorphicSerializer, t -> t.getAsJsonObjectPath().getStringPath("class"));
		}, obj -> {
			return polymorphicSerializer.serialize(obj);
		});
	}

}
