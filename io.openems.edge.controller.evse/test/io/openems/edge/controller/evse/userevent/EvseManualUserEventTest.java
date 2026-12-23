package io.openems.edge.controller.evse.userevent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZonedDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;

class EvseManualUserEventTest {

	private static final EvseManualUserEvent.Key KEY = new EvseManualUserEvent.Key(UUID.randomUUID(),
			ZonedDateTime.parse("2025-01-01T12:00:00Z"));

	@Test
	void testRunAppliesConfiguredMode() {
		final var event = new EvseManualUserEvent(Mode.FORCE, KEY);
		final var context = createRunContext(true);

		event.run(context, () -> {
			throw new AssertionError("Manual event must not complete from run()");
		});

		assertSame(KEY, event.getKey());
		assertEquals(Mode.FORCE, context.getModeToApply());
	}

	@Test
	void testExecutionRequiresConnectedVehicle() {
		final var event = new EvseManualUserEvent(Mode.FORCE, KEY);

		assertTrue(event.isExecutionPossible(createRunContext(true)));
		assertFalse(event.isExecutionPossible(createRunContext(false)));
	}

	@Test
	void testCreatesManualApiPayload() {
		final var event = new EvseManualUserEvent(Mode.MINIMUM, KEY);

		assertEquals(new OneTasksEvseApiPayload.Manual(Mode.MINIMUM), event.createOneTasksEvseApiPayload());
	}

	private static EvseUserEventManager.RunContext createRunContext(boolean isEvConnected) {
		return new EvseUserEventManager.RunContext(Mode.SURPLUS, Mode.SURPLUS, 0, null, isEvConnected);
	}
}
