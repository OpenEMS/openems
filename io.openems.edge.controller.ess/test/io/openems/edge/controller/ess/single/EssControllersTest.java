package io.openems.edge.controller.ess.single;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;

class EssControllersTest {

	@Test
	void testWithController_shouldMapSingleMode_whenWithLimitController() {
		final var sut = new EssControllers<>();
		final var controller = mockLimitController(EssMode.BALANCING);

		final var result = sut.withController(controller);

		assertSame(controller, result.getActiveController(EssMode.BALANCING));
		assertEquals(List.of(controller), result.getAllControllers());
	}

	@Test
	void testWithController_shouldMapAllModes_whenWithSetPointController() {
		final var sut = new EssControllers<>();
		final var controller = mockSetPointController(EssMode.BALANCING, EssMode.LIMIT_CHARGE);

		final var result = sut.withController(controller);

		assertSame(controller, result.getActiveController(EssMode.BALANCING));
		assertSame(controller, result.getActiveController(EssMode.LIMIT_CHARGE));
	}

	@Test
	void testWithController_shouldExcludeController_whenAnyModeAlreadyClaimed() {
		final var firstController = mockSetPointController(EssMode.BALANCING, EssMode.DELAY_DISCHARGE);
		final var secondController = mockSetPointController(EssMode.DELAY_DISCHARGE, EssMode.LIMIT_CHARGE);
		final var sut = new EssControllers<>() //
				.withController(firstController) //
				.withController(secondController);

		assertSame(firstController, sut.getActiveController(EssMode.BALANCING));
		assertSame(firstController, sut.getActiveController(EssMode.DELAY_DISCHARGE));
		assertNull(sut.getActiveController(EssMode.LIMIT_CHARGE));
		assertEquals(List.of(firstController, secondController), sut.getAllControllers());
	}

	@Test
	void testWithoutController_shouldPromoteBlockedController_whenClaimingControllerIsRemoved() {
		final var firstController = mockSetPointController(EssMode.BALANCING, EssMode.DELAY_DISCHARGE);
		final var secondController = mockSetPointController(EssMode.DELAY_DISCHARGE, EssMode.LIMIT_CHARGE);
		final var sut = new EssControllers<>() //
				.withController(firstController) //
				.withController(secondController) //
				.withoutController(firstController);

		assertNull(sut.getActiveController(EssMode.BALANCING));
		assertSame(secondController, sut.getActiveController(EssMode.DELAY_DISCHARGE));
		assertSame(secondController, sut.getActiveController(EssMode.LIMIT_CHARGE));
		assertEquals(List.of(secondController), sut.getAllControllers());
	}

	@Test
	void testGetActiveController_shouldReflectDynamicModeChanges() {
		final var controller = mockSetPointController(EssMode.DELAY_DISCHARGE);
		final var sut = new EssControllers<>().withController(controller);

		assertSame(controller, sut.getActiveController(EssMode.DELAY_DISCHARGE));
		assertNull(sut.getActiveController(EssMode.CHARGE_FROM_GRID_25));

		when(controller.getEssModes()).thenReturn(EnumSet.of(EssMode.DELAY_DISCHARGE, EssMode.CHARGE_FROM_GRID_25));

		assertSame(controller, sut.getActiveController(EssMode.CHARGE_FROM_GRID_25));
	}

	@Test
	void testWithController_originalInstanceRemainsUnchanged_whenAddingController() {
		final var sut = new EssControllers<>();
		final var controller = mockLimitController(EssMode.BALANCING);

		sut.withController(controller);

		assertTrue(sut.getAllControllers().isEmpty());
		assertNull(sut.getActiveController(EssMode.BALANCING));
	}

	private static EssController.WithLimit<?, ?> mockLimitController(EssMode mode) {
		final var controller = mock(EssController.WithLimit.class);
		when(controller.getEssMode()).thenReturn(mode);
		return controller;
	}

	private static EssController.WithSetPoint<?, ?> mockSetPointController(EssMode... modes) {
		final var controller = mock(EssController.WithSetPoint.class);
		final Set<EssMode> modeSet = modes.length == 0 //
				? EnumSet.noneOf(EssMode.class) //
				: EnumSet.of(modes[0], modes);
		when(controller.getEssModes()).thenReturn(modeSet);
		return controller;
	}
}