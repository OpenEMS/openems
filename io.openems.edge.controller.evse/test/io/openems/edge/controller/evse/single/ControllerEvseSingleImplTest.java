package io.openems.edge.controller.evse.single;

import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static io.openems.edge.controller.evse.TestUtils.generateSingleSut;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.FunctionUtils;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.controller.evse.userevent.EvseManualUserEvent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.evse.api.chargepoint.Profile;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;
import io.openems.edge.evse.api.common.ApplySetPoint;

class ControllerEvseSingleImplTest {

	@Test
	void test() throws Exception {
		var sut = generateSingleSut(c -> c //
				.setLogVerbosity(LogVerbosity.DEBUG_LOG) //
				.setJsCalendar("""
						[{
						  "@type": "Task",
						  "updated": "2020-01-01T00:00:00Z",
						  "start": "2024-06-17T00:00:00",
						  "recurrenceRules": [
						    {
						      "frequency": "weekly",
						      "byDay": [
						        "sa",
						        "su"
						      ]
						    }
						  ],
						  "openems.io:payload": {
						    "class": "Manual",
						    "mode": "FORCE"
						  }
						}]"""));

		sut.test() //
				.next(new TestCase()) //
				.deactivate();

		final var ctrl = sut.ctrlSingle();
		assertEquals("Mode:Zero|Undefined", ctrl.debugLog());

		var params = sut.ctrlSingle().getParams();
		assertEquals("ctrlEvseSingle0", params.ctrlSingleId());
		assertEquals(Mode.MINIMUM, params.mode());
		assertNull(params.activePower());
		assertEquals(0, params.chargeSession().getChargedWh());
		assertEquals(10000, params.sessionEnergyLimit().intValue());
		assertEquals(0, params.history().streamAll().count());
		assertEquals(PhaseSwitching.DISABLE, params.phaseSwitching());
		assertFalse(params.history().getAppearsToBeFullyCharged());
		assertNull(params.externalLimits().minChargePower());
		assertNull(params.externalLimits().maxChargePower());
		assertNull(params.externalLimits().staticChargePower());
	}

	@Test
	void testRunAppliesExternalWriteChannels() throws Exception {
		var sut = generateSingleSut(FunctionUtils::doNothing);
		sut.ctrlSingle().getExternalMinChargePowerChannel().setNextWriteValue(6_000);
		sut.ctrlSingle().getExternalMaxChargePowerChannel().setNextWriteValue(10_000);
		sut.ctrlSingle().getExternalStaticChargePowerChannel().setNextWriteValue(8_000);

		assertNull(sut.ctrlSingle().getParams().externalLimits().staticChargePower());
		sut.ctrlSingle().run();

		var params = sut.ctrlSingle().getParams();

		assertEquals(6_000, params.externalLimits().minChargePower());
		assertEquals(10_000, params.externalLimits().maxChargePower());
		assertEquals(8_000, params.externalLimits().staticChargePower());
		assertEquals(6_000, sut.ctrlSingle().getExternalMinChargePowerChannel().getNextValue().get());
		assertEquals(10_000, sut.ctrlSingle().getExternalMaxChargePowerChannel().getNextValue().get());
		assertEquals(8_000, sut.ctrlSingle().getExternalStaticChargePowerChannel().getNextValue().get());

		assertEquals(8_000, sut.ctrlSingle().getParams().externalLimits().staticChargePower());

		sut.ctrlSingle().getExternalStaticChargePowerChannel().setNextWriteValue(null);
		assertEquals(8_000, sut.ctrlSingle().getParams().externalLimits().staticChargePower());
		sut.ctrlSingle().run();
		assertNull(sut.ctrlSingle().getParams().externalLimits().staticChargePower());

	}

	@Test
	void testJsCalendarTasksLoading() throws Exception {
		final var now = Instant.parse("2020-01-01T10:00:00+01:00");
		final var clock = Clock.fixed(now, ZoneId.of("Europe/Berlin"));
		final var forceEventId = UUID.fromString("00000000-0000-0000-0000-000000000001");
		final var minimumEventId = UUID.fromString("00000000-0000-0000-0000-000000000002");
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
				  },
				  {
				    "@type": "Task",
				    "uid": "00000000-0000-0000-0000-000000000002",
				    "start": "2020-01-01T12:00:00",
				    "duration": "PT1H",
				    "recurrenceRules":[
					  {
					    "frequency":"daily"
					  }
				    ],
				    "openems.io:payload": {
				      "class": "Manual",
				      "mode": "MINIMUM"
				    }
				  }
				]""";
		final var sut = generateSingleSut(clock, 0, c -> c.setJsCalendar(jsCalendar));

		try {
			final var manager = sut.ctrlSingle().getUserEventManager();
			manager.setEvseState(new EvseUserEventManager.EvseState(false,
					sut.ctrlSingle().getChargeSessionManager().getCurrentSession()));
			manager.updateSchedule().join();

			final var schedule = manager.getActiveSchedule();
			assertEquals(4, schedule.getEvents().size());
			assertEquals(Set.of(forceEventId, minimumEventId), schedule.getEvents().stream() //
					.map(event -> event.getKey().storedEventId()) //
					.collect(toSet()));

			final var forceEvent = assertInstanceOf(EvseManualUserEvent.class,
					schedule.getEventAtTime(clock.instant()));
			assertEquals(forceEventId, forceEvent.getKey().storedEventId());
			assertEquals(Mode.FORCE, forceEvent.getMode());

			final var minimumEvent = assertInstanceOf(EvseManualUserEvent.class,
					schedule.getEventAtTime(clock.instant().plus(Duration.ofHours(2))));
			assertEquals(minimumEventId, minimumEvent.getKey().storedEventId());
			assertEquals(Mode.MINIMUM, minimumEvent.getMode());
		} finally {
			sut.test().deactivate();
		}
	}

	@Test
	void testHistoryStoresAppliedSetPointInWatt() {
		var sut = generateSingleSut(c -> c //
				.setLogVerbosity(LogVerbosity.DEBUG_LOG));
		sut.chargePoint().withActivePower(321);

		var abilities = ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)) //
				.setIsReadyForCharging(true) //
				.build();
		var actions = ChargePointActions.from(abilities) //
				.setApplySetPointInMilliAmpere(6000) //
				.setIdealSetPointInWatt(7000) //
				.build();

		sut.ctrlSingle().addHistoryEntry(actions);

		var lastEntry = sut.ctrlSingle().getParams().history().getLastEntry();
		assertEquals(4140, lastEntry.getValue().setPoint());
		assertEquals(Integer.valueOf(321), lastEntry.getValue().activePower());
	}

	@Test
	void testDoesNotApplyActionsWhenChargePointIsReadOnly() {
		final var sut = generateSingleSut(FunctionUtils::doNothing);
		final var abilities = Profile.ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)) //
				.setIsEvConnected(false) //
				.build();
		final var actions = Profile.ChargePointActions.from(abilities) //
				.setApplySetPointInMilliAmpere(6000) //
				.build();

		sut.ctrlSingle().apply(Mode.ZERO, actions);
		sut.chargePoint().withIsReadOnly(true);
		sut.ctrlSingle().apply(Mode.FORCE, actions);

		assertEquals(Mode.FORCE.getValue(),
				sut.ctrlSingle().channel(ControllerEvseSingle.ChannelId.ACTUAL_MODE).getNextValue().get());
		assertEquals(EvseSingleState.EV_NOT_CONNECTED.getValue(),
				sut.ctrlSingle().channel(ControllerEvseSingle.ChannelId.STATE_MACHINE).getNextValue().get());

		assertNull(sut.chargePoint().getLastChargePointActions());
	}
}
