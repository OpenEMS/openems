package io.openems.edge.controller.ess.ripplecontrolreceiver;

import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiverImpl.calculateEssLimit;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiverImpl.calculateGridFeedInLimit;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiverImpl.feedInLimitFromMetaLimits;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.NO_RESTRICTION;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.SIXTY_PERCENT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.THIRTY_PERCENT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.ZERO_PERCENT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.getRestrictionLevelByPriority;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.meta.GridFeedInLimitationType;
import io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiverImpl.EssLimitInput;

class TestStatic {

	@Test
	void testFeedInLimitFromMetaLimits() {
		assertEquals(OptionalInt.empty(),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.DYNAMIC_LIMITATION, new Value<Integer>(null, null)));
		assertEquals(OptionalInt.empty(),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.NO_LIMITATION, new Value<Integer>(null, 0)));
		assertEquals(OptionalInt.empty(),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.UNDEFINED, new Value<Integer>(null, 0)));
		assertEquals(OptionalInt.empty(),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.NO_LIMITATION, new Value<Integer>(null, 6000)));
		assertEquals(OptionalInt.empty(),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.UNDEFINED, new Value<Integer>(null, 6000)));

		assertEquals(OptionalInt.of(6000),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.DYNAMIC_LIMITATION, new Value<Integer>(null, 6000)));
		assertEquals(OptionalInt.of(0),
				feedInLimitFromMetaLimits(GridFeedInLimitationType.DYNAMIC_LIMITATION, new Value<Integer>(null, 0)));

	}

	@Test
	void testGetRestrictionLevelByPriority() {

		assertEquals(NO_RESTRICTION, getRestrictionLevelByPriority(false, false, false));

		assertEquals(ZERO_PERCENT, getRestrictionLevelByPriority(true, true, true));
		assertEquals(ZERO_PERCENT, getRestrictionLevelByPriority(true, true, false));
		assertEquals(ZERO_PERCENT, getRestrictionLevelByPriority(true, false, true));

		assertEquals(THIRTY_PERCENT, getRestrictionLevelByPriority(false, true, true));
		assertEquals(THIRTY_PERCENT, getRestrictionLevelByPriority(false, true, false));

		assertEquals(SIXTY_PERCENT, getRestrictionLevelByPriority(false, false, true));
	}

	@Test
	void testCalculateGridFeedInLimit() {
		// Installed PV peak power of _meta is the reference
		assertEquals(Integer.valueOf(36_000), calculateGridFeedInLimit(THIRTY_PERCENT, 120_000, 100_000));
		assertEquals(Integer.valueOf(72_000), calculateGridFeedInLimit(SIXTY_PERCENT, 120_000, null));
		assertEquals(Integer.valueOf(0), calculateGridFeedInLimit(ZERO_PERCENT, 120_000, 100_000));

		// Fallback: MaxApparentPower of the Ess
		assertEquals(Integer.valueOf(30_000), calculateGridFeedInLimit(THIRTY_PERCENT, null, 100_000));
		assertEquals(Integer.valueOf(30_000), calculateGridFeedInLimit(THIRTY_PERCENT, 0, 100_000));

		// No restriction or no reference
		assertNull(calculateGridFeedInLimit(NO_RESTRICTION, 120_000, 100_000));
		assertNull(calculateGridFeedInLimit(THIRTY_PERCENT, null, null));
	}

	@Test
	void testCalculateEssLimit() {
		// At the grid connection point: consumption 30 kW + 36 kW
		assertEquals(66_000, calculateEssLimit(new EssLimitInput(36_000, 100_000, 50_000, -20_000, null)));

		// Without Ess or grid power: limit the Ess output itself
		assertEquals(36_000, calculateEssLimit(new EssLimitInput(36_000, 100_000, null, -20_000, null)));
		assertEquals(36_000, calculateEssLimit(new EssLimitInput(36_000, 100_000, 50_000, null, null)));

		// A weaker limit is relaxed by 2 % of MaxApparentPower per Cycle
		assertEquals(58_000, calculateEssLimit(new EssLimitInput(36_000, 100_000, 50_000, 10_000, 56_000)));

		// A stricter limit applies immediately
		assertEquals(0, calculateEssLimit(new EssLimitInput(0, 100_000, 50_000, -50_000, 36_000)));

		// Never a negative limit, i.e. no charging from grid
		assertEquals(0, calculateEssLimit(new EssLimitInput(0, 100_000, 50_000, -80_000, null)));
	}
}
