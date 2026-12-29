package io.openems.edge.ess.core.power.v1.solver;

import java.util.List;

import org.apache.commons.math3.exception.MathIllegalStateException;
import org.apache.commons.math3.optim.PointValuePair;
import org.apache.commons.math3.optim.linear.LinearConstraint;
import org.apache.commons.math3.optim.linear.LinearConstraintSet;
import org.apache.commons.math3.optim.linear.LinearObjectiveFunction;
import org.apache.commons.math3.optim.linear.PivotSelectionRule;
import org.apache.commons.math3.optim.linear.SimplexSolver;
import org.apache.commons.math3.optim.nonlinear.scalar.GoalType;

import io.openems.edge.ess.core.power.v1.data.LinearSolverUtil;
import io.openems.edge.ess.power.api.Coefficients;

public class LinearConstraintsSolver {

	/**
	 * Solves the problem with the given list of LinearConstraints.
	 *
	 * @param coefficients the {@link Coefficients}
	 * @param constraints  a list of LinearConstraints
	 * @return a solution as {@link PointValuePair}
	 * @throws MathIllegalStateException if not solvable
	 */
	public static PointValuePair solve(Coefficients coefficients, List<LinearConstraint> constraints)
			throws MathIllegalStateException {
		return solveWithObjective(constraints,
				LinearSolverUtil.getDefaultObjectiveFunction(coefficients.getNoOfCoefficients()));
	}

	/**
	 * Solves a feasibility problem without optimizing a variable.
	 *
	 * <p>
	 * A zero objective avoids an artificial unbounded objective when variables
	 * that are not part of the fixed candidate have no lower bound.
	 *
	 * @param coefficients the {@link Coefficients}
	 * @param constraints  a list of {@link LinearConstraint}s
	 * @return a feasible solution as {@link PointValuePair}
	 * @throws MathIllegalStateException if not solvable
	 */
	public static PointValuePair solveFeasibility(Coefficients coefficients, List<LinearConstraint> constraints)
			throws MathIllegalStateException {
		return solveWithObjective(constraints,
				LinearSolverUtil.getZeroObjectiveFunction(coefficients.getNoOfCoefficients()));
	}

	private static PointValuePair solveWithObjective(List<LinearConstraint> constraints,
			LinearObjectiveFunction objectiveFunction) throws MathIllegalStateException {
		var solver = new SimplexSolver();
		return solver.optimize(//
				objectiveFunction, //
				new LinearConstraintSet(constraints), //
				GoalType.MINIMIZE, //
				PivotSelectionRule.BLAND);
	}

}
