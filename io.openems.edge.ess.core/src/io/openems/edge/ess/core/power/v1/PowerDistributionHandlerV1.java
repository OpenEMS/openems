package io.openems.edge.ess.core.power.v1;

import static io.openems.edge.ess.core.power.v1.data.LogUtil.debugLogConstraints;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import org.apache.commons.math3.optim.linear.NoFeasibleSolutionException;
import org.apache.commons.math3.optim.linear.UnboundedSolutionException;
import org.apache.commons.math3.optim.nonlinear.scalar.GoalType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.function.BooleanConsumer;
import io.openems.edge.common.type.Phase.SingleOrAllPhase;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.core.power.PowerDistributionHandler;
import io.openems.edge.ess.core.power.v1.data.ConstraintUtil;
import io.openems.edge.ess.core.power.v1.solver.CalculatePowerExtrema;
import io.openems.edge.ess.core.power.v1.solver.ConstraintSolver;
import io.openems.edge.ess.power.api.Coefficient;
import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;
import io.openems.edge.ess.power.api.PowerException;
import io.openems.edge.ess.power.api.Pwr;
import io.openems.edge.ess.power.api.Relationship;
import io.openems.edge.ess.power.api.SolverStrategy;

/**
 * Handles Power-Distribution using a Linear Equation System.
 */
public class PowerDistributionHandlerV1 implements PowerDistributionHandler {

	/** Allowed absolute constraint residual when validating a rounded value. */
	private static final double FEASIBILITY_TOLERANCE = 1e-6;
	/**
	 * Only an optimum this close to an integer can be affected by rounding errors.
	 */
	private static final double ROUNDING_CHECK_THRESHOLD = 1e-3;

	private final Logger log = LoggerFactory.getLogger(PowerDistributionHandlerV1.class);
	private final SolverStrategy solverStrategy;
	private final boolean debugMode;
	private final Data data;
	private final Solver solver;

	public PowerDistributionHandlerV1(SolverStrategy solverStrategy, boolean symmetricMode, boolean debugMode,
			Supplier<List<ManagedSymmetricEss>> esssSupplier, Consumer<Boolean> onStaticConstraintsFailed,
			BooleanConsumer onSetNotSolved, IntConsumer onSetSolveDuration,
			Consumer<SolverStrategy> onSetSolveStrategy) {
		this.solverStrategy = solverStrategy;
		this.debugMode = debugMode;

		this.data = new Data(esssSupplier);
		this.data.onStaticConstraintsFailed(onStaticConstraintsFailed);
		this.data.setSymmetricMode(symmetricMode);

		this.solver = new Solver(esssSupplier, this.data, debugMode);
		this.solver.onSolved((isSolved, duration, strategy) -> {
			onSetNotSolved.accept(!isSolved);
			onSetSolveDuration.accept(duration);
			onSetSolveStrategy.accept(strategy);
		});
	}

	@Override
	public void onUpdateEsss() {
		this.data.updateInverters();
	}

	@Override
	public void onAfterProcessImage() {
		// ignore
	}

	@Override
	public void onBeforeWriteEvent() {
		this.solver.solve(this.solverStrategy);
	}

	@Override
	public void onAfterWriteEvent() {
		this.data.initializeCycle();
	}

	@Override
	public void addConstraint(Constraint constraint) {
		this.data.addConstraint(constraint);
	}

	@Override
	public void addConstraintAndValidate(Constraint constraint) throws OpenemsException {
		this.data.addConstraint(constraint);
		try {
			this.solver.isSolvableOrError();
		} catch (OpenemsException e) {
			this.data.removeConstraint(constraint);
			if (this.debugMode) {
				var allConstraints = this.data.getConstraintsForAllInverters();
				debugLogConstraints(this.log, "Unable to validate with following constraints:", allConstraints);
				this.log.warn("Failed to add Constraint: " + constraint);
			}
			if (e instanceof PowerException pe) {
				pe.setReason(constraint);
			}
			throw e;
		}
	}

	@Override
	public Coefficient getCoefficient(ManagedSymmetricEss ess, SingleOrAllPhase phase, Pwr pwr)
			throws OpenemsException {
		return this.data.getCoefficient(ess.id(), phase, pwr);
	}

	@Override
	public Constraint createSimpleConstraint(String description, ManagedSymmetricEss ess, SingleOrAllPhase phase,
			Pwr pwr, Relationship relationship, int value) throws OpenemsException {
		return ConstraintUtil.createSimpleConstraint(this.data.getCoefficients(), //
				description, ess.id(), phase, pwr, relationship, value);
	}

	@Override
	public void removeConstraint(Constraint constraint) {
		this.data.removeConstraint(constraint);
	}

	@Override
	public int getPowerExtrema(ManagedSymmetricEss ess, SingleOrAllPhase phase, Pwr pwr, GoalType goal) {
		final List<Constraint> allConstraints;
		try {
			allConstraints = this.data.getConstraintsForAllInverters();
		} catch (OpenemsException e) {
			this.log.error("Unable to get Constraints " + e.getMessage());
			return 0;
		}
		var coefficients = this.data.getCoefficients();
		var power = CalculatePowerExtrema.from(coefficients, allConstraints, ess.id(), phase, pwr, goal);
		if (power <= Integer.MIN_VALUE || power >= Integer.MAX_VALUE) {
			this.log.error(goal.name() + " Power for [" + ess.toString() + "," + phase.toString() + "," + pwr.toString()
					+ "=" + power + "] is out of bounds. Returning '0'");
			return 0;
		}
		return this.roundToFeasibleInteger(coefficients, allConstraints, ess.id(), phase, pwr, goal, power);
	}

	/**
	 * Rounds a solved power extremum to an integer that is still feasible under the
	 * current constraints.
	 *
	 * <p>
	 * Floating point solver errors can put the optimum slightly below or above the
	 * actual integer boundary. Rounding alone would then return an infeasible
	 * value, e.g. 1 var when 0 var is the only feasible value. Verify the rounded
	 * candidate and, if needed, its adjacent integer against the constraints.
	 *
	 * @param coefficients   the {@link Coefficients}
	 * @param allConstraints all active {@link Constraint}s
	 * @param essId          the ID of the {@link ManagedSymmetricEss}
	 * @param phase          the {@link SingleOrAllPhase}
	 * @param pwr            the {@link Pwr}
	 * @param goal           the {@link GoalType}
	 * @param power          the solved optimum
	 * @return a feasible rounded extremum
	 */
	private int roundToFeasibleInteger(Coefficients coefficients, List<Constraint> allConstraints, String essId,
			SingleOrAllPhase phase, Pwr pwr, GoalType goal, double power) {
		var candidate = goal == GoalType.MAXIMIZE //
				? (int) Math.floor(power) //
				: (int) Math.ceil(power);
		if (Math.abs(power - Math.rint(power)) > ROUNDING_CHECK_THRESHOLD) {
			return candidate;
		}
		var outwardStep = goal == GoalType.MAXIMIZE ? 1 : -1;

		if (this.isFeasible(coefficients, allConstraints, essId, phase, pwr, candidate)) {
			if (this.isFeasible(coefficients, allConstraints, essId, phase, pwr, candidate + outwardStep)) {
				return candidate + outwardStep;
			}
			return candidate;
		}
		if (candidate > Integer.MIN_VALUE
				&& this.isFeasible(coefficients, allConstraints, essId, phase, pwr, candidate - 1)) {
			return candidate - 1;
		}
		if (candidate < Integer.MAX_VALUE
				&& this.isFeasible(coefficients, allConstraints, essId, phase, pwr, candidate + 1)) {
			return candidate + 1;
		}
		// The original constraint set was already infeasible; preserve the old
		// fallback instead of guessing a value.
		return candidate;
	}

	private boolean isFeasible(Coefficients coefficients, List<Constraint> allConstraints, String essId,
			SingleOrAllPhase phase, Pwr pwr, int value) {
		var constraints = new ArrayList<>(allConstraints);
		try {
			constraints.add(ConstraintUtil.createConstraint(coefficients, "Power-Extrema rounding", essId, phase, pwr,
					Relationship.EQUALS, value));
			var solution = ConstraintSolver.solve(coefficients, constraints);
			return satisfiesConstraints(constraints, solution.getPoint());
		} catch (NoFeasibleSolutionException e) {
			return false;
		} catch (UnboundedSolutionException e) {
			return true;
		} catch (OpenemsException e) {
			this.log.warn("Unable to validate Power-Extrema candidate [" + value + "]: " + e.getMessage());
			return false;
		}
	}

	/**
	 * Checks whether a solver result actually respects all constraints.
	 *
	 * <p>
	 * SimplexSolver may accept a point that violates a constraint by its numerical
	 * epsilon. This is not precise enough to validate rounded power values, where
	 * even a tiny constraint violation can make the rounded value infeasible.
	 *
	 * @param constraints the {@link Constraint}s to check
	 * @param point       the solution returned by the solver
	 * @return {@code true} if all constraints are satisfied within tolerance
	 */
	private static boolean satisfiesConstraints(List<Constraint> constraints, double[] point) {
		for (var constraint : constraints) {
			var actual = 0d;
			for (var coefficient : constraint.coefficients) {
				actual += coefficient.getValue() * point[coefficient.getCoefficient().getIndex()];
			}
			var violation = switch (constraint.relationship) {
			case EQUALS -> Math.abs(actual - constraint.value);
			case GREATER_OR_EQUALS -> constraint.value - actual;
			case LESS_OR_EQUALS -> actual - constraint.value;
			};
			if (violation > FEASIBILITY_TOLERANCE) {
				return false;
			}
		}
		return true;
	}

}
