package io.openems.edge.ess.core.power.v1.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.common.type.Phase.SingleOrAllPhase;
import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;

class ApparentPowerConstraintUtilTest {

	private Coefficients coefficients;
	private String essId;
	private SingleOrAllPhase phase;

	@BeforeEach
	void before() {
		this.coefficients = new Coefficients();
		Set<String> essIds = new HashSet<>();
		essIds.add("ess0");
		this.coefficients.initialize(true, essIds);
		this.essId = "ess0";
		this.phase = SingleOrAllPhase.ALL;
	}

	@Test
	void testGenerateConstraintsWithPositiveApparentPower() throws OpenemsException {
		var apparentPower = 10000.0;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertTrue(constraints.size() > 0, "Should generate multiple constraints for circle sections");

		// Verify no constraints have NaN or Infinity values
		for (Constraint constraint : constraints) {
			assertNotNull(constraint, "Constraint should not be null");
			double value = constraint.value;
			assertTrue(!Double.isNaN(value), "Constraint value should not be NaN: " + value);
			assertTrue(!Double.isInfinite(value), "Constraint value should not be Infinity: " + value);
		}
	}

	@Test
	void testGenerateConstraintsWithZeroApparentPower() throws OpenemsException {
		var apparentPower = 0.0;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertEquals(2, constraints.size(), "Should generate 2 constraints for zero apparent power");
	}

	@Test
	void testGenerateConstraintsWithNegativeApparentPower() throws OpenemsException {
		var apparentPower = -1000.0;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertEquals(2, constraints.size(), "Should generate 2 constraints for negative apparent power");
	}

	@Test
	void testGenerateConstraintsHandlesVerticalLines() throws OpenemsException {
		// Test with a large apparent power to ensure we test edge cases
		// where points might have very similar x-coordinates
		var apparentPower = 50000.0;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertTrue(constraints.size() > 0, "Should generate constraints");

		// Verify all constraints are valid (no division by zero occurred)
		for (Constraint constraint : constraints) {
			double value = constraint.value;
			assertTrue(Double.isFinite(value), "Constraint value should be finite: " + value);

			// Check coefficients are also finite
			var linearCoefficients = constraint.coefficients;
			for (var coeff : linearCoefficients) {
				assertTrue(Double.isFinite(coeff.getValue()), "Coefficient should be finite: " + coeff.getValue());
			}
		}
	}

	@Test
	void testGenerateConstraintsWithSmallApparentPower() throws OpenemsException {
		// Test with very small apparent power
		var apparentPower = 0.1;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertTrue(constraints.size() > 0, "Should generate constraints for small apparent power");

		// Verify no division by zero issues with small values
		for (Constraint constraint : constraints) {
			double value = constraint.value;
			assertTrue(Double.isFinite(value), "Constraint value should be finite: " + value);
		}
	}

	@Test
	void testGenerateConstraintsWithLargeApparentPower() throws OpenemsException {
		// Test with very large apparent power
		var apparentPower = 1000000.0;
		List<Constraint> constraints = ApparentPowerConstraintUtil.generateConstraints(//
				this.coefficients, this.essId, this.phase, apparentPower);

		assertNotNull(constraints, "Constraints should not be null");
		assertTrue(constraints.size() > 0, "Should generate constraints for large apparent power");

		// Verify no overflow or precision issues
		for (Constraint constraint : constraints) {
			double value = constraint.value;
			assertTrue(Double.isFinite(value), "Constraint value should be finite: " + value);
		}
	}
}
