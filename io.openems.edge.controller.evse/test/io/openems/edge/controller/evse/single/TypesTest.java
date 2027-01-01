package io.openems.edge.controller.evse.single;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.controller.evse.single.Types.History.allActivePowersAreZero;
import static io.openems.edge.controller.evse.single.Types.History.allReadyForCharging;
import static io.openems.edge.controller.evse.single.Types.History.allSetPointsAreZero;
import static io.openems.edge.controller.evse.single.Types.History.noSetPointsAreZero;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.openems.edge.controller.evse.single.Types.History;

class TypesTest {

	@Test
	void testHistory() {
		var now = Instant.now(createDummyClock());
		var h = new History();
		assertEquals(0, h.streamAll().count());
		assertEquals(0, h.streamAllButLast().count());

		IntStream.range(0, 400) //
				.forEach(i -> {
					h.addEntry(now.plusSeconds(i), 0, i, i, true);

					switch (i) {
					// Test streamAllButLast() vs streamAll()
					case 49 -> {
						h.addEntry(now.plusSeconds(i), 999, 0, 0, false);
						assertEquals(999, h.getLastEntry().getValue().activePower().intValue());

						assertTrue(allActivePowersAreZero(h.streamAllButLast()));
						assertFalse(allActivePowersAreZero(h.streamAll()));

						assertFalse(allSetPointsAreZero(h.streamAllButLast()));
						assertFalse(noSetPointsAreZero(h.streamAll()));

						assertTrue(allReadyForCharging(h.streamAllButLast()));
						assertFalse(allReadyForCharging(h.streamAll()));
					}
					case 50 -> {
						assertEquals(50, h.streamAllButLast().count());
						assertEquals(51, h.streamAll().count());
					}

					// Test isEntriesAreFullyInitialized()
					case 300 -> assertFalse(h.isEntriesAreFullyInitialized());
					case 301 -> assertTrue(h.isEntriesAreFullyInitialized());
					}
				});
		assertEquals(301, h.streamAll().count());
	}

	@Test
	void testAutomaticPhaseSwitchRequiresMinimumSampleCount() {
		// Simulates a 1-second Core-Cycle-Time. The required sample count is derived
		// from the same window/factor constants the production code uses, so this
		// test keeps working automatically if either constant is ever tuned.
		var now = Instant.now(createDummyClock());
		var h = new History();
		var minSampleCount = expectedMinSampleCount(Duration.ofSeconds(1));

		for (int i = 0; i < minSampleCount - 1; i++) {
			var evaluation = h.evaluateAutomaticPhaseSwitchSetPointWithoutPhaseLimitation(now.plusSeconds(i), 5_000,
					4_100, History.AutomaticPhaseSwitchThresholdDirection.ABOVE);
			assertFalse(evaluation.shouldSwitch());
			assertEquals(i + 1, evaluation.sampleCount());
			h.addEntry(now.plusSeconds(i), 1_000, 1_000, 5_000, true);
		}

		var evaluationAtMinSampleCount = h.evaluateAutomaticPhaseSwitchSetPointWithoutPhaseLimitation(
				now.plusSeconds(minSampleCount - 1), 5_000, 4_100,
				History.AutomaticPhaseSwitchThresholdDirection.ABOVE);
		assertTrue(evaluationAtMinSampleCount.shouldSwitch());
		assertEquals(minSampleCount, evaluationAtMinSampleCount.sampleCount());
	}

	@Test
	void testAutomaticPhaseSwitchMinimumSampleCountScalesWithCycleTime() {
		// Simulates a slower 5-second Core-Cycle-Time (e.g. a loaded system). With the
		// previous fixed threshold of 60 samples this could never be reached, so
		// automatic phase switching would never trigger. The expected count below
		// scales dynamically with the Cycle-Time, same as the production code.
		var now = Instant.now(createDummyClock());
		var h = new History();
		var cycleTime = Duration.ofSeconds(5);
		var minSampleCount = expectedMinSampleCount(cycleTime);

		for (int i = 0; i < minSampleCount - 1; i++) {
			var evaluation = h.evaluateAutomaticPhaseSwitchSetPointWithoutPhaseLimitation(
					now.plus(cycleTime.multipliedBy(i)), 5_000, 4_100,
					History.AutomaticPhaseSwitchThresholdDirection.ABOVE);
			assertFalse(evaluation.shouldSwitch());
			h.addEntry(now.plus(cycleTime.multipliedBy(i)), 1_000, 1_000, 5_000, true);
		}

		var evaluationAtMinSampleCount = h.evaluateAutomaticPhaseSwitchSetPointWithoutPhaseLimitation(
				now.plus(cycleTime.multipliedBy(minSampleCount - 1)), 5_000, 4_100,
				History.AutomaticPhaseSwitchThresholdDirection.ABOVE);
		assertTrue(evaluationAtMinSampleCount.shouldSwitch());
		assertEquals(minSampleCount, evaluationAtMinSampleCount.sampleCount());
	}

	/**
	 * Mirrors {@code Types.History.calculateMinSampleCount(Duration, double)} using
	 * the package-visible window/factor constants, so tests derive their
	 * expectations from the same source of truth instead of hardcoded numbers.
	 *
	 * @param cycleTime the simulated Core-Cycle-Time
	 * @return the expected minimum sample count
	 */
	private static int expectedMinSampleCount(Duration cycleTime) {
		final var expectedSampleCount = (double) History.AUTOMATIC_PHASE_SWITCH_PV_LIMIT_WINDOW.toMillis()
				/ cycleTime.toMillis();
		return (int) Math.ceil(expectedSampleCount * History.AUTOMATIC_PHASE_SWITCH_MIN_SAMPLE_COUNT_FACTOR);
	}

}
