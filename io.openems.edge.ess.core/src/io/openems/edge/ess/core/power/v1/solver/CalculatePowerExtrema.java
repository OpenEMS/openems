package io.openems.edge.ess.core.power.v1.solver;

import java.util.List;

import org.apache.commons.math3.optim.linear.LinearConstraintSet;
import org.apache.commons.math3.optim.linear.LinearObjectiveFunction;
import org.apache.commons.math3.optim.linear.NoFeasibleSolutionException;
import org.apache.commons.math3.optim.linear.PivotSelectionRule;
import org.apache.commons.math3.optim.linear.SimplexSolver;
import org.apache.commons.math3.optim.linear.UnboundedSolutionException;
import org.apache.commons.math3.optim.nonlinear.scalar.GoalType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.common.type.Phase.SingleOrAllPhase;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.core.power.v1.data.LinearSolverUtil;
import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;
import io.openems.edge.ess.power.api.Pwr;

public class CalculatePowerExtrema {

	private static final Logger LOG = LoggerFactory.getLogger(CalculatePowerExtrema.class);

	/**
	 * Result of an extrema calculation.
	 *
	 * @param value the extrema value; 0 if no feasible solution, or
	 *              Integer.MIN/MAX_VALUE if unbounded
	 * @param point the original solver solution point; or null if no solution was
	 *              found
	 */
	public record Extrema(double value, double[] point) {
	}

	/**
	 * Calculates the extrema under the current constraints for the given
	 * parameters.
	 *
	 * @param coefficients   the {@link Coefficients}
	 * @param allConstraints all active {@link Constraint}s
	 * @param essId          the ID of the {@link ManagedSymmetricEss}
	 * @param phase          the {@link SingleOrAllPhase}
	 * @param pwr            the {@link Pwr}
	 * @param goal           the {@link GoalType}
	 * @return the extrema value; or 0 on error
	 */
	public static double from(Coefficients coefficients, List<Constraint> allConstraints, String essId,
			SingleOrAllPhase phase, Pwr pwr, GoalType goal) {
		return solve(coefficients, allConstraints, essId, phase, pwr, goal).value();
	}

	/**
	 * Calculates the extrema under the current constraints for the given
	 * parameters and keeps the original solver solution for validation.
	 *
	 * @param coefficients   the {@link Coefficients}
	 * @param allConstraints all active {@link Constraint}s
	 * @param essId          the ID of the {@link ManagedSymmetricEss}
	 * @param phase          the {@link SingleOrAllPhase}
	 * @param pwr            the {@link Pwr}
	 * @param goal           the {@link GoalType}
	 * @return the {@link Extrema}
	 */
	public static Extrema solve(Coefficients coefficients, List<Constraint> allConstraints, String essId,
			SingleOrAllPhase phase, Pwr pwr, GoalType goal) {
		// prepare objective function
		int index;
		try {
			index = coefficients.of(essId, phase, pwr).getIndex();
		} catch (IllegalArgumentException | OpenemsException e) {
			LOG.error(e.getMessage());
			return new Extrema(0d, null);
		}
		var cos = LinearSolverUtil.generateEmptyCoefficientsArray(coefficients.getNoOfCoefficients());
		cos[index] = 1;
		var objectiveFunction = new LinearObjectiveFunction(cos, 0);

		var constraints = new LinearConstraintSet(
				LinearSolverUtil.convertToLinearConstraints(coefficients, allConstraints));

		var solver = new SimplexSolver();
		try {
			var solution = solver.optimize(//
					objectiveFunction, //
					constraints, //
					goal, //
					PivotSelectionRule.BLAND);
			var point = solution.getPoint();
			return new Extrema(point[index], point);

		} catch (UnboundedSolutionException e) {
			LOG.warn("No Constraints for " + goal.name() + " [" + essId + "] phase [" + phase + "] pwr [" + pwr + "].");
			if (goal == GoalType.MAXIMIZE) {
				return new Extrema(Integer.MAX_VALUE, null);
			}
			return new Extrema(Integer.MIN_VALUE, null);

		} catch (NoFeasibleSolutionException e) {
			LOG.warn("Unable to " + goal.name() + " [" + essId + "] phase [" + phase + "] pwr [" + pwr
					+ "]. Setting it to zero.");
			return new Extrema(0, null);
		}
	}
}
