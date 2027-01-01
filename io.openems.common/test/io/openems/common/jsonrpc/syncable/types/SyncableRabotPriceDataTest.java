package io.openems.common.jsonrpc.syncable.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.openems.common.jsonrpc.serialization.JsonParseException;
import io.openems.common.jsonrpc.syncable.SyncableEntry;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData.PriceSlot;
import io.openems.common.utils.JsonUtils;

class SyncableRabotPriceDataTest {

	private static final Instant FROM = Instant.parse("2026-11-17T00:00:00Z");
	private static final Instant TO = Instant.parse("2026-11-19T00:00:00Z");

	@Test
	void testContractRoundTrip() {
		final var data = SyncableRabotPriceData.contract(FROM, TO, //
				List.of(new PriceSlot(FROM, 15.9630), new PriceSlot(FROM.plusSeconds(900), 16.5)), //
				Map.of("variableGridFee", 11.8643, "concessionFee", 2.8441, "variableServiceFee", 1.7850));
		final var serializer = SyncableRabotPriceData.serializer();
		final var serialized = serializer.serialize(data);
		assertEquals(data, serializer.deserialize(serialized));
	}

	@Test
	void testZoneOnlyRoundTrip() {
		final var data = SyncableRabotPriceData.zoneOnly(FROM, TO, List.of(new PriceSlot(FROM, 20.6330)));
		final var serializer = SyncableRabotPriceData.serializer();
		final var serialized = serializer.serialize(data);
		assertEquals(data, serializer.deserialize(serialized));
	}

	@Test
	void testSyncableEntryRoundTrip() {
		// wire format used by syncable/onchange notifications and the subscribe
		// response
		final var key = new SyncableKey.RabotPrices();
		final var entry = new SyncableEntry<>(key, SyncableRabotPriceData.contract(FROM, TO, //
				List.of(new PriceSlot(FROM, 15.9630)), //
				Map.of("variableGridFee", 11.8643)), Instant.now());
		final var serialized = SyncableEntry.serializer().serialize(entry);
		assertEquals(entry, SyncableEntry.serializer().deserialize(serialized));
	}

	@Test
	void testEmptyZonePricesRoundTrip() {
		final var data = SyncableRabotPriceData.zoneOnly(FROM, TO, List.of());
		final var serializer = SyncableRabotPriceData.serializer();
		final var serialized = serializer.serialize(data);
		assertEquals(data, serializer.deserialize(serialized));
	}

	@Test
	void testMissingCostComponentsFailsDeserialization() {
		// both collections are required members of the wire format; a payload without
		// them must fail instead of producing a null-collection record
		final var serializer = SyncableRabotPriceData.serializer();
		final var json = JsonUtils.buildJsonObject() //
				.addProperty("from", FROM.toString()) //
				.addProperty("to", TO.toString()) //
				.add("zonePrices", JsonUtils.buildJsonArray().build()) //
				.addProperty("source", "ZONE") //
				.build();
		assertThrows(JsonParseException.class, () -> serializer.deserialize(json));
	}
}
