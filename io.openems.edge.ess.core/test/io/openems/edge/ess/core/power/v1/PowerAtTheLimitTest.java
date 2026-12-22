package io.openems.edge.ess.core.power.v1;

import static io.openems.edge.common.type.Phase.SingleOrAllPhase.ALL;
import static io.openems.edge.ess.power.api.Pwr.ACTIVE;
import static io.openems.edge.ess.power.api.Pwr.REACTIVE;
import static io.openems.edge.ess.power.api.Relationship.EQUALS;
import static io.openems.edge.ess.power.api.Relationship.GREATER_OR_EQUALS;
import static io.openems.edge.ess.power.api.Relationship.LESS_OR_EQUALS;
import static io.openems.edge.ess.power.api.SolverStrategy.OPTIMIZE_BY_MOVING_TOWARDS_TARGET;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.ess.api.PowerConstraint;
import io.openems.edge.ess.core.power.EssPower;
import io.openems.edge.ess.core.power.EssPowerImpl;
import io.openems.edge.ess.core.power.MyConfig;
import io.openems.edge.ess.core.power.v1.solver.ConstraintSolver;
import io.openems.edge.ess.power.api.Coefficients;
import io.openems.edge.ess.power.api.Constraint;
import io.openems.edge.ess.power.api.LinearCoefficient;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

/**
 * An inverter at exactly its rating has no reactive power left: 0 var is the
 * only value. The solver finds it with an error in the order of 1e-11, which
 * must not be rounded to 1 var, because that is impossible.
 */
public class PowerAtTheLimitTest {

	@Test
	public void testZeroReactivePowerAtAnyActivePower() throws Exception {
		var failed = new ArrayList<String>();
		for (var rating : List.of(3_000, 10_000, 92_000, 100_000, 1_000_000)) {
			for (var percent = -100; percent <= 100; percent += 5) {
				this.command(rating, rating / 100 * percent, failed);
			}
		}
		assertEquals(List.of(), failed);
	}

	/** The apparent-power polygon limits reactive power at an active-power boundary. */
	@Test
	public void testRoundsAtApparentPowerLimit() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 10_000);
		ess.addPowerConstraint("", ALL, ACTIVE, EQUALS, 9_000);
		// the circle is a polygon; the 0°/45° edge limits Q at P = 9000 to about
		// 2414.2 var.
		var max = power.getMaxPower(ess, ALL, REACTIVE);
		assertEquals(2414, max);
		assertEquals(-max, power.getMinPower(ess, ALL, REACTIVE));
		ess.addPowerConstraintAndValidate("", ALL, REACTIVE, EQUALS, max);
	}

	@Test
	public void testScaledConstraintIsNotRoundedToInfeasibleValue() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 100_000);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Scaled active power limit",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 1_000_000d) }, LESS_OR_EQUALS,
				999_999.5));

		// 1,000,000 * P <= 999,999.5 -> the largest feasible integer is 0 W.
		assertEquals(0, power.getMaxPower(ess, ALL, ACTIVE));
	}

	/**
	 * A tiny linear coefficient makes the residual of an infeasible integer look
	 * small in constraint units. The nearest integer must still be rejected and
	 * the next feasible integer below returned.
	 */
	@Test
	public void testNearIntegerWithTinyCoefficientMustNotRoundToInfeasibleValue() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 100_000);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Tiny scaled active power limit",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 0.001d) }, LESS_OR_EQUALS,
				0.0099995d));

		// 0.001 * P <= 0.0099995 -> P <= 9.9995 W; the largest feasible integer is
		// 9 W. The residual of the infeasible nearest integer 10 W is 5e-7, which is
		// below the former absolute tolerance of 1e-6.
		assertEquals(9, power.getMaxPower(ess, ALL, ACTIVE));
	}

	/**
	 * A tiny linear coefficient makes the fixed feasibility tolerance wide in
	 * power units. The near-integer optimum must still round to the nearest
	 * verified integer instead of the next outward integer.
	 */
	@Test
	public void testNearIntegerPrefersNearestIntegerForMaximum() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 100_000);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Tiny scaled active power limit",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 9e-7) }, LESS_OR_EQUALS,
				9.00000009e-6));

		// 9e-7 * P <= 9.00000009e-6 -> P <= 10.0000001 W; the largest feasible
		// integer is 10 W, not 11 W.
		assertEquals(10, power.getMaxPower(ess, ALL, ACTIVE));
	}

	@Test
	public void testNearIntegerPrefersNearestIntegerForMinimum() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 100_000);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Tiny scaled active power limit",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 9e-7) }, GREATER_OR_EQUALS,
				-9.00000009e-6));

		// 9e-7 * P >= -9.00000009e-6 -> P >= -10.0000001 W; the smallest feasible
		// integer is -10 W, not -11 W.
		assertEquals(-10, power.getMinPower(ess, ALL, ACTIVE));
	}

	/**
	 * A narrow interval around one integer must round the maximum down and the
	 * minimum up into that integer.
	 */
	@Test
	public void testNarrowIntervalAroundInteger() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 100_000);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Narrow active power range",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 1) }, GREATER_OR_EQUALS, 9.8));
		power.addConstraint(new Constraint("Narrow active power range",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 1) }, LESS_OR_EQUALS, 10.2));

		assertEquals(10, power.getMinPower(ess, ALL, ACTIVE));
		assertEquals(10, power.getMaxPower(ess, ALL, ACTIVE));
	}

	/**
	 * Extrema close to the actual int limits must stay inside the limits and
	 * inside the configured power range.
	 */
	@Test
	public void testPowerExtremaNearIntLimits() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
		final var activeCoefficient = power.getCoefficient(ess, ALL, ACTIVE);
		power.addConstraint(new Constraint("Active power near int limits",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 1) }, GREATER_OR_EQUALS,
				Integer.MIN_VALUE + 2e-6));
		power.addConstraint(new Constraint("Active power near int limits",
				new LinearCoefficient[] { new LinearCoefficient(activeCoefficient, 1) }, LESS_OR_EQUALS,
				Integer.MAX_VALUE - 2e-6));

		assertEquals(Integer.MIN_VALUE + 1, power.getMinPower(ess, ALL, ACTIVE));
		assertEquals(Integer.MAX_VALUE - 1, power.getMaxPower(ess, ALL, ACTIVE));
	}

	/**
	 * Feasibility validation must not optimize the sum of all variables: another
	 * unconstrained variable could make that artificial objective unbounded.
	 */
	@Test
	public void testFeasibilitySolveWithFreeVariable() throws Exception {
		final var coefficients = new Coefficients();
		coefficients.initialize(true, Set.of("ess0"));
		final var active = coefficients.of("ess0", ALL, ACTIVE);
		final var constraints = List.of(new Constraint("Fix active power",
				new LinearCoefficient[] { new LinearCoefficient(active, 1) }, EQUALS, 10));

		final var solution = ConstraintSolver.solveFeasibility(coefficients, constraints);

		assertEquals(10d, solution.getPoint()[active.getIndex()], 1e-9);
	}

	private void command(int rating, int activePower, List<String> failed) throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, rating);
		try {
			PowerConstraint.apply(ess, "P", ALL, ACTIVE, EQUALS, activePower);
			PowerConstraint.apply(ess, "Q", ALL, REACTIVE, EQUALS, 0);
			if (power.getMaxPower(ess, ALL, ACTIVE) != activePower
					|| power.getMinPower(ess, ALL, ACTIVE) != activePower) {
				failed.add(activePower + " W of " + rating + " became " + power.getMinPower(ess, ALL, ACTIVE) + " to "
						+ power.getMaxPower(ess, ALL, ACTIVE));
			}
		} catch (OpenemsException e) {
			failed.add(activePower + " W of " + rating + ": " + e.getMessage());
		}
	}

	private static DummyManagedSymmetricEss activate(EssPowerImpl power, int rating) throws Exception {
		return activate(power, -rating, rating, rating);
	}

	private static DummyManagedSymmetricEss activate(EssPowerImpl power, int allowedChargePower,
			int allowedDischargePower, int maxApparentPower) throws Exception {
		final var ess = new DummyManagedSymmetricEss("ess0") //
				.setPower(power) //
				.withAllowedChargePower(allowedChargePower) //
				.withAllowedDischargePower(allowedDischargePower) //
				.withMaxApparentPower(maxApparentPower) //
				.withSoc(50);
		final var cm = new DummyConfigurationAdmin();
		cm.getOrCreateEmptyConfiguration(EssPower.SINGLETON_SERVICE_PID);
		new ComponentTest(power) //
				.addReference("cm", cm) //
				.addReference("addEss", ess) //
				.activate(MyConfig.create() //
						.setStrategy(OPTIMIZE_BY_MOVING_TOWARDS_TARGET) //
						.setSymmetricMode(true) //
						.setDebugMode(false) //
						.setEnablePid(false) //
						.build()) //
				.next(new TestCase());
		return ess;
	}
}
