package io.openems.edge.predictor.solariance;

import static io.openems.common.utils.DateUtils.roundDownToQuarter;

import java.time.Duration;
import java.time.Instant;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Records the cumulated production energy ({@code _sum/ProductionActiveEnergy})
 * at each quarter-hour boundary and turns the readings into the energy produced
 * per quarter hour.
 */
class ProductionRecorder {

	/** A reading taken later than this after a boundary is not exact enough. */
	static final Duration READING_TOLERANCE = Duration.ofMinutes(1);

	private static final Duration QUARTER = Duration.ofMinutes(ForecastParser.MINUTES_PER_QUARTER);
	private static final Duration KEEP = Duration.ofHours(3);

	private final TreeMap<Instant, Long> readings = new TreeMap<>();

	/**
	 * Records the energy counter, once per quarter hour, at the first reading after
	 * the boundary.
	 *
	 * @param now    the current time
	 * @param energy the cumulated production energy in Wh; null if unknown
	 */
	synchronized void record(Instant now, Long energy) {
		if (energy == null) {
			return;
		}
		final var boundary = roundDownToQuarter(now);
		if (Duration.between(boundary, now).compareTo(READING_TOLERANCE) > 0) {
			return;
		}
		this.readings.putIfAbsent(boundary, energy);
		this.readings.headMap(now.minus(KEEP)).clear();
	}

	/**
	 * Gets the energy produced per quarter hour: the difference of the readings at
	 * both ends. A quarter without a reading at both ends, or whose counter went
	 * backwards, is left out.
	 *
	 * @param from the start of the first quarter (inclusive)
	 * @param to   the end of the last quarter (inclusive)
	 * @return the energy in Wh per quarter hour, keyed by the start of the quarter
	 */
	synchronized SortedMap<Instant, Long> energyPerQuarter(Instant from, Instant to) {
		final var result = new TreeMap<Instant, Long>();
		this.readings.subMap(from, to).forEach((start, energyAtStart) -> {
			final var energyAtEnd = this.readings.get(start.plus(QUARTER));
			if (energyAtEnd != null && energyAtEnd >= energyAtStart) {
				result.put(start, energyAtEnd - energyAtStart);
			}
		});
		return result;
	}
}
