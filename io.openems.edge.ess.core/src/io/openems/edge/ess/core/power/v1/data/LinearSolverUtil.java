package io.openems.edge.ess.core.power.v1.data;

import static org.apache.commons.math3.optim.linear.Relationship.EQ;
import static org.apache.commons.math3.optim.linear.Relationship.GEQ;
import static org.apache.commons.math3.optim.linear.Relationship.LEQ;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.commons.math3.optim.linear.LinearConstraint;
import org.apache.commons.math3.optim.linear.LinearObjectiveFunction;

import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;

public class LinearSolverUtil {

	/**
	 * Gets all Constraints converted to Linear Constraints.
	 *
	 * @param coefficients the data object
	 * @param constraints  a list of Constraints
	 * @return a list of LinearConstraints
	 */
	public static List<LinearConstraint> convertToLinearConstraints(Coefficients coefficients,
			List<Constraint> constraints) {
		final var result = new ArrayList<LinearConstraint>();
		for (Constraint c : constraints) {
			final var value = c.value;

			final var cos = generateEmptyCoefficientsArray(coefficients.getNoOfCoefficients());
			for (var co : c.coefficients) {
				var index = co.getCoefficient().getIndex();
				if (index >= cos.length) { // check for race conditions
					continue;
				}
				cos[index] = co.getValue();
			}

			final var relationship = switch (c.relationship) {
			case EQUALS -> EQ;
			case GREATER_OR_EQUALS -> GEQ;
			case LESS_OR_EQUALS -> LEQ;
			};

			result.add(new LinearConstraint(cos, relationship, value));
		}
		return result;
	}

	/**
	 * Gets an empty coefficients array required for linear solver.
	 *
	 * @param length the length of the array
	 * @return an array of '0' coefficients
	 */
	public static double[] generateEmptyCoefficientsArray(int length) {
		return new double[length];
	}

	/**
	 * Gets the linear objective function in the form 1*a + 1*b + 1*c + ...
	 *
	 * @param noOfCoefficients the number of coefficients of the objective function
	 * @return a {@link LinearObjectiveFunction}
	 */
	public static LinearObjectiveFunction getDefaultObjectiveFunction(int noOfCoefficients) {
		var cos = LinearSolverUtil.generateEmptyCoefficientsArray(noOfCoefficients);
		Arrays.fill(cos, 1);
		return new LinearObjectiveFunction(cos, 0);
	}

	/**
	 * Gets a zero objective function for feasibility checks.
	 *
	 * @param noOfCoefficients the number of coefficients
	 * @return a {@link LinearObjectiveFunction} with all zero coefficients
	 */
	public static LinearObjectiveFunction getZeroObjectiveFunction(int noOfCoefficients) {
		return new LinearObjectiveFunction(LinearSolverUtil.generateEmptyCoefficientsArray(noOfCoefficients), 0);
	}
}
