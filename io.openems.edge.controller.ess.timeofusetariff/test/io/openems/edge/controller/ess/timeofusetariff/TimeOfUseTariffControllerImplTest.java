package io.openems.edge.controller.ess.timeofusetariff;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.controller.ess.timeofusetariff.ControlMode.CHARGE_CONSUMPTION;
import static io.openems.edge.controller.ess.timeofusetariff.Mode.AUTOMATIC;
import static io.openems.edge.controller.ess.timeofusetariff.StateMachine.BALANCING;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static io.openems.edge.energy.api.simulation.periods.PeriodDuration.QUARTER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.google.common.collect.ImmutableSortedMap;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;
import io.openems.edge.controller.ess.gridoptimizedcharge.ControllerEssGridOptimizedCharge;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.ess.api.SymmetricEss;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.test.DummyHybridEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.timedata.api.Timedata;
import io.openems.edge.timedata.test.DummyTimedata;
import io.openems.edge.timeofusetariff.test.DummyTariffGridSellProvider;
import io.openems.edge.timeofusetariff.test.DummyTariffManager;
import io.openems.edge.timeofusetariff.test.DummyTimeOfUseTariffProvider;

public class TimeOfUseTariffControllerImplTest {

	@Test
	public void test() throws Exception {
		final var clock = createDummyClock();
		create(//
				clock, //
				new DummyManagedSymmetricEss("ess0") //
						.withSoc(60) //
						.withCapacity(10000), //
				new DummyTimedata("timedata0")) //
				.deactivate();
	}

	@Test
	void shouldYieldRegulationAndSchedulingWhileSuspended() throws Exception {
		final var ess = spy(new DummyManagedSymmetricEss("ess0").withSoc(60).withCapacity(10000));
		final var sut = create(createDummyClock(), ess, new DummyTimedata("timedata0"));
		final var gridOptimizedCharge = mock(ControllerEssGridOptimizedCharge.class);
		new ControllerTest(sut)//
				.addReference("bindCtrlGridOptimizedCharge", gridOptimizedCharge);
		final var handler = sut.getEnergyScheduleHandler();
		final var reschedules = new AtomicInteger();
		handler.setOnRescheduleCallback((_, mode) -> {
			assertSame(OPTIMIZE_CURRENT_PERIOD, mode);
			reschedules.incrementAndGet();
		});
		clearInvocations(ess);

		sut.disableRun();
		sut.run();

		assertFalse(sut.isEnergySchedulingEnabled());
		assertSame(handler, sut.getEnergyScheduleHandler());
		assertEquals(0, reschedules.get());
		verify(ess, never()).setActivePowerEqualsWithFilter(any());
		verify(gridOptimizedCharge, never()).setRunEnabledByTimeOfUse(anyBoolean());

		new ControllerTest(sut).addReference("updatedCtrlGridOptimizedCharge", gridOptimizedCharge);
		assertEquals(0, reschedules.get());

		sut.enableRun();
		sut.run();

		assertTrue(sut.isEnergySchedulingEnabled());
		assertEquals(0, reschedules.get());
		new ControllerTest(sut).addReference("updatedCtrlGridOptimizedCharge", gridOptimizedCharge);
		assertEquals(1, reschedules.get());
		verify(ess).setActivePowerEqualsWithFilter(any());
		verify(gridOptimizedCharge).setRunEnabledByTimeOfUse(false);
		verify(gridOptimizedCharge, never()).enableRun();
		verify(gridOptimizedCharge, never()).disableRun();
	}

	@Test
	void shouldReleaseOnlyLegacyGridOptimizedChargeGate_whenDeactivatedWhileSuspended() throws Exception {
		final var sut = create(createDummyClock(), new DummyManagedSymmetricEss("ess0").withSoc(60).withCapacity(10000),
				new DummyTimedata("timedata0"));
		final var gridOptimizedCharge = mock(ControllerEssGridOptimizedCharge.class);
		final var test = new ControllerTest(sut)//
				.addReference("bindCtrlGridOptimizedCharge", gridOptimizedCharge);

		sut.disableRun();
		test.deactivate();

		verify(gridOptimizedCharge).setRunEnabledByTimeOfUse(true);
		verify(gridOptimizedCharge, never()).enableRun();
	}

	@Test
	void shouldKeepLegacyRegulationInBetaWithoutActiveSingleController() throws Exception {
		final var ess = spy(new DummyManagedSymmetricEss("ess0").withSoc(60).withCapacity(10000));
		final var sut = create(createDummyClock(), ess, new DummyTimedata("timedata0"));
		new ControllerTest(sut)//
				.addReference("meta", new DummyMeta().withEnvironment(Environment.BETA));
		clearInvocations(ess);

		sut.run();

		assertTrue(sut.isEnergySchedulingEnabled());
		verify(ess).setActivePowerEqualsWithFilter(any());
	}

	@ParameterizedTest
	@CsvSource({ //
			"STABLE, AUTOMATIC, BALANCING, 0, DELAY_DISCHARGE", //
			"BETA, AUTOMATIC, BALANCING, 0, DELAY_DISCHARGE", //
			"STABLE, MANUAL, BALANCING, 2000, BALANCING", //
			"BETA, MANUAL, BALANCING, 2000, BALANCING", //
			"STABLE, MANUAL, DELAY_DISCHARGE, 0, DELAY_DISCHARGE", //
			"BETA, MANUAL, DELAY_DISCHARGE, 0, DELAY_DISCHARGE", //
			"STABLE, OFF, BALANCING, , BALANCING", //
			"BETA, OFF, BALANCING, , BALANCING" //
	})
	void testRun_shouldKeepLegacyScheduleAndManualControl_whenRunEnabled(Environment environment, Mode mode,
			StateMachine manualMode, Integer expectedSetPoint, StateMachine expectedState) throws Exception {
		final var base = DummyGlobalOptimizationContext.fromHandlers();
		final var ess = spy(new DummyManagedSymmetricEss("ess0").withSoc(50).withCapacity(20000).withActivePower(0)
				.withAllowedChargePower(-10000));
		final var sut = create(base.clock(), ess, new DummyTimedata("timedata0"));
		final var gridOptimizedCharge = mock(ControllerEssGridOptimizedCharge.class);
		when(gridOptimizedCharge.getMode()).thenReturn(io.openems.edge.controller.ess.gridoptimizedcharge.Mode.OFF);
		new ControllerTest(sut)//
				.addReference("bindCtrlGridOptimizedCharge", gridOptimizedCharge)//
				.addReference("meta", new DummyMeta().withEnvironment(environment).withGridLimit(
						limit -> limit.setGridBuyHardLimit(40000).setGridSellHardLimit(15000).setFuseCurrent(100)))//
				.addReference("sum", new DummySum().withGridActivePower(2000).withProductionActivePower(1000))//
				.modified(MyConfig.create().setId("ctrl0").setEnabled(true).setEssId("ess0").setMode(mode)
						.setManualMode(manualMode).setControlMode(CHARGE_CONSUMPTION).build());
		final var handler = sut.getEnergyScheduleHandler();
		handler.initialize(DummyGlobalOptimizationContext.fromHandlers(handler));
		handler.applySchedule(ImmutableSortedMap.of(base.startTime(), new DifferentModes.Period.Transition(QUARTER,
				1 /* DELAY_DISCHARGE */, null, null, null, base.ess().currentEnergy())));
		clearInvocations(ess, gridOptimizedCharge);

		sut.run();

		assertTrue(sut.isEnergySchedulingEnabled());
		assertEquals(expectedState, sut.getStateMachineChannel().getNextValue().asEnum());
		verify(ess).setActivePowerEqualsWithFilter(expectedSetPoint);
		verify(gridOptimizedCharge).setRunEnabledByTimeOfUse(mode == Mode.OFF);
	}

	@ParameterizedTest
	@CsvSource({ //
			"DELAY_DISCHARGE, 0, 0", //
			"DELAY_DISCHARGE, -3000, -3000", //
			"CHARGE_FROM_GRID_25, 0, -2500", //
			"CHARGE_FROM_GRID_25, -5000, -5000", //
			"CHARGE_FROM_GRID_50, 0, -5000", //
			"CHARGE_FROM_GRID_75, 0, -7500", //
			"CHARGE_FROM_GRID_100, 0, -10000" //
	})
	void testGetSetPoint_shouldReturnCorrectSetpointsWithoutWritingToEss_whenRunDisabled(EssMode mode, int gridPower,
			int expected) throws Exception {
		final var ess = spy(new DummyManagedSymmetricEss("ess0").withSoc(50).withCapacity(20000).withActivePower(0)
				.withAllowedChargePower(-10000));
		final var sut = create(createDummyClock(), ess, new DummyTimedata("timedata0"));
		final var meta = spy(new DummyMeta());
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(true);
		new ControllerTest(sut)//
				.addReference("meta", meta)//
				.addReference("sum", new DummySum().withGridActivePower(gridPower));
		clearInvocations(ess);
		sut.disableRun();
		sut.run();

		assertEquals(expected, sut.getSetPoint(mode, null));
		sut.run();
		assertEquals(mode == EssMode.DELAY_DISCHARGE ? StateMachine.DELAY_DISCHARGE : StateMachine.CHARGE_GRID,
				sut.getStateMachineChannel().getNextValue().asEnum());
		sut.run();
		assertEquals(BALANCING, sut.getStateMachineChannel().getNextValue().asEnum());
		verify(ess, never()).setActivePowerEqualsWithFilter(any());
	}

	@ParameterizedTest
	@CsvSource({ //
			"DELAY_DISCHARGE, 3000, 2000", //
			"DELAY_DISCHARGE, -1000, -1000", //
			"CHARGE_FROM_GRID_25, 3000, -500", //
			"CHARGE_FROM_GRID_100, 3000, -8000" //
	})
	void testGetSetPoint_shouldReturnCorrectSetPoints_whenHybridEss(EssMode mode, int gridPower, int expected)
			throws Exception {
		final var ess = new DummyHybridEss("ess0").withSoc(50).withCapacity(20000).withActivePower(0)
				.withDcDischargePower(-2000).withAllowedChargePower(-10000);
		final var sut = create(createDummyClock(), ess, new DummyTimedata("timedata0"));
		final var meta = spy(new DummyMeta());
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(true);
		new ControllerTest(sut)//
				.addReference("meta", meta)//
				.addReference("sum", new DummySum().withGridActivePower(gridPower));
		sut.disableRun();

		assertEquals(expected, sut.getSetPoint(mode, null));
	}

	@ParameterizedTest
	@CsvSource({ //
			"98, 1500, -10000", //
			"99, 1500, 1500", //
			"100, -3000, -3000" //
	})
	void testGetSetPoint_shouldStopChargeFromGrid_whenAtSocCeiling(int soc, int gridPower, int expected)
			throws Exception {
		final var ess = new DummyManagedSymmetricEss("ess0").withSoc(soc).withCapacity(20000).withActivePower(0)
				.withAllowedChargePower(-10000);
		final var sut = create(createDummyClock(), ess, new DummyTimedata("timedata0"));
		final var meta = spy(new DummyMeta());
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(true);
		new ControllerTest(sut)//
				.addReference("meta", meta)//
				.addReference("sum", new DummySum().withGridActivePower(gridPower));
		sut.disableRun();

		assertEquals(expected, sut.getSetPoint(EssMode.CHARGE_FROM_GRID_100, null));
	}

	@ParameterizedTest
	@EnumSource(value = EssMode.class, names = { "DELAY_DISCHARGE", "CHARGE_FROM_GRID_50" })
	void testGetSetPoint_shouldReturnNull_whenChannelDataMissing(EssMode mode) throws Exception {
		final var sut = create(createDummyClock(), new DummyManagedSymmetricEss("ess0"),
				new DummyTimedata("timedata0"));
		final var meta = spy(new DummyMeta());
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(true);
		new ControllerTest(sut).addReference("meta", meta);
		sut.disableRun();

		assertNull(sut.getSetPoint(mode, null));
	}

	@ParameterizedTest
	@CsvSource({ //
			"true, AUTOMATIC, DELAY_DISCHARGE, false, true, false", //
			"true, AUTOMATIC, DELAY_DISCHARGE, true, true, false", //
			"true, AUTOMATIC, CHARGE_CONSUMPTION, false, true, false", //
			"true, AUTOMATIC, CHARGE_CONSUMPTION, true, true, true", //
			"true, AUTOMATIC, DISCHARGE_TO_GRID, true, true, true", //
			"true, OFF, CHARGE_CONSUMPTION, true, false, false", //
			"false, AUTOMATIC, CHARGE_CONSUMPTION, true, false, false" //
	})
	void testGetEssModes_shouldOnlyReturnModesAllowedByConfigurationAndChargeFromGridPermission(boolean enabled,
			Mode mode, ControlMode controlMode, boolean gridAllowed, boolean delayAllowed, boolean chargeAllowed)
			throws Exception {
		final var sut = create(createDummyClock(), new DummyManagedSymmetricEss("ess0").withSoc(50).withCapacity(20000)
				.withActivePower(0).withAllowedChargePower(-10000), new DummyTimedata("timedata0"));
		final var meta = spy(new DummyMeta());
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(gridAllowed);
		new ControllerTest(sut)//
				.addReference("meta", meta)//
				.addReference("sum", new DummySum().withGridActivePower(2000))//
				.modified(MyConfig.create().setId("ctrl0").setEnabled(enabled).setEssId("ess0").setMode(mode)
						.setControlMode(controlMode).build());
		sut.disableRun();
		final var handler = sut.buildSetPointControllerEnergyScheduleHandler(null);
		assertEquals(delayAllowed, sut.getEssModes().contains(EssMode.DELAY_DISCHARGE));
		assertEquals(delayAllowed, handler.getModesForOptimization().contains(EssMode.DELAY_DISCHARGE));
		assertEquals(delayAllowed ? 0 : null, sut.getSetPoint(EssMode.DELAY_DISCHARGE, null));
		for (var chargeMode : Set.of(EssMode.CHARGE_FROM_GRID_25, EssMode.CHARGE_FROM_GRID_50,
				EssMode.CHARGE_FROM_GRID_75, EssMode.CHARGE_FROM_GRID_100)) {
			assertEquals(chargeAllowed, sut.getEssModes().contains(chargeMode));
			assertEquals(chargeAllowed, handler.getModesForOptimization().contains(chargeMode));
			assertEquals(chargeAllowed, sut.getSetPoint(chargeMode, null) != null);
		}
		when(meta.getIsEssChargeFromGridAllowed()).thenReturn(false);
		assertFalse(sut.getEssModes().contains(EssMode.CHARGE_FROM_GRID_100));
		assertNull(sut.getSetPoint(EssMode.CHARGE_FROM_GRID_100, null));
	}

	/**
	 * Creates a {@link TimeOfUseTariffControllerImpl} instance.
	 *
	 * @param clock    a {@link Clock}
	 * @param ess      the {@link SymmetricEss}
	 * @param timedata the {@link Timedata}
	 * @return the object
	 * @throws Exception on error
	 */
	public static TimeOfUseTariffControllerImpl create(Clock clock, SymmetricEss ess, Timedata timedata)
			throws Exception {
		var componentManager = new DummyComponentManager(clock);
		var sum = new DummySum();
		var tariffManager = new DummyTariffManager()//
				.withTariffGridBuyProvider(DummyTimeOfUseTariffProvider.empty(clock))//
				.withTariffGridSellProvider(DummyTariffGridSellProvider.empty(clock));
		var sut = new TimeOfUseTariffControllerImpl();
		new ControllerTest(sut) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("componentManager", componentManager) //
				.addReference("timedata", timedata) //
				.addReference("tariffManager", tariffManager) //
				.addReference("sum", sum) //
				.addReference("ess", ess) //
				.addReference("meta", new DummyMeta())//
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setEnabled(true) //
						.setEssId("ess0") //
						.setMode(AUTOMATIC) //
						.setManualMode(BALANCING) //
						.setControlMode(CHARGE_CONSUMPTION) //
						.setEssMaxChargePower(5000) //
						.build()) //
				.next(new TestCase());
		return sut;
	}
}
