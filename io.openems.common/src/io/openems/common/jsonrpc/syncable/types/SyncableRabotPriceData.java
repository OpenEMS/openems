package io.openems.common.jsonrpc.syncable.types;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.types.OptionsEnum;

/**
 * Raw price data pushed by the Backend to an Edge: zone day-ahead prices (net,
 * Cent/kWh) plus the contract-specific cost components (gross, Cent/kWh). The
 * Edge calculates the final price itself, so individual components can be
 * displayed later.
 */
public record SyncableRabotPriceData(//
		Instant from, //
		Instant to, //
		List<PriceSlot> zonePrices, //
		Map<String, Double> costComponents, //
		PriceSource source //
) {

	public enum PriceSource implements OptionsEnum {
		//
		UNDEFINED(-1, "Undefined"), //
		CONTRACT(0, "Contract price"), //
		ZONE(1, "Zone price fallback"), //
		;

		private final int value;
		private final String name;

		PriceSource(int value, String name) {
			this.value = value;
			this.name = name;
		}

		@Override
		public int getValue() {
			return this.value;
		}

		@Override
		public String getName() {
			return this.name;
		}

		@Override
		public OptionsEnum getUndefined() {
			return PriceSource.UNDEFINED;
		}
	}

	/**
	 * One 15-minute zone price slot (net, Cent/kWh).
	 */
	public record PriceSlot(Instant at, double netCtPerKwh) {

		/**
		 * Returns a {@link JsonSerializer} for a {@link PriceSlot}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<PriceSlot> serializer() {
			return jsonObjectSerializer(PriceSlot.class, json -> {
				return new PriceSlot(//
						json.getInstant("at"), //
						json.getDouble("netCtPerKwh") //
				);
			}, obj -> {
				return buildJsonObject() //
						.addProperty("at", obj.at().toString()) //
						.addProperty("netCtPerKwh", obj.netCtPerKwh()) //
						.build();
			});
		}
	}

	private static Map<String, Double> parseComponents(JsonObject obj) {
		var map = new LinkedHashMap<String, Double>();
		for (var entry : obj.entrySet()) {
			map.put(entry.getKey(), entry.getValue().getAsDouble());
		}
		return map;
	}

	/**
	 * Returns a {@link JsonSerializer} for a {@link SyncableRabotPriceData}.
	 *
	 * @return the created {@link JsonSerializer}
	 */
	public static JsonSerializer<SyncableRabotPriceData> serializer() {
		return jsonObjectSerializer(SyncableRabotPriceData.class, json -> {
			return new SyncableRabotPriceData(//
					json.getInstant("from"), //
					json.getInstant("to"), //
					json.getList("zonePrices", PriceSlot.serializer()), //
					parseComponents(json.getJsonObject("costComponents")), //
					json.getEnum("source", PriceSource.class) //
			);
		}, obj -> {
			var components = new JsonObject();
			obj.costComponents().forEach((key, value) -> components.addProperty(key, value));
			return buildJsonObject() //
					.addProperty("from", obj.from().toString()) //
					.addProperty("to", obj.to().toString()) //
					.add("zonePrices", PriceSlot.serializer().toListSerializer().serialize(obj.zonePrices())) //
					.add("costComponents", components) //
					.addProperty("source", obj.source().name()) //
					.build();
		});
	}

	/**
	 * Sum of all cost components (gross, Cent/kWh).
	 */
	public double variableFeesGross() {
		return this.costComponents().values().stream().mapToDouble(Double::doubleValue).sum();
	}

	/**
	 * Zone-price fallback payload without cost components.
	 */
	public static SyncableRabotPriceData zoneOnly(Instant from, Instant to, List<PriceSlot> zonePrices) {
		return new SyncableRabotPriceData(from, to, zonePrices, Map.of(), PriceSource.ZONE);
	}

	/**
	 * Contract payload with the customer's cost components.
	 */
	public static SyncableRabotPriceData contract(Instant from, Instant to, List<PriceSlot> zonePrices,
			Map<String, Double> costComponents) {
		return new SyncableRabotPriceData(from, to, zonePrices, costComponents, PriceSource.CONTRACT);
	}
}
