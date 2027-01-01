package io.openems.edge.controller.evse.userevent;

import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static java.time.temporal.ChronoUnit.HOURS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.FunctionUtils;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.evse.api.common.ApplySetPoint;

class EvseSmartUserEventTest {

	private static final Instant NOW = Instant.parse("2025-01-01T10:00:00Z");
	private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
	private static final EvseSmartUserEvent.Key KEY = new EvseSmartUserEvent.Key(UUID.randomUUID(),
			LocalDate.of(2025, 1, 1));
	private static final ApplySetPoint.Ability.Watt SETPOINT_ONEPHASE = new ApplySetPoint.Ability.Watt(THREE_PHASE,
			1380, 3680);

	@Test
	void testRunUsesEshModeWhenEnoughTimeRemains() {
		final var event = new EvseSmartUserEvent(5_000, NOW.plus(2, HOURS), CLOCK, KEY);
		final var context = createRunContext(Mode.SURPLUS, SETPOINT_ONEPHASE);
		final var completed = new AtomicBoolean(false);

		event.run(context, () -> completed.set(true));
		event.trackChargedEnergy(1_000, FunctionUtils::doNothing);

		assertEquals(1_000, event.getAlreadyChargedWh());
		assertEquals(4_000, event.getRemainingWhToCharge());
		assertEquals(Mode.SURPLUS, context.getModeToApply());
		assertFalse(completed.get());
	}

	@Test
	void testRunForcesChargingWhenNotEnoughTimeRemains() {
		final var event = new EvseSmartUserEvent(5_000, NOW.plusSeconds(1_800), CLOCK, KEY);
		final var context = createRunContext(Mode.SURPLUS, SETPOINT_ONEPHASE);
		final var completed = new AtomicBoolean(false);

		event.run(context, () -> completed.set(true));
		event.trackChargedEnergy(500, FunctionUtils::doNothing);

		assertEquals(Mode.FORCE, context.getModeToApply());
		assertFalse(completed.get());
	}

	@Test
	void testRunCompletesEventWhenTargetIsReached() {
		final var event = new EvseSmartUserEvent(1_000, NOW.plusSeconds(3_600), CLOCK, KEY);
		final var context = createRunContext(Mode.SURPLUS, SETPOINT_ONEPHASE);
		final var completed = new AtomicBoolean(false);

		event.trackChargedEnergy(1_000, () -> completed.set(true));
		event.run(context, () -> completed.set(true));

		assertEquals(1_000, event.getAlreadyChargedWh());
		assertEquals(0, event.getRemainingWhToCharge());
		assertNull(context.getModeToApply());
		assertTrue(completed.get());
	}

	@Test
	void testExecutionRequiresConnectedVehicle() {
		final var event = new EvseSmartUserEvent(1_000, NOW.plusSeconds(3_600), CLOCK, KEY);

		assertTrue(event.isExecutionPossible(createRunContext(Mode.SURPLUS, SETPOINT_ONEPHASE, true)));
		assertFalse(event.isExecutionPossible(createRunContext(Mode.SURPLUS, SETPOINT_ONEPHASE, false)));
	}

	@Test
	void testCreatesApiPayload() {
		final var end = NOW.plus(2, HOURS);
		final var event = new EvseSmartUserEvent(1_000, end, CLOCK, KEY);
		event.run(createRunContext(Mode.FORCE, SETPOINT_ONEPHASE), FunctionUtils::doNothing);
		event.trackChargedEnergy(100, FunctionUtils::doNothing);

		assertEquals(new OneTasksEvseApiPayload.Smart(1_000, 100, end.atZone(CLOCK.getZone())),
				event.createOneTasksEvseApiPayload());
	}

	private static EvseUserEventManager.RunContext createRunContext(Mode eshMode, ApplySetPoint.Ability ability) {
		return createRunContext(eshMode, ability, true);
	}

	private static EvseUserEventManager.RunContext createRunContext(Mode eshMode, ApplySetPoint.Ability ability,
			boolean isEvConnected) {
		return new EvseUserEventManager.RunContext(eshMode, Mode.SURPLUS, ability, isEvConnected);
	}

}
