package io.openems.edge.timeofusetariff.api;

import static io.openems.common.utils.JsonUtils.getAsJsonArray;
import static io.openems.common.utils.JsonUtils.getAsString;
import static io.openems.common.utils.JsonUtils.parseToJsonObject;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;

/**
 * German DSOs with §14a EnWG Module 3 grid fees, in addition to the predefined
 * {@link GermanDSO}s.
 *
 * <p>
 * The data is generated from the Par14a-Database (the78mole), CC BY 4.0, see
 * {@code GermanDsoCatalogGenerator}. Prices are gross (incl. 19 % VAT). Each
 * operator holds a schedule in the format of a custom tariff table, see
 * {@link AncillaryCosts#parseSchedule(Clock, JsonArray)}.
 */
public final class GermanDsoCatalog {

	public record Entry(String id, String name) {
	}

	private static final String RESOURCE = "german-dso-catalog.json";

	private static final ImmutableMap<String, Entry> ENTRIES = readEntries();

	// Keeps only the requested schedules in memory, not the whole catalog
	private static final Map<String, JsonArray> SCHEDULES = new ConcurrentHashMap<>();

	private GermanDsoCatalog() {
	}

	/**
	 * Gets all operators of the catalog by their id, sorted by name.
	 *
	 * @return the {@link Entry Entries}
	 */
	public static ImmutableMap<String, Entry> getEntries() {
		return ENTRIES;
	}

	/**
	 * Gets the tariff schedule of an operator.
	 *
	 * @param id the id of the operator, e.g. "VNB_123"
	 * @return the schedule; empty if the id is not part of the catalog
	 */
	public static Optional<JsonArray> getSchedule(String id) {
		if (id == null || !ENTRIES.containsKey(id)) {
			return Optional.empty();
		}
		return Optional.of(SCHEDULES.computeIfAbsent(id, GermanDsoCatalog::readSchedule));
	}

	private static ImmutableMap<String, Entry> readEntries() {
		try {
			final var result = ImmutableMap.<String, Entry>builder();
			for (var dso : readDsos()) {
				final var id = getAsString(dso, "id");
				result.put(id, new Entry(id, getAsString(dso, "name")));
			}
			return result.build();
		} catch (OpenemsNamedException e) {
			throw new IllegalStateException("Invalid " + RESOURCE, e);
		}
	}

	private static JsonArray readSchedule(String id) {
		try {
			for (var dso : readDsos()) {
				if (id.equals(getAsString(dso, "id"))) {
					return getAsJsonArray(dso, "schedule");
				}
			}
			throw new IllegalStateException("Missing schedule of [" + id + "] in " + RESOURCE);
		} catch (OpenemsNamedException e) {
			throw new IllegalStateException("Invalid " + RESOURCE, e);
		}
	}

	private static JsonArray readDsos() throws OpenemsNamedException {
		try (var stream = GermanDsoCatalog.class.getResourceAsStream(RESOURCE)) {
			if (stream == null) {
				throw new IllegalStateException("Missing " + RESOURCE);
			}
			return getAsJsonArray(parseToJsonObject(new String(stream.readAllBytes(), UTF_8)), "dsos");
		} catch (IOException e) {
			throw new IllegalStateException("Unable to read " + RESOURCE, e);
		}
	}
}
