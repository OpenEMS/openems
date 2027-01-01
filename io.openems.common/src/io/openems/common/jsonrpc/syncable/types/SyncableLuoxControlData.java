package io.openems.common.jsonrpc.syncable.types;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;

import com.google.gson.JsonNull;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.PolymorphicSerializer;
import io.openems.common.utils.JsonUtils;

public sealed interface SyncableLuoxControlData {

	/**
	 * Returns a {@link JsonSerializer} for a {@link SyncableLuoxControlData}.
	 *
	 * @return the created {@link JsonSerializer}
	 */
	static JsonSerializer<SyncableLuoxControlData> serializer() {
		final var polymorphicSerializer = PolymorphicSerializer.<SyncableLuoxControlData>create() //
				.add(NoContractMapping.class, NoContractMapping.serializer(), NoContractMapping.TYPE) //
				.add(ContractMappingSet.class, ContractMappingSet.serializer(), ContractMappingSet.TYPE) //
				.add(ContractMappingGone.class, ContractMappingGone.serializer(), ContractMappingGone.TYPE) //
				.build();
		return jsonObjectSerializer(SyncableLuoxControlData.class, json -> {
			return json.getJsonElementPath("data") //
					.polymorphic(polymorphicSerializer, t -> t.getAsJsonObjectPath().getStringPath("type"));
		}, obj -> {
			if (obj == null) {
				return JsonNull.INSTANCE;
			}
			return JsonUtils.buildJsonObject() //
					.add("data", polymorphicSerializer.serialize(obj)) //
					.build();
		});
	}

	record NoContractMapping() implements SyncableLuoxControlData {

		public static final String TYPE = "noContractMapping";

		/**
		 * Returns a {@link JsonSerializer} for a {@link NoContractMapping}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<NoContractMapping> serializer() {
			return jsonObjectSerializer(NoContractMapping.class, //
					_ -> new NoContractMapping(), //
					_ -> buildJsonObject() //
							.addProperty("type", TYPE) //
							.build());
		}

	}

	record ContractMappingSet() implements SyncableLuoxControlData {

		public static final String TYPE = "contractMappingSet";

		/**
		 * Returns a {@link JsonSerializer} for a {@link ContractMappingSet}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<ContractMappingSet> serializer() {
			return jsonObjectSerializer(ContractMappingSet.class, //
					_ -> new ContractMappingSet(), //
					_ -> buildJsonObject() //
							.addProperty("type", TYPE) //
							.build());
		}

	}

	record ContractMappingGone() implements SyncableLuoxControlData {

		public static final String TYPE = "contractMappingGone";

		/**
		 * Returns a {@link JsonSerializer} for a {@link ContractMappingSet}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<ContractMappingGone> serializer() {
			return jsonObjectSerializer(ContractMappingGone.class, //
					_ -> new ContractMappingGone(), //
					_ -> buildJsonObject() //
							.addProperty("type", TYPE) //
							.build());
		}

	}

}
