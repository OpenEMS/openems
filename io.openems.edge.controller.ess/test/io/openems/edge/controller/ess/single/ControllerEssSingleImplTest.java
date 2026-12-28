package io.openems.edge.controller.ess.single;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.test.TestUtils.withValue;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.type.UpdateComponentConfig;
import io.openems.edge.common.meta.GridFeedInLimitationType;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;
import io.openems.edge.common.user.User;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.controller.ess.single.EnergyScheduler.OptimizationContext;
import io.openems.edge.controller.ess.single.userevent.EssManualOneShotPayload;
import io.openems.edge.controller.ess.single.userevent.EssOneShotDirection;
import io.openems.edge.controller.ess.single.userevent.EssSmartOneShotPayload;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.EssRunControl;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ControllerEssSingleImplTest {

	private static final String ESS_ID = "ess0";

	private static final EssMode DUMMY_EXTERNAL_MODE = EssMode.EMERGENCY_CAPACITY_RESERVE;

	private static EssController.WithLimit<EmptyOptimizationContext, EmptyScheduleContext> dummyLimitController() {
		return new DummyLimitController(//
				"essController0", //
				ESS_ID, //
				EssMode.EMERGENCY_CAPACITY_RESERVE, //
				() -> new EssController.Limit.LessOrEquals(1000));
	}

	private static EssController.WithLimit<EmptyOptimizationContext, EmptyScheduleContext> dummyLimitController(//
			String id, EssMode mode, EssController.Limit limit) {
		return new DummyLimitController(//
				id, //
				ESS_ID, //
				mode, //
				() -> limit);
	}

	private static EssController.WithSetPoint<EmptyOptimizationContext, EmptyScheduleContext> dummySetPointControllerBalancing() {
		return new DummySetPointController<>(//
				"essControllerBalancing", //
				ESS_ID, //
				Set.of(EssMode.BALANCING), //
				(mode, _) -> {
					return switch (mode) {
					case EssMode.BALANCING -> 1000;
					default -> null;
					};
				}, //
				() -> EmptyOptimizationContext.INSTANCE);
	}

	private static EssController.WithSetPoint<EmptyOptimizationContext, EmptyScheduleContext> dummySetPointController(
			int setPoint) {

		return new DummySetPointController<>(//
				"essControllerDummy", //
				ESS_ID, //
				Set.of(DUMMY_EXTERNAL_MODE), //
				(mode, _) -> //
				mode == DUMMY_EXTERNAL_MODE ? setPoint : null, //
				() -> EmptyOptimizationContext.INSTANCE);
	}

	private static EssController.WithSetPoint<EmptyOptimizationContext, EmptyScheduleContext> dummySetPointControllerReturningNullFor(
			EssMode mode) {
		return new DummySetPointController<>(//
				"essControllerNull", //
				ESS_ID, //
				Set.of(mode), //
				(_, _) -> null, //
				() -> EmptyOptimizationContext.INSTANCE);
	}

	private static DummyMeta dummyMetaWithBetaEnabled(int gridBuyLimit, int gridSellLimit) {
		return new DummyMeta()//
				.withGridLimit(l -> {
					l.setFuseCurrent(1000);
					l.setGridBuyHardLimit(gridBuyLimit + 6000);
					l.setGridBuyHardLimitWithBuffer(gridBuyLimit);
					l.setGridSellHardLimitWithBuffer(gridSellLimit);
				})//
				.withEnvironment(Environment.BETA);
	}

	private static DifferentModes.Period<EssMode, OptimizationContext> createPeriod(ControllerEssSingleImpl sut,
			EssMode mode) {
		final var context = EssControllerOptimizationContext.from(DummyGlobalOptimizationContext.fromHandlers());
		final var config = sut.buildEnergySchedulerConfig(context);
		return new DifferentModes.Period<>(//
				PeriodDuration.QUARTER, //
				mode, //
				null, //
				null, //
				OptimizationContext.from(context, config), //
				null, //
				8000);
	}

	@Nested
	class TriggerRescheduleTest {

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenLimitControllerIsBound() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("bindLimitController", dummyLimitController());

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::bindLimitController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenLimitControllerUpdated() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var ctrl = dummyLimitController();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.addReference("bindLimitController", ctrl)//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("updatedLimitController", ctrl);

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::updatedLimitController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenLimitControllerIsUnbound() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var ctrl = dummyLimitController();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.addReference("bindLimitController", ctrl)//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("unbindLimitController", ctrl);

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::unbindLimitController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenSetPointControllerIsBound() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("bindSetPointController", dummySetPointControllerBalancing());

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::bindSetPointController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenSetPointControllerUpdated() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var ctrl = dummySetPointControllerBalancing();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.addReference("bindSetPointController", ctrl)//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("updatedSetPointController", ctrl);

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::updatedSetPointController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldTriggerReschedule_whenSetPointControllerIsUnbound() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var ctrl = dummySetPointControllerBalancing();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.addReference("bindSetPointController", ctrl)//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("unbindSetPointController", ctrl);

			verify(eshMock).triggerReschedule(//
					"ControllerEssSingleImpl::unbindSetPointController()", OPTIMIZE_CURRENT_PERIOD);
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldNotTriggerReschedule_whenInactive() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);
			final var limitCtrl = dummyLimitController();
			final var setPointCtrl = dummySetPointControllerBalancing();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta",
							dummyMetaWithBetaEnabled(40000, 15000).withEnvironment(Environment.STABLE))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			sut.setEnergyScheduleHandlerForTest(eshMock);
			test.addReference("bindLimitController", limitCtrl);
			test.addReference("updatedLimitController", limitCtrl);
			test.addReference("unbindLimitController", limitCtrl);
			test.addReference("bindSetPointController", setPointCtrl);
			test.addReference("updatedSetPointController", setPointCtrl);
			test.addReference("unbindSetPointController", setPointCtrl);
			test.modified(MyConfig.create().build());

			verify(eshMock, never()).triggerReschedule(any(), any());
		}
	}

	@Nested
	class UpdateBetaStateTest {

		@Test
		void shouldDisableRun_whenLimitControllerIsBoundInBeta() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummyLimitController());
			test.addReference("bindRunController", controller);

			verify(controller).disableRun();
			verify(controller, never()).enableRun();
		}

		@Test
		void shouldNotDisableRun_whenLimitControllerIsBoundInStable() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000)//
							.withEnvironment(Environment.STABLE))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummyLimitController());
			test.addReference("bindRunController", controller);

			verify(controller, never()).disableRun();
		}

		@Test
		void shouldEnableRun_whenLimitControllerIsUnboundInBeta() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummyLimitController());
			test.addReference("bindRunController", controller);
			test.addReference("unbindRunController", controller);

			verify(controller).enableRun();
		}

		@Test
		void shouldDisableRun_whenSetPointControllerIsBoundInBeta() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummySetPointControllerBalancing());
			test.addReference("bindRunController", controller);

			verify(controller).disableRun();
			verify(controller, never()).enableRun();
		}

		@Test
		void shouldNotDisableRun_whenSetPointControllerIsBoundInStable() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000)//
							.withEnvironment(Environment.STABLE))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummySetPointControllerBalancing());
			test.addReference("bindRunController", controller);

			verify(controller, never()).disableRun();
		}

		@Test
		void shouldEnableRun_whenSetPointControllerIsUnboundInBeta() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummySetPointControllerBalancing());
			test.addReference("bindRunController", controller);
			test.addReference("unbindRunController", controller);

			verify(controller).enableRun();
		}

		@Test
		void shouldDisableAllBoundControllers_whenSwitchToBeta() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var meta = dummyMetaWithBetaEnabled(40000, 15000)//
					.withEnvironment(Environment.STABLE);
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", meta)//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var limitController = spy(dummyLimitController());
			final var setPointController = spy(dummySetPointControllerBalancing());
			final var legacyController = mock(EssRunControl.class);
			test.addReference("bindRunController", limitController);
			test.addReference("bindRunController", setPointController);
			test.addReference("bindRunController", legacyController);

			verify(limitController, never()).disableRun();
			verify(setPointController, never()).disableRun();
			verify(legacyController, never()).disableRun();
			assertFalse(sut.isEnergySchedulingEnabled());
			final var handler = sut.getEnergyScheduleHandler();
			final var reschedules = new AtomicInteger();
			((EshWithDifferentModes<?, ?, ?>) handler).setOnRescheduleCallback((_, mode) -> {
				assertSame(OPTIMIZE_CURRENT_PERIOD, mode);
				reschedules.incrementAndGet();
			});

			test.addReference("updatedMeta", meta.withEnvironment(Environment.BETA));

			verify(limitController).disableRun();
			verify(setPointController).disableRun();
			verify(legacyController).disableRun();
			assertTrue(sut.isEnergySchedulingEnabled());
			assertSame(handler, sut.getEnergyScheduleHandler());
			assertEquals(1, reschedules.get());

			test.addReference("updatedMeta", meta.withEnvironment(Environment.STABLE));

			verify(limitController).enableRun();
			verify(setPointController).enableRun();
			verify(legacyController).enableRun();
			assertFalse(sut.isEnergySchedulingEnabled());
			assertEquals(2, reschedules.get());
		}

		@Test
		void shouldEnableAllBoundControllers_whenSwitchBackToStable() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", meta)//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.activate(MyConfig.create()//
							.build());

			final var controller = spy(dummyLimitController());
			test.addReference("bindRunController", controller);
			verify(controller).disableRun();

			test.addReference("updatedMeta", meta.withEnvironment(Environment.STABLE));

			verify(controller).enableRun();
		}

		@Test
		void shouldSuspendAndResumeLegacyControllers_whenSingleIsEnabledAndDisabled() throws Exception {
			final var sut = new ControllerEssSingleImpl();
			final var limitController = spy(dummyLimitController());
			final var setPointController = spy(dummySetPointControllerBalancing());
			final var legacyController = mock(EssRunControl.class);
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", new DummyComponentManager())//
					.addReference("sum", new DummySum())//
					.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
					.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
					.addReference("bindRunController", limitController)//
					.addReference("bindRunController", setPointController)//
					.addReference("bindRunController", legacyController)//
					.activate(MyConfig.create().setEnabled(false).build());

			assertFalse(sut.isEnergySchedulingEnabled());
			verify(limitController, never()).disableRun();
			verify(setPointController, never()).disableRun();
			verify(legacyController, never()).disableRun();

			test.modified(MyConfig.create().build());

			assertTrue(sut.isEnergySchedulingEnabled());
			verify(limitController).disableRun();
			verify(setPointController).disableRun();
			verify(legacyController).disableRun();

			test.modified(MyConfig.create().setEnabled(false).build());

			assertFalse(sut.isEnergySchedulingEnabled());
			verify(limitController).enableRun();
			verify(setPointController).enableRun();
			verify(legacyController).enableRun();

			test.modified(MyConfig.create().build()).deactivate();

			assertFalse(sut.isEnergySchedulingEnabled());
			verify(limitController, times(2)).enableRun();
			verify(setPointController, times(2)).enableRun();
			verify(legacyController, times(2)).enableRun();
		}
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldClampSetPoint_whenLimitControllerRestrictsPower() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var limitController = dummyLimitController(//
				"essControllerLimit", //
				EssMode.GRID_SELL_LIMIT, //
				new EssController.Limit.LessOrEquals(500));
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum()//
						.withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindLimitController", limitController)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(2000))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 500));

		verify(essSpy).setActivePowerLessOrEquals(500);
		verify(essSpy).setActivePowerEqualsWithFilter(500);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyAllLimits_whenControllersProvideDifferentBounds() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var limitControllerA = dummyLimitController(//
				"essControllerLimitA", //
				EssMode.GRID_SELL_LIMIT, //
				new EssController.Limit.LessOrEquals(500));
		final var limitControllerB = dummyLimitController(//
				"essControllerLimitB", //
				EssMode.GRID_BUY_LIMIT, //
				new EssController.Limit.GreaterOrEquals(-1000));
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum()//
						.withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindLimitController", limitControllerA)//
				.addReference("bindLimitController", limitControllerB)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(-3000))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.BALANCING));

		test.next(new TestCase());

		verify(essSpy).setActivePowerLessOrEquals(500);
		verify(essSpy).setActivePowerGreaterOrEquals(-1000);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldClampChargingPower_whenGridBuyLimitIsReached() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum()//
						.withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(820, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(-3000))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FUSE_PROTECTION)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -820));
		verify(essSpy).setActivePowerEqualsWithFilter(-820);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldUseGridBuyLimitMode_whenStricterSoftLimitIsReached() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var meta = new DummyMeta()//
				.withEnvironment(Environment.BETA)//
				.withGridLimit(l -> l//
						.setFuseCurrent(32)//
						.setStaticGridBuySoftLimit(820));
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", meta)//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(-3000))//
				.activate(MyConfig.create().build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.GRID_BUY_LIMIT)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -820));
		verify(essSpy).setActivePowerEqualsWithFilter(-820);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldClampDischargingPower_whenGridSellLimitIsReached() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum()//
						.withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 2440))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(5000))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.GRID_SELL_LIMIT)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 2440));
		verify(essSpy).setActivePowerEqualsWithFilter(2440);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyInternalMode_whenScheduleSelectsZero() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);

		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod())//
				.thenReturn(createPeriod(sut, EssMode.ZERO));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.ZERO)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 0));

		verify(essSpy).setActivePowerEqualsWithFilter(0);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyExternalSetPoint_whenScheduledControllerProvidesValue() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);

		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod())//
				.thenReturn(createPeriod(sut, EssMode.BALANCING));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

		verify(essSpy).setActivePowerEqualsWithFilter(1000);
	}

	@SuppressWarnings("unchecked")
	@ParameterizedTest
	@CsvSource({ //
			"STABLE, true", //
			"BETA, false" //
	})
	void shouldNotSetEssSetPoint_whenInactive(Environment environment, boolean enabled) throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID).withActivePower(0));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000).withEnvironment(environment))//
				.addReference("ess", essSpy)//
				.addReference("bindLimitController", dummyLimitController())//
				.addReference("bindSetPointController", dummySetPointController(2000))//
				.activate(MyConfig.create().setEnabled(enabled).build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase());

		verify(essSpy, never()).setActivePowerEqualsWithFilter(anyInt());
		verify(essSpy, never()).setActivePowerLessOrEquals(anyInt());
		verify(essSpy, never()).setActivePowerGreaterOrEquals(anyInt());
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyManualMode_whenScheduleRequestsDifferentMode() throws Exception {
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID).withActivePower(0))//
				.addReference("bindSetPointController", dummySetPointController(2000))//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create()//
						.setModeSelectionStrategy(ModeSelectionStrategy.MANUAL)//
						.setManualMode(EssModeConfig.BALANCING)//
						.build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, DUMMY_EXTERNAL_MODE)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyDefaultMode_whenScheduledControllerIsUnbound() throws Exception {
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var controller = dummySetPointController(2000);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID).withActivePower(0))//
				.addReference("bindSetPointController", controller)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create().build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, DUMMY_EXTERNAL_MODE)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 2000));

		test.addReference("unbindSetPointController", controller);

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, DUMMY_EXTERNAL_MODE)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyDefaultMode_whenNoSetPointForMode() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointControllerReturningNullFor(DUMMY_EXTERNAL_MODE))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
		verify(essSpy).setActivePowerEqualsWithFilter(1000);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldApplyDefaultMode_whenNoCurrentPeriod() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dummySetPointController(-3000))//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(null);

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
		verify(essSpy).setActivePowerEqualsWithFilter(1000);
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldOnlySetModeChannelToUndefined_whenNoSetPointForDefaultMode() throws Exception {
		final var essSpy = spy(new DummyManagedSymmetricEss(ESS_ID));
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", dummyMetaWithBetaEnabled(40000, 15000))//
				.addReference("ess", essSpy)//
				.activate(MyConfig.create()//
						.build());

		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(null);

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.UNDEFINED)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, null));
		verify(essSpy, never()).setActivePowerEqualsWithFilter(anyInt());
	}

	@ParameterizedTest
	@CsvSource({ //
			"false, false, false", //
			"false, false, true", //
			"false, true, false", //
			"false, true, true", //
			"true, false, false", //
			"true, false, true", //
			"true, true, false", //
			"true, true, true" //
	})
	void shouldOptimizeGridSellOnlyWhenEnabledAndRespectDischargePermissions(boolean gridSellOptimization,
			boolean globalDischarge, boolean localDischarge) throws Exception {
		final var meta = spy(dummyMetaWithBetaEnabled(40000, 15000));
		when(meta.getIsEssDischargeToGridAllowed()).thenReturn(globalDischarge);
		final var sut = new ControllerEssSingleImpl();
		new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum())//
				.addReference("bindMeta", meta)//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID))//
				.activate(MyConfig.create()//
						.setGridSellOptimization(gridSellOptimization)//
						.setDischargeToGridEnabled(localDischarge)//
						.build());

		final var modes = sut.buildEnergySchedulerConfig(null).internalModesForOptimization();
		assertEquals(gridSellOptimization, modes.contains(EssMode.DELAY_CHARGE));
		assertEquals(gridSellOptimization, modes.contains(EssMode.DISCHARGE_CONSUMPTION));
		assertEquals(gridSellOptimization && globalDischarge && localDischarge,
				modes.contains(EssMode.DISCHARGE_TO_GRID));
	}

	@SuppressWarnings("unchecked")
	@ParameterizedTest
	@ValueSource(strings = { "updatedSetPointController", "updatedMeta" })
	void shouldRefreshAvailableExternalModesWithoutRebindingProvider(String updateCallback) throws Exception {
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var meta = dummyMetaWithBetaEnabled(40000, 15000);
		final var modes = EnumSet.noneOf(EssMode.class);
		final var provider = new DummySetPointController<>("essControllerDummy", ESS_ID, modes, (_, _) -> -2500,
				() -> EmptyOptimizationContext.INSTANCE);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", meta)//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID).withActivePower(0))//
				.addReference("bindSetPointController", provider)//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create().build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, DUMMY_EXTERNAL_MODE));

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

		modes.add(DUMMY_EXTERNAL_MODE);
		test.addReference(updateCallback, updateCallback.equals("updatedMeta") ? meta : provider);
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, DUMMY_EXTERNAL_MODE)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -2500));

		modes.clear();
		test.addReference(updateCallback, updateCallback.equals("updatedMeta") ? meta : provider);
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
		test.deactivate();
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldEnforceUpdatedPermissions_whenDischargeToGridIsSelected() throws Exception {
		final var mode = EssMode.DISCHARGE_TO_GRID;
		final var meta = spy(dummyMetaWithBetaEnabled(40000, 15000));
		when(meta.getIsEssDischargeToGridAllowed()).thenReturn(true);
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", meta)//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID)//
						.withActivePower(0).withAllowedChargePower(-10000).withAllowedDischargePower(10000).withSoc(50))//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.activate(MyConfig.create()//
						.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
						.build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		final var period = createPeriod(sut, mode);
		when(eshMock.getCurrentPeriod()).thenReturn(period);

		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

		test.modified(MyConfig.create()//
				.setDischargeToGridEnabled(true)//
				.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
				.build());
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, mode)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 5000));

		when(meta.getIsEssDischargeToGridAllowed()).thenReturn(false);
		test.addReference("updatedMeta", meta);
		verify(eshMock).triggerReschedule("ControllerEssSingleImpl::updatedMeta()", OPTIMIZE_CURRENT_PERIOD);
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

		when(meta.getIsEssDischargeToGridAllowed()).thenReturn(true);
		test.addReference("updatedMeta", meta);
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, mode)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 5000));

		test.modified(MyConfig.create().build());
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, mode)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
	}

	@SuppressWarnings("unchecked")
	@Test
	void shouldResolveDynamicModesAndTriggerReschedule_whenMetaChargeFromGridChannelChanges() throws Exception {
		final var meta = dummyMetaWithBetaEnabled(40000, 15000);
		final var sut = new ControllerEssSingleImpl();
		final var eshMock = mock(EshWithDifferentModes.class);
		final var dynamicToU = new DummySetPointController<>(//
				"ctrlToU0", //
				ESS_ID, //
				Set.of(EssMode.DELAY_DISCHARGE), //
				(mode, _) -> mode == EssMode.CHARGE_FROM_GRID_25 ? -2500 : 0, //
				() -> EmptyOptimizationContext.INSTANCE) {
			@Override
			public Set<EssMode> getEssModes() {
				return meta.getIsEssChargeFromGridAllowed() //
						? Set.of(EssMode.DELAY_DISCHARGE, EssMode.CHARGE_FROM_GRID_25) //
						: Set.of(EssMode.DELAY_DISCHARGE);
			}
		};
		final var test = new ControllerTest(sut)//
				.addReference("componentManager", new DummyComponentManager())//
				.addReference("sum", new DummySum().withGridActivePower(0))//
				.addReference("bindMeta", meta)//
				.addReference("ess", new DummyManagedSymmetricEss(ESS_ID).withActivePower(0))//
				.addReference("bindSetPointController", dummySetPointControllerBalancing())//
				.addReference("bindSetPointController", dynamicToU)//
				.activate(MyConfig.create()//
						.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
						.build());
		sut.setEnergyScheduleHandlerForTest(eshMock);
		when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.CHARGE_FROM_GRID_25));

		// Before Meta channel updates, CHARGE_FROM_GRID_25 is unavailable -> fallback
		// to BALANCING
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING));

		// Updating the Meta channel activates CHARGE_FROM_GRID_25 without rebinding
		// controllers
		meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
		meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();

		verify(eshMock).triggerReschedule("ControllerEssSingleImpl::onMetaPermissionChanged()",
				OPTIMIZE_CURRENT_PERIOD);
		test.next(new TestCase()//
				.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.CHARGE_FROM_GRID_25)//
				.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -2500));
		test.deactivate();
	}

	@Nested
	class OneShotUserEventTest {

		private static String jsCalendarWithOneShot(java.time.Clock clock, EssOneShotDirection direction, int power,
				int targetSoc) {
			final var payload = new EssManualOneShotPayload(direction, power, targetSoc);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(UUID.randomUUID()) //
					.setStart(ZonedDateTime.now(clock).toLocalDateTime()) //
					.setDuration(Duration.ofHours(2)) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssManualOneShotPayload.KEY, payload,
							EssManualOneShotPayload.serializer())) //
					.build();
			return JSCalendar.Tasks.<StoredUserEvent.GenericPayload>empty(clock) //
					.withAddedTask(task) //
					.toJson(StoredUserEvent.GenericPayload.serializer()) //
					.toString();
		}

		private static String jsCalendarWithSmartOneShot(java.time.Clock clock, java.time.LocalDateTime start,
				Duration duration, int targetSoc) {
			final var payload = new EssSmartOneShotPayload(EssOneShotDirection.CHARGE, targetSoc);
			final var task = JSCalendar.Task.<StoredUserEvent.GenericPayload>create() //
					.setUid(UUID.randomUUID()) //
					.setStart(start) //
					.setDuration(duration) //
					.setPayload(StoredUserEvent.GenericPayload.byPayload(EssSmartOneShotPayload.KEY, payload,
							EssSmartOneShotPayload.serializer())) //
					.build();
			return JSCalendar.Tasks.<StoredUserEvent.GenericPayload>empty(clock) //
					.withAddedTask(task) //
					.toJson(StoredUserEvent.GenericPayload.serializer()) //
					.toString();
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldApplyManualOneShotChargeAndRemoveTaskWhenTargetSocReached() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = spy(new DummyComponentManager(clock));
			doNothing().when(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();

			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(50);
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.CHARGE, 3000, 80))//
							.build());
			sut.setEnergyScheduleHandlerForTest(eshMock);
			when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.BALANCING));

			// While SoC < targetSoc, FORCE_CHARGE overrides BALANCING with 3000 W
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FORCE_CHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -3000));
			verify(componentManager, never()).handleUpdateComponentConfigRequestGuarded(any(), any());

			// Once SoC reaches targetSoc, task is removed from OSGi config and controller
			// falls back to BALANCING
			ess.withSoc(80);
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

			verify(componentManager, times(1)).handleUpdateComponentConfigRequestGuarded(eq(User.INTERNAL),
					any(UpdateComponentConfig.Request.class));
			verify(eshMock).triggerReschedule("ControllerEssSingleImpl::onUserEventCompleted()",
					OPTIMIZE_CURRENT_PERIOD);
			test.deactivate();
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldFallBackToDefaultModeWhenScheduledModeIsStillForceChargeAfterEventCompleted() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = spy(new DummyComponentManager(clock));
			doNothing().when(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();

			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(50);
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setDefaultMode(DefaultEssMode.BALANCING)//
							.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.CHARGE, 3000, 80))//
							.build());
			sut.setEnergyScheduleHandlerForTest(eshMock);
			// Schedule still has FORCE_CHARGE for the current 15-minute period
			when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.FORCE_CHARGE));

			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, EssMode.FORCE_CHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FORCE_CHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -3000));

			// Target SoC reached while schedule still reports FORCE_CHARGE -> must fall
			// back
			// to defaultMode (BALANCING) immediately
			ess.withSoc(80);
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, EssMode.FORCE_CHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

			// Subsequent cycle without active event still falls back while schedule catches
			// up
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.SCHEDULED_MODE, EssMode.FORCE_CHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));

			test.deactivate();
		}

		@Test
		void shouldRemoveManualOneShotTaskWhenGridPermissionDisabled() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = spy(new DummyComponentManager(clock));
			doNothing().when(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			meta.getIsEssDischargeToGridAllowedChannel().setNextValue(true);
			meta.getIsEssDischargeToGridAllowedChannel().nextProcessImage();

			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(60);
			final var sut = new ControllerEssSingleImpl();

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.DISCHARGE, 2500, 20))//
							.build());

			// Grid discharge allowed -> runs FORCE_DISCHARGE
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FORCE_DISCHARGE)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 2500));
			verify(componentManager, never()).handleUpdateComponentConfigRequestNonGuarded(any(), any());

			// Disabling grid discharge permission removes the task and falls back to
			// BALANCING
			meta.getIsEssDischargeToGridAllowedChannel().setNextValue(false);
			meta.getIsEssDischargeToGridAllowedChannel().nextProcessImage();
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
			verify(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			test.deactivate();
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldRemoveSmartOneShotTaskWhenGridPermissionDisabled() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = spy(new DummyComponentManager(clock));
			doNothing().when(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();

			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(40);
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithSmartOneShot(clock, ZonedDateTime.now(clock).toLocalDateTime(),
									Duration.ofHours(2), 85))//
							.build());
			sut.setEnergyScheduleHandlerForTest(eshMock);
			when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.BALANCING));

			// Grid charge allowed -> task stays active
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
			verify(componentManager, never()).handleUpdateComponentConfigRequestNonGuarded(any(), any());

			// Disabling grid charge permission removes the smart one-shot task
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(false);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
			verify(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			test.deactivate();
		}

		@Test
		void shouldLimitForceChargeAndPeakShaveBasedOnMostLoadedPhase() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = new DummyComponentManager(clock);
			// 32 A -> hardLimit = 22170 W, hardLimitWithBuffer = 19170 W (6390 W/phase)
			final var meta = new DummyMeta()//
					.withEnvironment(Environment.BETA)//
					.withGridLimit(gl -> gl//
							.setFuseCurrent(32)//
							.setEssChargeFromGridAllowed(true));
			final var sum = new DummySum().withGridActivePower(6000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L1, 6000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L2, 0);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L3, 0);
			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(40);
			final var sut = new ControllerEssSingleImpl();

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", sum)//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.CHARGE, 10_000, 80))//
							.build());

			// 6000 W on L1 -> phase limit = 6000 * 3 - 19170 = -1170 W (instead of -13170 W
			// symmetrically)
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FUSE_PROTECTION)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -1170));

			// 7000 W on L1 -> phase limit = 7000 * 3 - 19170 = +1830 W (peak shaving
			// protects L1 fuse)
			sum.withGridActivePower(7000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L1, 7000);
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FUSE_PROTECTION)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1830));
			test.deactivate();
		}

		@Test
		void shouldPrioritizeGridSellLimitOverFuseProtection() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = new DummyComponentManager(clock);
			// 32 A -> hardLimitWithBuffer = 19170 W (6390 W/phase); dynamic feed-in limit =
			// 0 W
			final var meta = new DummyMeta()//
					.withEnvironment(Environment.BETA)//
					.withGridLimit(gl -> gl//
							.setFuseCurrent(32)//
							.setGridSellLimit(GridFeedInLimitationType.DYNAMIC_LIMITATION, 0)//
							.setEssDischargeToGridAllowed(true));
			// L1 = +8000 W, L2/L3 = -2000 W (total 4000 W) -> fuseLimit = -830 W ->
			// buySetPoint = 4830 W, gridSellLimit = 0 W -> sellSetPoint = 4000 W.
			// Grid-sell limit wins: effective buy limit is capped to 4000 W.
			final var sum = new DummySum().withGridActivePower(4000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L1, 8000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L2, -2000);
			withValue(sum, Sum.ChannelId.GRID_ACTIVE_POWER_L3, -2000);
			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(50);
			final var sut = new ControllerEssSingleImpl();

			// BALANCING wants 1000 W (< 4000 W) -> FUSE_PROTECTION raises discharge up to
			// 4000 W (0 W net feed-in), but stops at the grid-sell limit
			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", sum)//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.build());

			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FUSE_PROTECTION)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 4000));

			// FORCE_DISCHARGE wants 6000 W (> 4000 W) -> capped down to 4000 W by
			// GRID_SELL_LIMIT
			test.modified(MyConfig.create()//
					.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
					.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.DISCHARGE, 6000, 10))//
					.build());
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.GRID_SELL_LIMIT)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 4000));
			test.deactivate();
		}

		@Test
		void shouldReportFuseProtectionModeWhenForceChargeIsClamped() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = new DummyComponentManager(clock);
			final var meta = dummyMetaWithBetaEnabled(10_000, 15_000);
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();
			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(40);
			final var sut = new ControllerEssSingleImpl();

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithOneShot(clock, EssOneShotDirection.CHARGE, 2_000_000, 80))//
							.build());

			// Setpoint is clamped to hard grid buy limit (-10_000 W), so ACTUAL_MODE
			// reports FUSE_PROTECTION
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.FUSE_PROTECTION)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, -10_000));
			test.deactivate();
		}

		@SuppressWarnings("unchecked")
		@Test
		void shouldRunScheduledModeDuringSmartOneShotAndRemoveExpiredTask() throws Exception {
			final var clock = createDummyClock();
			final var componentManager = spy(new DummyComponentManager(clock));
			doNothing().when(componentManager).handleUpdateComponentConfigRequestNonGuarded(any(), any());
			final var meta = dummyMetaWithBetaEnabled(40000, 15000);
			meta.getIsEssChargeFromGridAllowedChannel().setNextValue(true);
			meta.getIsEssChargeFromGridAllowedChannel().nextProcessImage();

			final var ess = new DummyManagedSymmetricEss(ESS_ID)//
					.withActivePower(0)//
					.withSoc(40);
			final var sut = new ControllerEssSingleImpl();
			final var eshMock = mock(EshWithDifferentModes.class);

			final var test = new ControllerTest(sut)//
					.addReference("componentManager", componentManager)//
					.addReference("sum", new DummySum().withGridActivePower(0))//
					.addReference("bindMeta", meta)//
					.addReference("ess", ess)//
					.addReference("bindSetPointController", dummySetPointControllerBalancing())//
					.activate(MyConfig.create()//
							.setModeSelectionStrategy(ModeSelectionStrategy.AUTOMATIC)//
							.setJsCalendar(jsCalendarWithSmartOneShot(clock, ZonedDateTime.now(clock).toLocalDateTime(),
									Duration.ofHours(1), 85))//
							.build());
			sut.setEnergyScheduleHandlerForTest(eshMock);
			when(eshMock.getCurrentPeriod()).thenReturn(createPeriod(sut, EssMode.BALANCING));

			// While active, SmartOneShot does not override the scheduled mode
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
			verify(componentManager, never()).handleUpdateComponentConfigRequestGuarded(any(), any());

			// Once endTime has elapsed, expired task is removed from OSGi config
			clock.leap(1, java.time.temporal.ChronoUnit.HOURS);
			test.next(new TestCase()//
					.output(ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.BALANCING)//
					.output(ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, 1000));
			verify(componentManager, times(1)).handleUpdateComponentConfigRequestGuarded(eq(User.INTERNAL),
					any(UpdateComponentConfig.Request.class));
			test.deactivate();
		}
	}
}