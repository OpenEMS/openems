package io.openems.edge.ess.core.power.v1.solver.nearequal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class NearEqualSolverTest {

	@Test
	void solverTest() {
		double[] essUpperLimit = { 10000, 10000, 10000, 1900 };
		double[] essLowerLimit = { 0, 0, 0, 1800 };
		double setValue = 50000;
		var model = new SolveNearEqual();
		model.setUpperBound(essUpperLimit);
		model.setLowerBound(essLowerLimit);
		model.setpowerSetValue(setValue);

		var result = model.solve(4).getPoint();
		assertEquals(Arrays.stream(essUpperLimit).sum(), Arrays.stream(result).sum(), 1e-6);
	}

}
