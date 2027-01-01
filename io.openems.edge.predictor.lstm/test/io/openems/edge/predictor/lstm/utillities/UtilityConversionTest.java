package io.openems.edge.predictor.lstm.utillities;

import static io.openems.edge.predictor.lstm.utilities.UtilityConversion.getMinIndex;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class UtilityConversionTest {

	@Test
	void testGetMinIndex() {
		double[] arr = { 3.5, 2.0, 5.1, 1.2, 4.8 };
		assertEquals(3, getMinIndex(arr));
	}

	@Test
	void testGetMinIndexEmptyArray() {
		double[] arr = {};
		assertThrows(IllegalArgumentException.class, () -> getMinIndex(arr));
	}

	@Test
	void testGetMinIndexNullArray() {
		double[] arr = null;
		assertThrows(IllegalArgumentException.class, () -> getMinIndex(arr));
	}

}
