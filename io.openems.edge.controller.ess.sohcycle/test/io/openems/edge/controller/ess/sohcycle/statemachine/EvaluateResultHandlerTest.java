package io.openems.edge.controller.ess.sohcycle.statemachine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.test.TestUtils;
import io.openems.edge.controller.ess.sohcycle.Config;
import io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycle;
import io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycleImpl;
import io.openems.edge.controller.ess.sohcycle.MyConfig;
import io.openems.edge.controller.ess.sohcycle.Utils;
import io.openems.edge.ess.api.SymmetricEss;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class EvaluateResultHandlerTest {

	private static final String ESS_ID = "ess0";
	private static final String CONTROLLER_ID = "ctrl0";
	private static final int DEFAULT_MAX_APPARENT_POWER = 10_000;
	private static final int DEFAULT_CAPACITY = 10_000;

	private ControllerEssSohCycleImpl controller;
	private DummyManagedSymmetricEss ess;
	private Config config;
	private Clock clock;
	private Context context;

	@BeforeEach
	void setup() {
		this.controller = new ControllerEssSohCycleImpl();
		this.ess = new DummyManagedSymmetricEss(ESS_ID) //
				.withMaxApparentPower(DEFAULT_MAX_APPARENT_POWER) //
				.withCapacity(DEFAULT_CAPACITY);
		this.clock = Clock.fixed(Instant.parse("2000-01-01T00:00:00.00Z"), ZoneOffset.UTC);
		this.config = MyConfig.create() //
				.setId(CONTROLLER_ID) //
				.setEssId(ESS_ID) //
				.setRunning(true) //
				.build();
		this.context = new Context(this.controller, this.config, this.clock, this.ess);
	}

	@Test
	void testSuccessfulEvaluationSetsAllChannels() {
		// Arrange
		final long startWh = 50_000L;
		final long endWh = 65_000L;
		final long expectedMeasuredCapacity = endWh - startWh; // 15_000 Wh
		final int soc = 10;

		// Set up the measurement baseline
		this.controller.setMeasurementStartEnergyWh(startWh);

		// Set up the current energy and SoC
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, soc);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.DONE, nextState, "Handler should transition to DONE state");

		// Verify SOH_PERCENT is set
		var sohPercent = (Integer) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_PERCENT).value().get();
		assertNotNull(sohPercent, "SOH_PERCENT should be set");

		// Calculate expected SoH
		var sohResult = this.context.calculateSoh(expectedMeasuredCapacity);
		assertTrue(sohResult.isPresent(), "SoH calculation should succeed");
		var expectedSoh = sohResult.get().soh();
		assertEquals(expectedSoh, (int) sohPercent, "SOH_PERCENT should match calculated value");

		// Verify SOH_RAW_DEBUG is set
		var sohRawDebug = (Float) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_RAW_DEBUG).value().get();
		assertNotNull(sohRawDebug, "SOH_RAW_DEBUG should be set");
		var expectedSohRaw = Utils.round2(sohResult.get().sohRaw());
		assertEquals(expectedSohRaw, (float) sohRawDebug, 0.001f,
				"SOH_RAW_DEBUG should match rounded calculated value");

		// Verify MEASURED_CAPACITY is set
		var measuredCapacity = (Long) this.controller.channel(ControllerEssSohCycle.ChannelId.MEASURED_CAPACITY).value()
				.get();
		assertNotNull(measuredCapacity, "MEASURED_CAPACITY should be set");
		assertEquals(expectedMeasuredCapacity, (long) measuredCapacity,
				"MEASURED_CAPACITY should match delta between end and start");

		// Verify IS_MEASURED is set
		var isMeasured = (Boolean) this.controller.channel(ControllerEssSohCycle.ChannelId.IS_MEASURED).value().get();
		assertNotNull(isMeasured, "IS_MEASURED should be set");
		assertTrue((boolean) isMeasured, "IS_MEASURED should be true");
	}

	@Test
	void testEvaluationWithDifferentCapacities() {
		// Arrange - Test with 8000 Wh capacity (80% SoH)
		final long startWh = 100_000L;
		final long endWh = 108_000L;
		final long expectedMeasuredCapacity = 8_000L;
		final int soc = 5;

		this.controller.setMeasurementStartEnergyWh(startWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, soc);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.DONE, nextState, "Handler should transition to DONE state");

		// Verify MEASURED_CAPACITY
		var measuredCapacity = (Long) this.controller.channel(ControllerEssSohCycle.ChannelId.MEASURED_CAPACITY).value()
				.get();
		assertEquals(expectedMeasuredCapacity, (long) measuredCapacity, "MEASURED_CAPACITY should be 8000 Wh");

		// Verify SOH_PERCENT (8000/10000 = 80%)
		var sohPercent = (Integer) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_PERCENT).value().get();
		assertEquals(80, (int) sohPercent, "SOH_PERCENT should be 80%");

		// Verify IS_MEASURED
		var isMeasured = (Boolean) this.controller.channel(ControllerEssSohCycle.ChannelId.IS_MEASURED).value().get();
		assertTrue((boolean) isMeasured, "IS_MEASURED should be true");
	}

	@Test
	void testMissingStartWhReturnsErrorAbort() {
		// Arrange - No measurement baseline set
		final long endWh = 65_000L;
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.ERROR_ABORT, nextState, "Handler should transition to ERROR_ABORT state");
	}

	@Test
	void testUndefinedEndEnergyReturnsErrorAbort() {
		// Arrange - measurement baseline set but end energy is undefined
		final long startWh = 50_000L;
		this.controller.setMeasurementStartEnergyWh(startWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);
		// Don't set ACTIVE_DISCHARGE_ENERGY, leave it undefined

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.ERROR_ABORT, nextState, "Handler should transition to ERROR_ABORT state");
	}

	@Test
	void testNegativeMeasuredCapacityReturnsErrorAbort() {
		// Arrange - end energy is less than start energy (invalid)
		final long startWh = 65_000L;
		final long endWh = 50_000L; // Less than start
		this.controller.setMeasurementStartEnergyWh(startWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.ERROR_ABORT, nextState, "Handler should transition to ERROR_ABORT state");
	}

	@Test
	void testZeroMeasuredCapacityReturnsErrorAbort() {
		// Arrange - start and end are the same (zero capacity)
		final long startWh = 50_000L;
		final long endWh = 50_000L;
		this.controller.setMeasurementStartEnergyWh(startWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.ERROR_ABORT, nextState, "Handler should transition to ERROR_ABORT state");
	}

	@Test
	void testSohCalculationFailureReturnsErrorAbort() {
		// Arrange - ESS capacity is undefined, causing SoH calculation to fail
		final long startWh = 50_000L;
		final long endWh = 65_000L;
		this.controller.setMeasurementStartEnergyWh(startWh);

		// Create ESS without capacity
		this.ess = new DummyManagedSymmetricEss(ESS_ID).withMaxApparentPower(DEFAULT_MAX_APPARENT_POWER);
		this.context = new Context(this.controller, this.config, this.clock, this.ess);

		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.ERROR_ABORT, nextState, "Handler should transition to ERROR_ABORT state");
	}

	@Test
	void testSohRawIsRoundedCorrectly() {
		// Arrange - Test that sohRaw is rounded to 2 decimal places
		final long startWh = 50_000L;
		final long endWh = 65_333L; // Will result in fractional SoH
		final long expectedMeasuredCapacity = 15_333L;
		this.controller.setMeasurementStartEnergyWh(startWh);

		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.DONE, nextState, "Handler should transition to DONE state");

		// Calculate expected values
		var sohResult = this.context.calculateSoh(expectedMeasuredCapacity);
		assertTrue(sohResult.isPresent(), "SoH calculation should succeed");

		var expectedSohRaw = Utils.round2(sohResult.get().sohRaw());

		var sohRawDebug = (Float) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_RAW_DEBUG).value().get();
		assertNotNull(sohRawDebug, "SOH_RAW_DEBUG should be set");
		assertEquals(expectedSohRaw, sohRawDebug, 0.001f, "SOH_RAW_DEBUG should be rounded to 2 decimal places");
	}

	@Test
	void testHighSohValue() {
		// Arrange - Test with capacity greater than nominal (>100% SoH)
		final long startWh = 50_000L;
		final long endWh = 62_000L; // 12000 Wh measured, but nominal is only 10000

		// Create ESS with lower nominal capacity to test >100% SoH
		this.ess = new DummyManagedSymmetricEss(ESS_ID) //
				.withMaxApparentPower(DEFAULT_MAX_APPARENT_POWER) //
				.withCapacity(10_000);
		this.context = new Context(this.controller, this.config, this.clock, this.ess);

		this.controller.setMeasurementStartEnergyWh(startWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.ACTIVE_DISCHARGE_ENERGY, endWh);
		TestUtils.withValue(this.ess, SymmetricEss.ChannelId.SOC, 10);

		// Act
		var handler = new EvaluateResultHandler();
		var nextState = handler.runAndGetNextState(this.context);
		this.controller.channels().forEach(Channel::nextProcessImage);
		// Assert
		assertEquals(StateMachine.State.DONE, nextState, "Handler should transition to DONE state");

		// SOH_PERCENT should be capped at 100
		var sohPercent = (Integer) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_PERCENT).value().get();
		assertEquals(100, (int) sohPercent, "SOH_PERCENT should be capped at 100");

		// SOH_RAW_DEBUG should show the actual raw value (>100)
		var sohRawDebug = (Float) this.controller.channel(ControllerEssSohCycle.ChannelId.SOH_RAW_DEBUG).value().get();
		assertTrue((float) sohRawDebug > 100f, "SOH_RAW_DEBUG should be > 100 for this test");
	}

}