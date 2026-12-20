package io.openems.edge.controller.ess.sohcycle.statemachine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.openems.edge.controller.ess.sohcycle.BatteryBalanceError;
import io.openems.edge.controller.ess.sohcycle.Config;
import io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycleImpl;
import io.openems.edge.controller.ess.sohcycle.MyConfig;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ContextCalculateCellVoltageDeltaParamTest {

    private static final String ESS_ID = "ess0";
    private static final String CONTROLLER_ID = "ctrl0";
    private static final int DEFAULT_MAX_APPARENT_POWER = 10_000;
    private static final int DEFAULT_CAPACITY = 10_000;

    private ControllerEssSohCycleImpl controller;
    private DummyManagedSymmetricEss ess;
    private Config config;
    private Clock clock;

    /**
     * Test parameters:
     * minVoltage, maxVoltage, expectedDelta, expectedError.
     *
     * <p>
     * null indicates value not set
     *
     * @return stream of test parameters
     */
    static Stream<Arguments> data() {
        return Stream.of(//
            // minVoltage, maxVoltage, expectedDelta, expectedError
            Arguments.of(3200, 3300, 100, BatteryBalanceError.NONE), // Normal case
            Arguments.of(3200, 3250, 50, BatteryBalanceError.NONE), // Smaller delta
            Arguments.of(3300, 3300, 0, BatteryBalanceError.NONE), // Zero delta
            Arguments.of(null, 3300, null, BatteryBalanceError.BASELINE_MIN_MISSING), // Missing min -> check max first
            Arguments.of(3200, null, null, BatteryBalanceError.MAX_VOLTAGE_UNDEFINED), // Missing max
            Arguments.of(null, null, null, BatteryBalanceError.MAX_VOLTAGE_UNDEFINED), // Missing both
            Arguments.of(3300, 3200, null, BatteryBalanceError.DELTA_NEGATIVE) // Inverted values
        );
    }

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
    }

    @ParameterizedTest(name = "{index}: min={0}, max={1}, delta={2}, error={3}")
    @MethodSource("data")
    void testCalculateCellVoltageDeltaWithReason(Integer minVoltage, Integer maxVoltage, Integer expectedDelta,
            BatteryBalanceError expectedError) {
        var context = new Context(this.controller, this.config, this.clock, this.ess);

        // Set up the stored voltage values
        if (minVoltage != null) {
            context.setMeasurementChargingMaxMinVoltage(minVoltage);
        }
        if (maxVoltage != null) {
            context.setMeasurementChargingMaxVoltage(maxVoltage);
        }

        // Execute
        var result = context.calculateCellVoltageDeltaWithReason();

        // Verify delta
        if (expectedDelta == null) {
            assertNull(result.delta(), "Delta should be null for min=" + minVoltage + ", max=" + maxVoltage);
        } else {
            assertEquals(expectedDelta, result.delta(),
                    "Delta should match for min=" + minVoltage + ", max=" + maxVoltage);
        }

        // Verify error
        assertEquals(expectedError, result.error(),
                "Error should match for min=" + minVoltage + ", max=" + maxVoltage);
    }
}
