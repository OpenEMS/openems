package io.openems.edge.predictor.lstm.train;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import io.openems.edge.predictor.lstm.common.HyperParameters;

class MakeModelTest {

	@Test
	void testGenerateInitialWeightMatrixOriginal() {
		// Result should be
		// [
		// [1.0, 1.0, 1.0],
		// [1.0, 1.0, 1.0],
		// [1.0, 1.0, 1.0],
		// [-1.0, -1.0, -1.0],
		// [-1.0, -1.0, -1.0],
		// [-1.0, -1.0, -1.0],
		// [0.0, 0.0, 0.0],
		// [0.0, 0.0, 0.0]
		// ]

		int windowSize = 3;
		ArrayList<ArrayList<Double>> result = MakeModel.generateInitialWeightMatrix(windowSize, new HyperParameters());

		assertNotNull(result);
		assertEquals(8, result.size());
		assertEquals(windowSize, result.get(0).size());
	}
}
