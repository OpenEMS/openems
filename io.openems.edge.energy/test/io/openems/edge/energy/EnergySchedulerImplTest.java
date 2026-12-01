package io.openems.edge.energy;

import static io.openems.common.jscalendar.JSCalendar.RecurrenceFrequency.DAILY;
import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.common.utils.DateUtils.roundDownToQuarter;
import static io.openems.common.utils.ReflectionUtils.getValueViaReflection;
import static io.openems.edge.energy.EnergySchedulerTestUtils.dummyEssFixActivePower;
import static io.openems.edge.energy.EnergySchedulerTestUtils.dummyEssLimitTotalDischarge;
import static io.openems.edge.energy.EnergySchedulerTestUtils.dummyEssSingle;
import static io.openems.edge.energy.EnergySchedulerTestUtils.dummyEvseCluster;
import static io.openems.edge.energy.api.EnergyConstants.SUM_PRODUCTION;
import static io.openems.edge.energy.api.EnergyConstants.SUM_UNMANAGED_CONSUMPTION;
import static io.openems.edge.energy.api.Environment.PRODUCTION;
import static io.openems.edge.energy.api.LogVerbosity.TRACE;
import static io.openems.edge.energy.optimizer.TestData.CONSUMPTION_PREDICTION_QUARTERLY;
import static io.openems.edge.energy.optimizer.TestData.HOURLY_PRICES_SUMMER;
import static io.openems.edge.energy.optimizer.TestData.PRODUCTION_PREDICTION_QUARTERLY;
import static io.openems.edge.ess.controller.api.EssMode.CHARGE_FROM_GRID_25;
import static io.openems.edge.ess.controller.api.EssMode.DELAY_CHARGE;
import static io.openems.edge.ess.controller.api.EssMode.DELAY_DISCHARGE;
import static io.openems.edge.ess.controller.api.EssMode.DISCHARGE_CONSUMPTION;
import static java.time.temporal.ChronoUnit.DAYS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.type.ScheduleUpdate;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.meta.types.GridLimit;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;
import io.openems.edge.controller.ess.fixactivepower.enums.Mode;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.single.CombinedAbilities;
import io.openems.edge.controller.evse.single.EvseSingleState;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.energy.EnergySchedulerTestUtils.EssControllerEshConfig;
import io.openems.edge.energy.api.EnergySchedulable;
import io.openems.edge.energy.api.handler.OneMode;
import io.openems.edge.energy.optimizer.Optimizer;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.electricvehicle.Profile.ElectricVehicleAbilities;
import io.openems.edge.predictor.api.prediction.Prediction;
import io.openems.edge.predictor.api.test.DummyPredictor;
import io.openems.edge.predictor.api.test.DummyPredictorManager;
import io.openems.edge.scheduler.api.test.DummyScheduler;
import io.openems.edge.timedata.api.Timedata;
import io.openems.edge.timedata.test.DummyTimedata;
import io.openems.edge.timeofusetariff.test.DummyTariffManager;
import io.openems.edge.timeofusetariff.test.DummyTimeOfUseTariffProvider;

public class EnergySchedulerImplTest {

	@Test
	void test() throws Exception {
		create(createDummyClock());
	}

	@Test
	void shouldOnlyOptimizeActiveSchedulablesWithoutRebinding() throws Exception {
		final var sut = create(createDummyClock());
		final var schedulable = mock(EnergySchedulable.class);
		final var handler = new OneMode.Builder<Void, Void>("Controller.Dummy", "ctrlToggle0").build();
		when(schedulable.id()).thenReturn("ctrlToggle0");
		when(schedulable.getEnergyScheduleHandler()).thenReturn(handler);
		new ComponentTest(sut).addReference("addSchedulable", schedulable);

		final var inactiveContext = sut.buildGlobalOptimizationContext();
		assertFalse(inactiveContext.eshs().contains(handler));

		when(schedulable.isEnergySchedulingEnabled()).thenReturn(true);

		final var activeContext = sut.buildGlobalOptimizationContext();
		assertTrue(activeContext.eshs().contains(handler));
		assertEquals(inactiveContext.eshs().size() + 1, activeContext.eshs().size());
	}

	@Test
	void testDeactivate_shouldPublishInactiveScheduleUpdate_whenDeactivated() throws Exception {
		final var sut = create(createDummyClock());

		final var updateCounter = new AtomicInteger();
		final var latestUpdate = new AtomicReference<ScheduleUpdate>();

		sut.subscribeSchedule(update -> {
			updateCounter.incrementAndGet();
			latestUpdate.set(update);
		});

		// BehaviorSubject immediately publishes its current value on subscribe
		assertEquals(1, updateCounter.get());

		sut.deactivate();

		// Deactivation publishes another INACTIVE update
		assertEquals(2, updateCounter.get());

		final var actual = latestUpdate.get();

		assertEquals(ScheduleUpdate.OptimizationStatus.INACTIVE, actual.status());
		assertNull(actual.startedAt());
		assertNull(actual.reason());
	}

	/**
	 * Creates a {@link EnergySchedulerImplTest} instance.
	 * 
	 * @param clock a {@link Clock}
	 * @return the object
	 * @throws Exception on error
	 */
	public static EnergySchedulerImpl create(Clock clock) throws Exception {
		final var now = roundDownToQuarter(Instant.now(clock));
		final var midnight = now.truncatedTo(DAYS);
		final var componentManager = new DummyComponentManager(clock);
		final var sum = new DummySum() //
				.withEssCapacity(10000) //
				.withEssSoc(50);
		final var predictor0 = new DummyPredictor("predictor0", componentManager,
				Prediction.from(sum, SUM_PRODUCTION, midnight, PRODUCTION_PREDICTION_QUARTERLY), SUM_PRODUCTION);
		final var predictor1 = new DummyPredictor("predictor1", componentManager,
				Prediction.from(sum, SUM_UNMANAGED_CONSUMPTION, midnight, CONSUMPTION_PREDICTION_QUARTERLY),
				SUM_UNMANAGED_CONSUMPTION);
		final var timeOfUseTariff = DummyTimeOfUseTariffProvider.fromHourlyPrices(clock, HOURLY_PRICES_SUMMER);
		final var tariffManager = new DummyTariffManager() //
				.withTariffGridBuyProvider(timeOfUseTariff);

		final var sut = new EnergySchedulerImpl();
		new ComponentTest(sut) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("componentManager", componentManager) //
				.addReference("meta", new DummyMeta()//
						.withGridLimit(l -> l //
								.setGridBuyHardLimit(0) //
								.setGridBuySoftLimit(JSCalendar.Tasks.<GridLimit.Power>create(clock)//
										.add(t -> t//
												.setStart("08:00") //
												.setDuration(Duration.ofHours(12)) //
												.addRecurrenceRule(b -> b //
														.setFrequency(DAILY)) //
												.setPayload(new GridLimit.Power(2000))) //
										.add(t -> t//
												.setPayload(new GridLimit.Power(6000))) //
										.build()))) //
				.addReference("predictorManager", new DummyPredictorManager(predictor0, predictor1)) //
				.addReference("timedata", new DummyTimedata("timedata0")) //
				.addReference("tariffManager", tariffManager) //
				.addReference("scheduler", new DummyScheduler("scheduler0")) //
				.addReference("addSchedulable", dummyEssLimitTotalDischarge("ctrlLimitTotalDischarge0", 0)) //
				.addReference("addSchedulable",
						dummyEssFixActivePower("ctrlFixActivePower0", Mode.MANUAL_ON, -1000, null)) //
				.addReference("addSchedulable", dummyEssSingle("ctrlEssSingle0", //
						ImmutableList.of(//
								new EssControllerEshConfig("Controller.Ess.EmergencyCapacityReserve",
										"ctrlEmergencyCapacityReserve0",
										new io.openems.edge.controller.ess.emergencycapacityreserve.EnergyScheduler.Config(
												30, false))), //
						ImmutableList.of(//
								new EssControllerEshConfig("Controller.Symmetric.Balancing", "ctrlBalancing0", null),
								new EssControllerEshConfig("Controller.Ess.Time-Of-Use-Tariff", "ctrlTimeOfUseTariff0",
										ImmutableSet.of(DELAY_DISCHARGE, CHARGE_FROM_GRID_25))), //
						ImmutableSet.of(DELAY_CHARGE, DISCHARGE_CONSUMPTION))) //
				.addReference("addSchedulable",
						dummyEvseCluster("ctrlEvseCluster0", DistributionStrategy.EQUAL_POWER,
								ImmutableMap.<String, Params>builder() //
										.put("ctrlEvseSingle0",
												new Params("ctrlEvseSingle0", "evse0",
														io.openems.edge.controller.evse.single.Mode.FORCE, null,
														ChargeSession.create(clock), null,
														new io.openems.edge.controller.evse.single.Types.History(),
														EvseSingleState.UNDEFINED, null, //
														CombinedAbilities.createFrom(//
																ChargePointAbilities.create().build(),
																ElectricVehicleAbilities.create().build()) //
																.build(),
														EvseUserEventManager.empty()))
										.put("ctrlEvseSingle1",
												new Params("ctrlEvseSingle1", "evse1",
														io.openems.edge.controller.evse.single.Mode.FORCE, null,
														ChargeSession.create(clock), null,
														new io.openems.edge.controller.evse.single.Types.History(),
														EvseSingleState.UNDEFINED, null, //
														CombinedAbilities.createFrom(//
																ChargePointAbilities.create().build(),
																ElectricVehicleAbilities.create().build()) //
																.build(),
														EvseUserEventManager.empty()))
										.build())) //
				.addReference("sum", sum) //
				.activate(MyConfig.create() //
						.setId("_energy") //
						.setEnabled(false) //
						.setLogVerbosity(TRACE) //
						.setEnvironment(PRODUCTION) //
						.build()) //
				.next(new TestCase());
		return sut;
	}

	/**
	 * Gets the {@link Optimizer} via Java Reflection.
	 * 
	 * @param energyScheduler the {@link EnergySchedulerImpl}
	 * @return the object
	 * @throws Exception on error
	 */
	public static Optimizer getOptimizer(EnergySchedulerImpl energyScheduler) throws Exception {
		return getValueViaReflection(energyScheduler, "optimizer");
	}

	/**
	 * Gets the {@link Timedata} via Java Reflection.
	 * 
	 * @param energyScheduler the {@link EnergySchedulerImpl}
	 * @return the object
	 * @throws Exception on error
	 */
	public static DummyTimedata getTimedata(EnergySchedulerImpl energyScheduler) throws Exception {
		return getValueViaReflection(energyScheduler, "timedata");
	}
}
