package io.openems.edge.common.meta.types;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.meta.types.GridLimit.GridBuyLimitReason.FUSE_PROTECTION;
import static io.openems.edge.common.meta.types.GridLimit.GridBuyLimitReason.SOFT_LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.edge.common.meta.types.GridLimit.ActiveGridBuyLimit;

class GridLimitTest {

	@Test
	void shouldFallbackToHardLimitWithBufferWhenPhaseValuesAreNull() {
		// 32 A -> hardLimit = 22170 W, hardLimitWithBuffer = 19170 W (min 3000 W
		// buffer)
		final var gridLimit = new GridLimit.Mutable().setFuseCurrent(32).toImmutable();

		assertEquals(new ActiveGridBuyLimit(19170, FUSE_PROTECTION),
				gridLimit.activeGridBuyLimit(5000, null, null, null));

		// Partial null phase values must also fall back instead of raising the limit
		assertEquals(new ActiveGridBuyLimit(19170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(7000, 2000, 0, null));
		assertEquals(new ActiveGridBuyLimit(19170, FUSE_PROTECTION),
				gridLimit.activeGridBuyLimit(5000, 5000, null, null));

		final var softGridLimit = new GridLimit.Mutable()//
				.setFuseCurrent(32)//
				.setStaticGridBuySoftLimit(4200)//
				.toImmutable();
		assertEquals(new ActiveGridBuyLimit(4200, SOFT_LIMIT), softGridLimit.activeGridBuyLimit(7000, 2000, 0, null));

		// 50 A -> hardLimit = 34641 W, 10% buffer = 3464 W -> 31177 W
		final var gridLimit50A = new GridLimit.Mutable().setFuseCurrent(50).toImmutable();
		assertEquals(31177, gridLimit50A.gridBuyHardLimitWithBuffer());
	}

	@Test
	void shouldReduceGridBuyLimitBasedOnMostLoadedPhase() {
		// 32 A -> hardLimitWithBuffer = 19170 W (6390 W/phase)
		final var gridLimit = new GridLimit.Mutable().setFuseCurrent(32).toImmutable();

		// 5000 W on L1, 0 W on L2/L3 -> 19170 - (15000 - 5000) = 9170 W
		assertEquals(new ActiveGridBuyLimit(9170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(5000, 5000, 0, 0));

		// 7000 W on L1, 0 W on L2/L3 -> 19170 - (21000 - 7000) = 5170 W (< 7000 W ->
		// triggers fuse protection)
		assertEquals(new ActiveGridBuyLimit(5170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(7000, 7000, 0, 0));

		// 8000 W on L1, -2000 W on L2/L3 (total 4000 W) -> 19170 - (24000 - 4000) =
		// -830 W
		assertEquals(new ActiveGridBuyLimit(-830, FUSE_PROTECTION),
				gridLimit.activeGridBuyLimit(4000, 8000, -2000, -2000));

		// Measurement skew where 3 * maxPhasePower < gridActivePower must not exceed
		// hardLimitWithBuffer or misclassify as SOFT_LIMIT
		assertEquals(new ActiveGridBuyLimit(19170, FUSE_PROTECTION),
				gridLimit.activeGridBuyLimit(6500, 2000, 2000, 2000));
	}

	@Test
	void shouldRespectStricterTotalSoftLimitWithoutOverReactingOnPhaseLoad() {
		// 32 A -> hardLimitWithBuffer = 19170 W; static soft limit = 4200 W
		final var gridLimit = new GridLimit.Mutable()//
				.setFuseCurrent(32)//
				.setStaticGridBuySoftLimit(4200)//
				.toImmutable();

		// Total soft limit = 4200 W; Phase limit = 19170 - (15000 - 5000) = 9170 W ->
		// SOFT_LIMIT
		assertEquals(new ActiveGridBuyLimit(4200, SOFT_LIMIT), gridLimit.activeGridBuyLimit(5000, 5000, 0, 0));

		// When L1 also exceeds phase fuse limit: Total = 4200 W, Phase = 19170 - (22500
		// - 7500) = 4170 W -> FUSE_PROTECTION
		assertEquals(new ActiveGridBuyLimit(4170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(7500, 7500, 0, 0));
	}

	@Test
	void shouldClampNegativeDynamicSoftLimitToZero() {
		final var clock = createDummyClock();
		final var tasks = JSCalendar.Tasks.<GridLimit.Power>create(clock)//
				.add(t -> t.setPayload(new GridLimit.Power(-2000)))//
				.build();
		final var gridLimit = new GridLimit.Mutable()//
				.setFuseCurrent(32)//
				.setGridBuySoftLimit(tasks)//
				.toImmutable();

		assertEquals(0, gridLimit.activeGridBuySoftLimit());
		assertEquals(new ActiveGridBuyLimit(0, SOFT_LIMIT), gridLimit.activeGridBuyLimit(5000, 5000, 0, 0));
	}

	@Test
	void shouldNotPushOtherPhaseBelowReverseFuseLimitUnderExtremeAsymmetry() {
		// 32 A -> hardLimitWithBuffer = 19170 W (6390 W/phase)
		final var gridLimit = new GridLimit.Mutable().setFuseCurrent(32).toImmutable();

		// L1 = +8000 W, L2 = -5500 W, L3 = 0 W (total 2500 W):
		// Full relief of L1 would need -2330 W total (pushing L2 to -7110 W < -6390 W).
		// Reverse headroom on L2 is only 3 * (6390 - 5500) = 2670 W -> stops at 2500 -
		// 2670 = -170 W.
		assertEquals(new ActiveGridBuyLimit(-170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(2500, 8000, -5500, 0));

		// L2 is already below -6390 W (-7000 W) while L1 = +8000 W (total 1000 W):
		// 0 W reverse headroom -> do not force extra discharge, and do not raise limit
		// above current grid (1000 W).
		assertEquals(new ActiveGridBuyLimit(1000, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(1000, 8000, -7000, 0));

		// L2 is already below -6390 W (-7000 W) while L1 = +6000 W (total -1000 W):
		// L1 buy limit (+170 W) is still preserved.
		assertEquals(new ActiveGridBuyLimit(170, FUSE_PROTECTION), gridLimit.activeGridBuyLimit(-1000, 6000, -7000, 0));

		// Total gridActivePower exceeds hardLimitWithBuffer while L3 is already below
		// -6390 W: reverse-fuse protection must win over the fallback soft limit
		assertEquals(new ActiveGridBuyLimit(23000, FUSE_PROTECTION),
				gridLimit.activeGridBuyLimit(23000, 15000, 15000, -7000));

		// Reverse-fuse protection must also take precedence over a stricter soft limit
		final var softGridLimit = new GridLimit.Mutable()//
				.setFuseCurrent(32)//
				.setStaticGridBuySoftLimit(4200)//
				.toImmutable();
		assertEquals(new ActiveGridBuyLimit(5000, FUSE_PROTECTION),
				softGridLimit.activeGridBuyLimit(5000, 10000, -7000, 2000));
		assertEquals(new ActiveGridBuyLimit(5000, FUSE_PROTECTION),
				softGridLimit.activeGridBuyLimit(5000, 6000, -7000, 6000));
	}
}
