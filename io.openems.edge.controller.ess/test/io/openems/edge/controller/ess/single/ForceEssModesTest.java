package io.openems.edge.controller.ess.single;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.openems.edge.ess.controller.api.EssController.Limit;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.test.DummyHybridEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ForceEssModesTest {

	@Test
	void shouldIdentifyForceModes() {
		assertTrue(ForceEssModes.isMode(EssMode.FORCE_CHARGE));
		assertTrue(ForceEssModes.isMode(EssMode.FORCE_DISCHARGE));
		assertFalse(ForceEssModes.isMode(EssMode.BALANCING));
		assertFalse(ForceEssModes.isMode(EssMode.ZERO));
	}

	@Test
	void shouldResolveSetPointForSymmetricEss() {
		final var ess = new DummyManagedSymmetricEss("ess0");
		final var powerFlow = new PowerFlow();

		assertEquals(new PowerFlow.SetPoint(EssMode.FORCE_CHARGE, -3000),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, 3000, ess, powerFlow));
		assertEquals(new PowerFlow.SetPoint(EssMode.FORCE_DISCHARGE, 2500),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_DISCHARGE, 2500, ess, powerFlow));
		assertNull(ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, null, ess, powerFlow));
		assertNull(ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, -100, ess, powerFlow));
	}

	@Test
	void shouldConvertDcSetPointToAcForHybridEss() {
		// PV = max(0, essActivePower(500) - dcDischargePower(-1500)) = 2000 W
		final var hybridEss = new DummyHybridEss("ess0")//
				.withActivePower(500)//
				.withDcDischargePower(-1500);
		final var powerFlow = new PowerFlow();

		// FORCE_CHARGE 3000 W DC -> AC = 2000 + (-3000) = -1000 W
		assertEquals(new PowerFlow.SetPoint(EssMode.FORCE_CHARGE, -1000),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, 3000, hybridEss, powerFlow));

		// FORCE_DISCHARGE 2500 W DC -> AC = 2000 + 2500 = 4500 W
		assertEquals(new PowerFlow.SetPoint(EssMode.FORCE_DISCHARGE, 4500),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_DISCHARGE, 2500, hybridEss, powerFlow));
	}

	@Test
	void shouldReturnNullForHybridEssWhenChannelsMissing() {
		final var hybridEss = new DummyHybridEss("ess0");
		final var powerFlow = new PowerFlow();

		assertNull(ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, 3000, hybridEss, powerFlow));
	}

	@Test
	void shouldApplyLimitsAndReportLimitingMode() {
		final var ess = new DummyManagedSymmetricEss("ess0");
		final var powerFlow = new PowerFlow()//
				.withLimit(EssMode.FUSE_PROTECTION, new Limit.GreaterOrEquals(-10_000))//
				.withLimit(EssMode.GRID_SELL_LIMIT, new Limit.LessOrEquals(8_000));

		assertEquals(new PowerFlow.SetPoint(EssMode.FUSE_PROTECTION, -10_000),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_CHARGE, 2_000_000, ess, powerFlow));
		assertEquals(new PowerFlow.SetPoint(EssMode.GRID_SELL_LIMIT, 8_000),
				ForceEssModes.resolveSetPoint(EssMode.FORCE_DISCHARGE, 50_000, ess, powerFlow));
	}
}
