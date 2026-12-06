package io.openems.edge.controller.ess.single;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import io.openems.edge.controller.ess.single.PowerFlow.SetPoint;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;

class PowerFlowTest {

	@Test
	void testDefault_hasNoLimits() {
		final var sut = new PowerFlow();

		assertNull(sut.limitLessOrEquals());
		assertNull(sut.limitGreaterOrEquals());
	}

	@Test
	void testWithLimit_shouldReturnUnchanged_whenModeOrLimitIsNull() {
		final var sut = new PowerFlow();

		assertSame(sut, sut.withLimit(null, new EssController.Limit.LessOrEquals(500)));
		assertSame(sut, sut.withLimit(EssMode.BALANCING, null));
	}

	@Test
	void testWithLimit_shouldSetLessOrEquals() {
		final var sut = new PowerFlow().withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(500));

		assertEquals(new SetPoint(EssMode.BALANCING, 500), sut.limitLessOrEquals());
		assertNull(sut.limitGreaterOrEquals());
	}

	@Test
	void testWithLimit_shouldSetGreaterOrEquals() {
		final var sut = new PowerFlow().withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(-500));

		assertEquals(new SetPoint(EssMode.BALANCING, -500), sut.limitGreaterOrEquals());
		assertNull(sut.limitLessOrEquals());
	}

	@Test
	void testWithLimit_lessOrEquals_shouldKeepStricterValue_andIgnoreLooserValue() {
		final var sut = new PowerFlow() //
				.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(500)) //
				.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(300)) // stricter -> keep
				.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(400)); // looser -> ignore

		assertEquals(300, sut.limitLessOrEquals().value());
	}

	@Test
	void testWithLimit_greaterOrEquals_shouldKeepStricterValue_andIgnoreLooserValue() {
		final var sut = new PowerFlow() //
				.withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(-500)) //
				.withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(-300)) // stricter -> keep
				.withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(-400)); // looser -> ignore

		assertEquals(-300, sut.limitGreaterOrEquals().value());
	}

	@Test
	void testWithLimit_shouldIgnoreConflictingLimit() {
		final var sut = new PowerFlow() //
				.withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(500)) //
				.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(300)); // < 500 -> conflict

		assertEquals(500, sut.limitGreaterOrEquals().value());
		assertNull(sut.limitLessOrEquals());
	}

	@Test
	void testApplyLimits_shouldClampUp_whenBelowGreaterOrEqualsFloor() {
		final var sut = new PowerFlow().withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(0));

		final var result = sut.applyLimits(EssMode.BALANCING, -100);

		assertEquals(new SetPoint(EssMode.BALANCING, 0), result);
	}

	@Test
	void testApplyLimits_shouldClampDown_whenAboveLessOrEqualsCeiling() {
		final var sut = new PowerFlow().withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(1000));

		final var result = sut.applyLimits(EssMode.BALANCING, 1500);

		assertEquals(new SetPoint(EssMode.BALANCING, 1000), result);
	}

	@Test
	void testApplyLimits_shouldReturnUnclampedSetPoint_whenWithinLimits() {
		final var sut = new PowerFlow() //
				.withLimit(EssMode.BALANCING, new EssController.Limit.GreaterOrEquals(-1000)) //
				.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(1000));

		final var result = sut.applyLimits(EssMode.BALANCING, 500);

		assertEquals(new SetPoint(EssMode.BALANCING, 500), result);
	}

	@Test
	void testWithLimit_originalInstanceRemainsUnchanged() {
		final var sut = new PowerFlow();

		sut.withLimit(EssMode.BALANCING, new EssController.Limit.LessOrEquals(500));

		assertNull(sut.limitLessOrEquals());
	}
}