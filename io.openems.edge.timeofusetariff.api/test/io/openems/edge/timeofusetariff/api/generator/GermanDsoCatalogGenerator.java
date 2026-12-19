package io.openems.edge.timeofusetariff.api.generator;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Comparator.comparing;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.openems.common.utils.JsonUtils;
import io.openems.edge.timeofusetariff.api.GermanDSO;
import io.openems.edge.timeofusetariff.api.GermanDsoCatalog;

/**
 * This tool converts the CSV files of the Par14a-Database
 * (https://github.com/the78mole/Par14a-Database, CC BY 4.0) to the
 * {@code german-dso-catalog.json} of the {@link GermanDsoCatalog}.
 *
 * <p>
 * The database holds net prices; the catalog holds gross prices (incl. 19 %
 * VAT), like {@link GermanDSO}. Each operator is written in the format of a
 * custom tariff table. Only LOW and HIGH windows are listed; the gaps are
 * filled with the STANDARD tariff.
 *
 * <p>
 * Operators are left out if they are predefined in {@link GermanDSO}, have no
 * valid Module 3 data for the newest year, or restrict Module 3 to certain
 * weekdays, which a tariff table cannot express.
 */
public class GermanDsoCatalogGenerator {

	private static final Logger log = LoggerFactory.getLogger(GermanDsoCatalogGenerator.class);

	private static final Path OUT_FILE = Path.of("src/io/openems/edge/timeofusetariff/api/german-dso-catalog.json");

	private static final String ID_PREFIX = "VNB_";

	private static final BigDecimal VAT_FACTOR = new BigDecimal("1.19");

	private static final ImmutableMap<GermanDSO, String> PREDEFINED_VNB_IDS = ImmutableMap.<GermanDSO, String>builder() //
			.put(GermanDSO.BAYERNWERK, "1068") //
			.put(GermanDSO.NETZE_BW, "7214") //
			.put(GermanDSO.EWE_NETZ, "496") //
			.put(GermanDSO.MIT_NETZ, "1081") //
			.put(GermanDSO.SH_NETZ, "535") //
			.put(GermanDSO.WEST_NETZ, "7332") //
			.put(GermanDSO.E_DIS, "1000") //
			.put(GermanDSO.AVACON, "7137") //
			.put(GermanDSO.LEW, "27") //
			.put(GermanDSO.TE_NETZE, "730") //
			.put(GermanDSO.NETZE_ODR, "1010") //
			.build();

	private static final Pattern WEEKDAY_RESTRICTION = Pattern
			.compile("Mo\\.? bis Fr|werktags|Werktage?\\b|Wochenende|Feiertag", Pattern.CASE_INSENSITIVE);

	private static final int MINUTES_PER_DAY = 24 * 60;

	private record TimeWindow(String from, String to) {

		private boolean overlaps(TimeWindow other) {
			return toMinutes(this.from, false) < toMinutes(other.to, true)
					&& toMinutes(other.from, false) < toMinutes(this.to, true);
		}

		private static int toMinutes(String time, boolean isEnd) {
			final var minutes = Integer.parseInt(time.substring(0, 2)) * 60 + Integer.parseInt(time.substring(3, 5));
			return isEnd && minutes == 0 ? MINUTES_PER_DAY : minutes;
		}
	}

	private record QuarterWindows(List<TimeWindow> high, List<TimeWindow> low) {

		private boolean hasOverlap() {
			return this.high.stream().anyMatch(h -> this.low.stream().anyMatch(h::overlaps));
		}
	}

	private record YearData(Map<String, Map<String, String>> pricesByVnbId,
			Map<String, Map<Integer, QuarterWindows>> windowsByVnbId) {
	}

	private record Dso(String vnbId, String name, JsonArray schedule) {
	}

	/**
	 * Run this method to start the code generator. The working directory has to be
	 * the bundle directory, which is the default when started from Eclipse.
	 *
	 * @param args the path of a Par14a-Database checkout, followed by the years to
	 *             include, e.g. {@code ../Par14a-Database 2026 2027}. The newest
	 *             year is required for every operator.
	 * @throws Exception on error
	 */
	public static void main(String[] args) throws Exception {
		if (args.length < 2) {
			log.error("Usage: GermanDsoCatalogGenerator <path to Par14a-Database> <year> [<year> ...]");
			return;
		}
		final var database = Path.of(args[0]);
		final var years = Arrays.stream(args, 1, args.length) //
				.map(Integer::parseInt) //
				.sorted() //
				.toList();

		final var dsos = generateDsos(database.resolve("data"), years);
		writeCatalog(dsos, readCommit(database));
		log.info("Wrote " + dsos.size() + " operators to " + OUT_FILE.toAbsolutePath());
	}

	private static List<Dso> generateDsos(Path dataDir, List<Integer> years) throws IOException {
		final var operators = readCsvById(dataDir.resolve("vnb.csv"));
		final var yearData = new LinkedHashMap<Integer, YearData>();
		for (var year : years) {
			yearData.put(year, readYear(dataDir.resolve(String.valueOf(year))));
		}

		final var dsos = new ArrayList<Dso>();
		for (var vnbId : operators.keySet()) {
			if (PREDEFINED_VNB_IDS.containsValue(vnbId)) {
				continue;
			}
			final var name = operators.get(vnbId).get("name");
			buildSchedule(vnbId, yearData, years.getLast()) //
					.ifPresent(schedule -> dsos.add(new Dso(vnbId, name, schedule)));
		}
		return disambiguateAndSort(dsos, operators);
	}

	private static Optional<JsonArray> buildSchedule(String vnbId, Map<Integer, YearData> yearData, int newestYear) {
		final var schedule = new JsonArray();
		for (var entry : yearData.entrySet()) {
			final var year = entry.getKey();
			final var price = entry.getValue().pricesByVnbId().get(vnbId);
			final var windows = entry.getValue().windowsByVnbId().getOrDefault(vnbId, Map.of());
			final var invalidReason = price == null //
					? Optional.of("no data") //
					: findInvalidReason(price, windows);
			if (invalidReason.isEmpty()) {
				schedule.add(buildYear(year, price, windows));
			} else if (year == newestYear) {
				log.info("Skipped VNB " + vnbId + ", " + year + ": " + invalidReason.get());
				return Optional.empty();
			}
		}
		return Optional.of(schedule);
	}

	private static Optional<String> findInvalidReason(Map<String, String> price, Map<Integer, QuarterWindows> windows) {
		final var activeQuarters = parseActiveQuarters(price.get("m3_quartale_aktiv"));
		return findInvalidPrices(price, activeQuarters) //
				.or(() -> findInvalidTimeWindows(price, activeQuarters, windows));
	}

	private static Optional<String> findInvalidPrices(Map<String, String> price, List<Integer> activeQuarters) {
		final var high = parseDecimal(price.get("m3_ht_ct_kwh"));
		final var standard = parseDecimal(price.get("m3_st_ct_kwh"));
		final var low = parseDecimal(price.get("m3_nt_ct_kwh"));
		if (high.isEmpty() || standard.isEmpty() || low.isEmpty()) {
			return Optional.of("missing Module 3 prices");
		}
		if (low.get().compareTo(standard.get()) >= 0 || standard.get().compareTo(high.get()) >= 0) {
			return Optional.of("prices not ordered low < standard < high");
		}
		// Outside of the active quarters the tariff table applies the standard price
		final var regularPrice = parseDecimal(price.get("std_arbeitspreis_ct_kwh"));
		if (activeQuarters.size() < 4 && regularPrice.isPresent() //
				&& regularPrice.get().compareTo(standard.get()) != 0) {
			return Optional.of("regular price differs from Module 3 standard price");
		}
		return Optional.empty();
	}

	private static Optional<String> findInvalidTimeWindows(Map<String, String> price, List<Integer> activeQuarters,
			Map<Integer, QuarterWindows> windows) {
		if (activeQuarters.isEmpty()) {
			return Optional.of("no active quarters");
		}
		if (WEEKDAY_RESTRICTION.matcher(price.get("hinweise")).find()) {
			return Optional.of("weekday restriction: " + price.get("hinweise"));
		}
		if (!activeQuarters.equals(windows.keySet().stream().sorted().toList())) {
			return Optional.of("time windows do not match active quarters");
		}
		return windows.entrySet().stream() //
				.filter(quarter -> quarter.getValue().hasOverlap()) //
				.map(quarter -> "HIGH and LOW windows overlap in Q" + quarter.getKey()) //
				.findFirst();
	}

	private static JsonObject buildYear(int year, Map<String, String> price, Map<Integer, QuarterWindows> windows) {
		final var quarters = JsonUtils.buildJsonArray();
		for (var quarter = 1; quarter <= 4; quarter++) {
			quarters.add(JsonUtils.buildJsonObject() //
					.addProperty("quarter", quarter) //
					.add("dailySchedule", buildDailySchedule(windows.get(quarter))) //
					.build());
		}
		return JsonUtils.buildJsonObject() //
				.addProperty("year", year) //
				.add("tariffs", JsonUtils.buildJsonObject() //
						.addProperty("low", toGross(price.get("m3_nt_ct_kwh"))) //
						.addProperty("standard", toGross(price.get("m3_st_ct_kwh"))) //
						.addProperty("high", toGross(price.get("m3_ht_ct_kwh"))) //
						.build()) //
				.add("quarters", quarters.build()) //
				.build();
	}

	private static JsonArray buildDailySchedule(QuarterWindows windows) {
		final var entries = new ArrayList<JsonObject>();
		if (windows != null) {
			windows.high().forEach(w -> entries.add(buildDailyScheduleEntry("HIGH", w)));
			windows.low().forEach(w -> entries.add(buildDailyScheduleEntry("LOW", w)));
		}
		entries.sort(comparing(e -> e.get("from").getAsString()));
		return entries.stream().collect(JsonUtils.toJsonArray());
	}

	private static JsonObject buildDailyScheduleEntry(String tariff, TimeWindow window) {
		return JsonUtils.buildJsonObject() //
				.addProperty("tariff", tariff) //
				.addProperty("from", window.from()) //
				.addProperty("to", window.to()) //
				.build();
	}

	private static List<Dso> disambiguateAndSort(List<Dso> dsos, Map<String, Map<String, String>> operators) {
		final var nameCounts = new HashMap<String, Integer>();
		dsos.forEach(dso -> nameCounts.merge(dso.name(), 1, Integer::sum));

		final var result = new ArrayList<Dso>();
		for (var dso : dsos) {
			final var name = nameCounts.get(dso.name()) > 1 //
					? dso.name() + " (" + operators.get(dso.vnbId()).get("ort") + ")" //
					: dso.name();
			result.add(new Dso(dso.vnbId(), name, dso.schedule()));
		}
		result.sort(comparing(dso -> toSortKey(dso.name())));
		return result;
	}

	private static String toSortKey(String name) {
		return name.toLowerCase(Locale.ROOT) //
				.replace("ä", "a") //
				.replace("ö", "o") //
				.replace("ü", "u") //
				.replace("ß", "ss");
	}

	private static void writeCatalog(List<Dso> dsos, String commit) throws IOException {
		final var header = JsonUtils.buildJsonObject() //
				.addProperty("source", "https://github.com/the78mole/Par14a-Database") //
				.addProperty("license", "CC BY 4.0, Par14a-Database (the78mole)") //
				.addProperty("commit", commit) //
				.addProperty("generator", GermanDsoCatalogGenerator.class.getName()) //
				.addProperty("unit", "ct/kWh incl. 19 % VAT") //
				.build() //
				.toString();

		// One operator per line, so that updates are readable in a diff
		final var lines = new ArrayList<String>();
		for (var dso : dsos) {
			lines.add(JsonUtils.buildJsonObject() //
					.addProperty("id", ID_PREFIX + dso.vnbId()) //
					.addProperty("name", dso.name()) //
					.add("schedule", dso.schedule()) //
					.build() //
					.toString());
		}
		final var content = header.substring(0, header.length() - 1) + ",\"dsos\":[\n" //
				+ String.join(",\n", lines) + "\n]}\n";
		Files.writeString(OUT_FILE, content, UTF_8);
	}

	private static YearData readYear(Path yearDir) throws IOException {
		final var windows = new HashMap<String, Map<Integer, QuarterWindows>>();
		for (var row : readCsv(yearDir.resolve("m3_zeitfenster.csv"))) {
			windows.computeIfAbsent(row.get("vnb_id"), _ -> new HashMap<>()) //
					.put(Integer.parseInt(row.get("quartal")),
							new QuarterWindows(parseTimeWindows(row.get("ht")), parseTimeWindows(row.get("nt"))));
		}
		return new YearData(readCsvById(yearDir.resolve("preisblatt.csv")), windows);
	}

	// Parses "06:00-10:00|22:00-24:00"; a tariff table ends a day with "00:00" and
	// does not support windows crossing midnight, so these are split
	private static List<TimeWindow> parseTimeWindows(String value) {
		final var result = new ArrayList<TimeWindow>();
		for (var window : value.split("\\|")) {
			if (window.isEmpty()) {
				continue;
			}
			final var fromTo = window.split("-");
			final var from = fromTo[0];
			final var to = fromTo[1].equals("24:00") ? "00:00" : fromTo[1];
			if (!to.equals("00:00") && to.compareTo(from) < 0) {
				result.add(new TimeWindow(from, "00:00"));
				result.add(new TimeWindow("00:00", to));
			} else {
				result.add(new TimeWindow(from, to));
			}
		}
		return result;
	}

	private static List<Integer> parseActiveQuarters(String value) {
		if (value == null || value.isBlank()) {
			return List.of();
		}
		return Arrays.stream(value.split(",")) //
				.map(String::trim) //
				.map(Integer::parseInt) //
				.sorted() //
				.toList();
	}

	private static Optional<BigDecimal> parseDecimal(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		return Optional.of(new BigDecimal(value.trim()));
	}

	private static double toGross(String netPrice) {
		return new BigDecimal(netPrice.trim()) //
				.multiply(VAT_FACTOR) //
				.setScale(2, RoundingMode.HALF_UP) //
				.doubleValue();
	}

	private static Map<String, Map<String, String>> readCsvById(Path file) throws IOException {
		final var result = new LinkedHashMap<String, Map<String, String>>();
		readCsv(file).forEach(row -> result.put(row.get("vnb_id"), row));
		return result;
	}

	private static List<Map<String, String>> readCsv(Path file) throws IOException {
		final var lines = Files.readAllLines(file, UTF_8);
		final var header = parseCsvLine(lines.getFirst());
		final var rows = new ArrayList<Map<String, String>>();
		for (var line : lines.subList(1, lines.size())) {
			if (line.isBlank()) {
				continue;
			}
			final var values = parseCsvLine(line);
			final var row = new HashMap<String, String>();
			for (var i = 0; i < header.size(); i++) {
				row.put(header.get(i), i < values.size() ? values.get(i) : "");
			}
			rows.add(row);
		}
		return rows;
	}

	// Values may be quoted and contain commas; "" inside quotes is an escaped quote
	private static List<String> parseCsvLine(String line) {
		final var values = new ArrayList<String>();
		final var value = new StringBuilder();
		var inQuotes = false;
		var previous = ' ';
		for (var c : line.toCharArray()) {
			if (c == '"') {
				if (!inQuotes && previous == '"') {
					value.append('"');
				}
				inQuotes = !inQuotes;
			} else if (c == ',' && !inQuotes) {
				values.add(value.toString());
				value.setLength(0);
			} else {
				value.append(c);
			}
			previous = c;
		}
		values.add(value.toString());
		return values;
	}

	private static String readCommit(Path database) throws IOException, InterruptedException {
		final var process = new ProcessBuilder("git", "-C", database.toString(), "rev-parse", "HEAD").start();
		final var commit = new String(process.getInputStream().readAllBytes(), UTF_8).trim();
		if (process.waitFor() != 0) {
			throw new IOException("Unable to read the commit of " + database);
		}
		return commit;
	}
}
