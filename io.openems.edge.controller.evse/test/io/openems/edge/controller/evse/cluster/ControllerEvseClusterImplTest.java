package io.openems.edge.controller.evse.cluster;

import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static io.openems.edge.controller.evse.TestUtils.generateClusterSut;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.temporal.ChronoUnit;
import java.util.function.IntConsumer;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.FunctionUtils;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.evse.single.EvseSingleState;
import io.openems.edge.controller.evse.single.LogVerbosity;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.userevent.EvseManualUserEvent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.common.ApplySetPoint;
import io.openems.edge.evse.api.electricvehicle.Profile.ElectricVehicleAbilities;
import io.openems.edge.meter.api.ElectricityMeter;

class ControllerEvseClusterImplTest {

	@Test
	void test() throws Exception {
		final var sut = generateClusterSut(FunctionUtils::doNothing, c -> c //
				.setMode(Mode.FORCE) //
				.setManualEnergySessionLimit(1500) //
				.setLogVerbosity(LogVerbosity.DEBUG_LOG));
		final var clock = sut.clock();
		final var singleSut = sut.singles()[0];
		final var single = singleSut.ctrlSingle();
		final var chargePoint = singleSut.chargePoint();
		final var initialChargeSession = single.getChargeSessionManager().getCurrentSession();
		final IntConsumer assertSetPoint = value -> assertEquals(value,
				chargePoint.getLastChargePointActions().applySetPoint().value());

		singleSut.chargePoint().withChargePointAbilities(ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
				.setIsEvConnected(false) //
				.setIsReadyForCharging(false) //
				.build());
		singleSut.electricVehicle().withElectricVehicleAbilities(ElectricVehicleAbilities.create() //
				.setCanInterrupt(true) //
				.setSinglePhaseLimitInMilliAmpere(6000, 32000) //
				.setThreePhaseLimitInMilliAmpere(6000, 16000) //
				.build());

		sut.test() //
				.next(new TestCase("Force Next EvseSingleState.UNDEFINED (but not called)") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE, EvseSingleState.UNDEFINED)) //
				.next(new TestCase("EV_NOT_CONNECTED") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_NOT_CONNECTED));

		singleSut.chargePoint().withChargePointAbilities(ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
				.setIsEvConnected(false) //
				.setIsReadyForCharging(false) //
				.build());

		sut.test() //
				.next(new TestCase("EV_NOT_CONNECTED") //
						.timeleap(clock, 1, ChronoUnit.SECONDS)
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000)) // minimum
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_NOT_CONNECTED)); //

		singleSut.chargePoint().withChargePointAbilities(ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
				.setIsEvConnected(true) //
				.setIsReadyForCharging(true) //
				.build());

		sut.test() //
				.next(new TestCase("EV_NOT_CONNECTED transition") //
						.timeleap(clock, 1, ChronoUnit.SECONDS)
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000)) // minimum
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_NOT_CONNECTED)) //
				.next(new TestCase("UNDEFINED") //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000))
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE, EvseSingleState.UNDEFINED)) //
				.next(new TestCase("EV_CONNECTED") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> {
							assertSetPoint.accept(6000); // minimum
							assertNotSame(initialChargeSession, single.getChargeSessionManager().getCurrentSession());
						}) //
						.input(chargePoint.id(), EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, true) //
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_CONNECTED)) //
				.next(new TestCase("EV_CONNECTED because no power") //
						.timeleap(clock, 20, ChronoUnit.SECONDS)
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000)) //
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_CONNECTED)) //
				.next(new TestCase("Add power consumption") //
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 4123)) //
				.next(new TestCase("CHARGING start") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(10187))
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE, EvseSingleState.CHARGING)) //
				.next(new TestCase("CHARGING rising") //
						.timeleap(clock, 1, ChronoUnit.SECONDS)
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(10493)) // rising
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE, EvseSingleState.CHARGING)) //
				.next(new TestCase("CHARGING finished") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 0) //
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY, 0)) //
				.next(new TestCase("CHARGING fill History...") //
						.timeleap(clock, 1, ChronoUnit.SECONDS), 350) //
				.next(new TestCase("FINISHED_EV_STOP") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000)) // -> set minimum
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_PRODUCTION_ENERGY, 1500) //
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.FINISHED_EV_STOP)) //
				.next(new TestCase("FINISHED_EV_STOP but again charging") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 4123) //
						.output(single.id(), ControllerEvseSingle.ChannelId.SESSION_ENERGY, 1500)) //
				.next(new TestCase("CHARGING") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6000))) //
				.next(new TestCase("CHARGING") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(6181))) // rising
				.next(new TestCase("CHARGING") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.input(single.id(), ControllerEvseSingle.ChannelId.SESSION_ENERGY, 1500) // actually apply
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE, EvseSingleState.CHARGING)) //
				.next(new TestCase("FINISHED_ENERGY_SESSION_LIMIT") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(0)) // -> set zero
						.output(single.id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.FINISHED_ENERGY_SESSION_LIMIT)) //
		;

		// Debug-Log
		assertNull(sut.cluster().debugLog());
		assertEquals("Mode:Zero|FinishedEnergySessionLimit", single.debugLog());

		sut.test().deactivate();
	}

	@Test
	void testManualEventIsApplied() throws Exception {
		final var jsCalendar = """
				[
				  {
				    "@type": "Task",
				    "uid": "00000000-0000-0000-0000-000000000001",
				    "start": "2020-01-01T10:00:00",
				    "duration": "PT1H",
				    "recurrenceRules":[
					  {
					    "frequency":"daily"
					  }
				    ],
				    "openems.io:payload": {
				      "class": "Manual",
				      "mode": "FORCE"
				    }
				  }
				]""";

		final var sut = generateClusterSut(FunctionUtils::doNothing, c -> c //
				.setMode(Mode.ZERO) //
				.setLogVerbosity(LogVerbosity.DEBUG_LOG) //
				.setJsCalendar(jsCalendar));
		final var singleSut = sut.singles()[0];
		final var single = singleSut.ctrlSingle();

		singleSut.chargePoint() //
				.withChargePointAbilities(ChargePointAbilities.create() //
						.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 32000)) //
						.setIsEvConnected(true) //
						.setIsReadyForCharging(true) //
						.build());
		singleSut.electricVehicle().withElectricVehicleAbilities(ElectricVehicleAbilities.create() //
				.setCanInterrupt(true) //
				.setSinglePhaseLimitInMilliAmpere(6000, 32000) //
				.setThreePhaseLimitInMilliAmpere(6000, 16000) //
				.build());

		final var eventManager = single.getUserEventManager();
		eventManager.setEvseState(
				new EvseUserEventManager.EvseState(true, single.getChargeSessionManager().getCurrentSession()));
		eventManager.updateSchedule().join();

		assertNull(eventManager.getActiveEvent(), "There should be no active event at 00:00");

		sut.test() //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> {
							sut.clock().leap(10, ChronoUnit.HOURS);
							final var event = assertInstanceOf(EvseManualUserEvent.class,
									eventManager.getActiveEvent());
							assertEquals(Mode.FORCE, event.getMode());
						}) //
						.input(singleSut.chargePoint().id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 1000) //
						.output(single.id(), ControllerEvseSingle.ChannelId.ACTUAL_MODE, Mode.FORCE)) //
				.next(new TestCase() //
						.onBeforeProcessImage(() -> sut.clock().leap(2, ChronoUnit.HOURS)) //
						.input(singleSut.chargePoint().id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 1000) //
						.output(single.id(), ControllerEvseSingle.ChannelId.ACTUAL_MODE, Mode.ZERO)) //
				.deactivate();
	}

	@Test
	void testSurplusEssHasPriorityRuntimeModification() throws Exception {
		final var sut = generateClusterSut(c -> c //
				.setSurplusEssHasPriority(false), //
				c -> c //
						.setMode(Mode.SURPLUS) //
						.setLogVerbosity(LogVerbosity.NONE));
		final var clock = sut.clock();
		final var singleSut = sut.singles()[0];
		final var chargePoint = singleSut.chargePoint();
		final IntConsumer assertSetPoint = value -> assertEquals(value,
				chargePoint.getLastChargePointActions().applySetPoint().value());

		chargePoint.withChargePointAbilities(ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)) //
				.setIsEvConnected(true) //
				.setIsReadyForCharging(true) //
				.build());
		singleSut.electricVehicle().withElectricVehicleAbilities(ElectricVehicleAbilities.create() //
				.setCanInterrupt(true) //
				.setSinglePhaseLimitInMilliAmpere(6000, 32000) //
				.setThreePhaseLimitInMilliAmpere(6000, 16000) //
				.build());

		// Reach CHARGING state with full surplus (15 kW) and surplusEssHasPriority =
		// false
		sut.test() //
				.next(new TestCase("UNDEFINED") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.input("_sum", Sum.ChannelId.ESS_SOC, 80) //
						.input("_sum", Sum.ChannelId.ESS_DISCHARGE_POWER, -10000) //
						.input("_sum", Sum.ChannelId.GRID_ACTIVE_POWER, -5000) //
						.input(chargePoint.id(), EvseChargePoint.ChannelId.IS_READY_FOR_CHARGING, true)) //
				.next(new TestCase("EV_CONNECTED") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output(singleSut.ctrlSingle().id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.EV_CONNECTED)) //
				.next(new TestCase("Add power consumption after initial charge delay") //
						.timeleap(clock, 20, ChronoUnit.SECONDS) //
						.input(chargePoint.id(), ElectricityMeter.ChannelId.ACTIVE_POWER, 4140)) //
				.next(new TestCase("Enter CHARGING") //
						.timeleap(clock, 1, ChronoUnit.SECONDS) //
						.output(singleSut.ctrlSingle().id(), ControllerEvseSingle.ChannelId.STATE_MACHINE,
								EvseSingleState.CHARGING)) //
				.next(new TestCase("Ramp up to 16 A with ESS priority disabled") //
						.timeleap(clock, 60, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(16000)));

		// Enable surplusEssHasPriority via OSGi Deactivate/Activate lifecycle: excess
		// drops to 4140 - (-5000) - 200 = 8940 W -> 12957 mA
		sut.test() //
				.deactivate() //
				.activate(MyConfig.create() //
						.setId("ctrlEvseCluster0") //
						.setDistributionStrategy(DistributionStrategy.EQUAL_POWER) //
						.setSurplusEssHasPriority(true) //
						.setCtrlIds("ctrlEvseSingle0") //
						.setLogVerbosity(io.openems.edge.controller.evse.cluster.LogVerbosity.NONE) //
						.build()) //
				.next(new TestCase("Initial cycle after reactivating with ESS priority enabled") //
						.timeleap(clock, 1, ChronoUnit.SECONDS)) //
				.next(new TestCase("Reduced set-point after enabling ESS priority") //
						.timeleap(clock, 60, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(12957)));

		// Disable surplusEssHasPriority again via OSGi Deactivate/Activate: excess
		// returns to 19140 W -> ramps back up to 16 A
		sut.test() //
				.deactivate() //
				.activate(MyConfig.create() //
						.setId("ctrlEvseCluster0") //
						.setDistributionStrategy(DistributionStrategy.EQUAL_POWER) //
						.setSurplusEssHasPriority(false) //
						.setCtrlIds("ctrlEvseSingle0") //
						.setLogVerbosity(io.openems.edge.controller.evse.cluster.LogVerbosity.NONE) //
						.build()) //
				.next(new TestCase("Initial cycle after reactivating with ESS priority disabled") //
						.timeleap(clock, 1, ChronoUnit.SECONDS)) //
				.next(new TestCase("Full set-point restored after disabling ESS priority") //
						.timeleap(clock, 60, ChronoUnit.SECONDS) //
						.onAfterControllersCallbacks(() -> assertSetPoint.accept(16000))) //
				.deactivate();
	}
}
