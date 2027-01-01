package io.openems.common.jsonrpc.type;

import java.time.Instant;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.utils.JsonUtils;

/**
 * Limits the feed into the grid. This command MUST be valid only for 5 minutes
 * and then the plant MUST return to normal operation (100% feed-in).
 *
 * @param remainingFeed    the percentage [%] value the plant is limited to (0 -
 *                         no feed-in, 100 - full feed-in)
 * @param remainingFeedDno the percentage [%] value the plant is limited by the
 *                         network provider to (0 - no feed-in, 100 - full
 *                         feed-in)
 * @param timestamp        the timestamp when the limitation started
 */
public record LuoxFeedLimitation(int remainingFeed, Integer remainingFeedDno, Instant timestamp) {

	/**
	 * Returns a {@link JsonSerializer} for a {@link LuoxFeedLimitation}.
	 *
	 * @return the created {@link JsonSerializer}
	 */
	public static JsonSerializer<LuoxFeedLimitation> serializer() {
		return JsonSerializerUtil.jsonObjectSerializer(LuoxFeedLimitation.class, json -> new LuoxFeedLimitation(//
				json.getInt("remainingFeed"), //
				json.getOptionalInt("remainingFeedDno").orElse(null), //
				json.getInstant("timestamp") //
		), obj -> JsonUtils.buildJsonObject() //
				.addProperty("remainingFeed", obj.remainingFeed()) //
				.addPropertyIfNotNull("remainingFeedDno", obj.remainingFeedDno()) //
				.addProperty("timestamp", obj.timestamp()) //
				.build());
	}

}
