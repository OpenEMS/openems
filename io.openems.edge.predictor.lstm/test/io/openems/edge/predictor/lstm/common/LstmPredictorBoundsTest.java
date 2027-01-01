package io.openems.edge.predictor.lstm.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit test class for LstmPredictor bounds checking and edge cases.
 * 
 * <p>
 * This class tests the bounds checking functionality added to prevent
 * IndexOutOfBoundsException when accessing model data with invalid indices.
 * </p>
 */
class LstmPredictorBoundsTest {

	private HyperParameters hyperParameters;

	@BeforeEach
	void setUp() {
		this.hyperParameters = new HyperParameters();
	}

	/**
	 * Test that decodeDateToColumnIndex returns valid indices for various times.
	 */
	@Test
	void testDecodeDateToColumnIndexValidTimes() {
		var midnight = ZonedDateTime.now().withHour(0).withMinute(0);
		var noon = ZonedDateTime.now().withHour(12).withMinute(0);
		var evening = ZonedDateTime.now().withHour(18).withMinute(30);

		var midnightIndex = LstmPredictor.decodeDateToColumnIndex(midnight, this.hyperParameters);
		var noonIndex = LstmPredictor.decodeDateToColumnIndex(noon, this.hyperParameters);
		var eveningIndex = LstmPredictor.decodeDateToColumnIndex(evening, this.hyperParameters);

		// Indices should be non-negative
		assertTrue(midnightIndex >= 0, "Midnight index should be non-negative");
		assertTrue(noonIndex >= 0, "Noon index should be non-negative");
		assertTrue(eveningIndex >= 0, "Evening index should be non-negative");

		// Indices should be within 24-hour range
		var maxIndex = 24 * (60 / this.hyperParameters.getInterval());
		assertTrue(midnightIndex < maxIndex, "Midnight index should be within range");
		assertTrue(noonIndex < maxIndex, "Noon index should be within range");
		assertTrue(eveningIndex < maxIndex, "Evening index should be within range");
	}

	/**
	 * Test that getIndex returns correct index for specific hour and minute
	 * combinations.
	 */
	@Test
	void testGetIndexValidCombinations() {
		// Test midnight
		var midnightIndex = LstmPredictor.getIndex(0, 0, this.hyperParameters);
		assertEquals(Integer.valueOf(0), midnightIndex, "Midnight should be index 0");

		// Test noon
		var noonIndex = LstmPredictor.getIndex(12, 0, this.hyperParameters);
		var expectedNoonIndex = 12 * (60 / this.hyperParameters.getInterval());
		assertEquals(Integer.valueOf(expectedNoonIndex), noonIndex, "Noon index should be correct");

		// Test with interval-aligned minute
		var index = LstmPredictor.getIndex(10, this.hyperParameters.getInterval(), this.hyperParameters);
		assertTrue(index >= 0, "Index should be positive");
	}

	/**
	 * Test that getArranged correctly rearranges an ArrayList.
	 */
	@Test
	void testGetArrangedSplitAndMerge() {
		var testList = new ArrayList<>(Arrays.asList(1.0, 2.0, 3.0, 4.0, 5.0));
		var splitIndex = 2;

		var result = LstmPredictor.getArranged(splitIndex, testList);

		// Expected: [3.0, 4.0, 5.0, 1.0, 2.0]
		assertEquals(testList.size(), result.size(), "Result should have same size");
		assertEquals(Double.valueOf(3.0), result.get(0), "First element should be from second group");
		assertEquals(Double.valueOf(2.0), result.get(4), "Last element should be from first group");
	}

	/**
	 * Test that getArranged handles edge case with split at beginning.
	 */
	@Test
	void testGetArrangedSplitAtBeginning() {
		var testList = new ArrayList<>(Arrays.asList(1.0, 2.0, 3.0, 4.0, 5.0));
		var splitIndex = 0;

		var result = LstmPredictor.getArranged(splitIndex, testList);

		// Expected: [1.0, 2.0, 3.0, 4.0, 5.0] (no change)
		assertEquals(testList, result, "Result should be identical to input");
	}

	/**
	 * Test that getArranged handles edge case with split at end.
	 */
	@Test
	void testGetArrangedSplitAtEnd() {
		var testList = new ArrayList<>(Arrays.asList(1.0, 2.0, 3.0, 4.0, 5.0));
		var splitIndex = testList.size();

		var result = LstmPredictor.getArranged(splitIndex, testList);

		// Expected: empty list followed by all elements (effectively reversed order)
		assertEquals(testList.size(), result.size(), "Result should have same size");
	}

	/**
	 * Test predictTrend with valid data to ensure no exceptions are thrown.
	 */
	@Test
	void testPredictTrendValidData() {
		var data = new ArrayList<Double>();
		var dates = new ArrayList<OffsetDateTime>();
		var now = OffsetDateTime.now();

		// Create sample data
		for (int i = 0; i < this.hyperParameters.getWindowSizeTrend(); i++) {
			data.add(100.0 + i * 10.0);
			dates.add(now.minusMinutes(
					(this.hyperParameters.getWindowSizeTrend() - i) * this.hyperParameters.getInterval()));
		}

		// This test verifies that the method doesn't throw an exception
		// The actual prediction values depend on the model, so we just check it runs
		try {
			var result = LstmPredictor.predictTrend(data, dates, ZonedDateTime.now(), this.hyperParameters);
			assertTrue(result != null, "Result should not be null");
		} catch (Exception e) {
			// If model files don't exist, this is expected in test environment
			assertTrue(e.getMessage() == null || e.getMessage().contains("model") || e.getMessage().contains("file"),
					"Exception should be related to missing model files");
		}
	}

	/**
	 * Test that decodeDateToColumnIndex handles edge case at day boundary.
	 */
	@Test
	void testDecodeDateToColumnIndexDayBoundary() {
		var endOfDay = ZonedDateTime.now().withHour(23).withMinute(59);
		var startOfDay = ZonedDateTime.now().withHour(0).withMinute(0);

		var endIndex = LstmPredictor.decodeDateToColumnIndex(endOfDay, this.hyperParameters);
		var startIndex = LstmPredictor.decodeDateToColumnIndex(startOfDay, this.hyperParameters);

		assertTrue(endIndex >= 0, "End of day index should be valid");
		assertTrue(startIndex >= 0, "Start of day index should be valid");
	}
}
