package io.openems.edge.ess.core.power.v1;

import static io.openems.edge.common.type.Phase.SingleOrAllPhase.ALL;
import static io.openems.edge.ess.power.api.Pwr.ACTIVE;
import static io.openems.edge.ess.power.api.Pwr.REACTIVE;
import static io.openems.edge.ess.power.api.Relationship.EQUALS;
import static io.openems.edge.ess.power.api.Relationship.LESS_OR_EQUALS;
import static io.openems.edge.ess.power.api.SolverStrategy.OPTIMIZE_BY_MOVING_TOWARDS_TARGET;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.ess.api.PowerConstraint;
import io.openems.edge.ess.core.power.EssPower;
import io.openems.edge.ess.core.power.EssPowerImpl;
import io.openems.edge.ess.core.power.MyConfig;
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

	/** A range that is really narrower than 1 W must still be respected. */
	@Test
	public void testRoundsIntoTheRange() throws Exception {
		final var power = new EssPowerImpl();
		final var ess = activate(power, 10_000);
		ess.addPowerConstraint("", ALL, ACTIVE, EQUALS, 9_000);
		// the circle is a polygon, so this is just below sqrt(10000² - 9000²) = 4358.9
		var max = power.getMaxPower(ess, ALL, REACTIVE);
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
		final var ess = new DummyManagedSymmetricEss("ess0") //
				.setPower(power) //
				.withAllowedChargePower(-rating) //
				.withAllowedDischargePower(rating) //
				.withMaxApparentPower(rating) //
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
