package io.openems.edge.ess.core.power.v1.data;

import static io.openems.edge.common.type.Phase.SingleOrAllPhase.ALL;
import static io.openems.edge.ess.core.power.v1.data.ConstraintUtil.createSimpleConstraint;
import static io.openems.edge.ess.power.api.Pwr.ACTIVE;
import static io.openems.edge.ess.power.api.Relationship.EQUALS;
import static io.openems.edge.ess.power.api.Relationship.GREATER_OR_EQUALS;
import static io.openems.edge.ess.power.api.Relationship.LESS_OR_EQUALS;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;

class LinearSolverUtilTest {

	@Test
	void testCoefficientOfThrowsException() throws OpenemsException {
		assertThrows(OpenemsException.class, () -> {
			createSimpleConstraint(new Coefficients(), //
					"Dummy#1", "ess0", ALL, ACTIVE, EQUALS, 0);
		});
	}

	@Test
	void testConvertToLinearConstraints() throws OpenemsException {
		final var coefficients = new Coefficients();
		coefficients.initialize(false, Set.of("ess0"));
		var constraints = List.<Constraint>of(//
				createSimpleConstraint(coefficients, //
						"Dummy EQUALS", "ess0", ALL, ACTIVE, EQUALS, 0), //
				createSimpleConstraint(coefficients, //
						"Dummy GREATER_OR_EQUALS", "ess0", ALL, ACTIVE, GREATER_OR_EQUALS, 0), //
				createSimpleConstraint(coefficients, //
						"Dummy LESS_OR_EQUALS", "ess0", ALL, ACTIVE, LESS_OR_EQUALS, 0)); //
		LinearSolverUtil.convertToLinearConstraints(coefficients, constraints);
	}

}
