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

import io.openems.edge.controller.ess.sohcycle.Config;
import io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycleImpl;
import io.openems.edge.controller.ess.sohcycle.MyConfig;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ContextCellVoltageDeltaParamTest {

    private static final String ESS_ID = "ess0";
    private static final String CONTROLLER_ID = "ctrl0";
    private static final int DEFAULT_MAX_APPARENT_POWER = 10_000;
    private static final int DEFAULT_CAPACITY = 10_000;

    private ControllerEssSohCycleImpl controller;
    private DummyManagedSymmetricEss ess;
    private Config config;
    private Clock clock;

    static Stream<Arguments> data() {
        return Stream.of(//
            // max, storedMin, expectedDelta
            Arguments.of(null, 3200, null), // undefined max
            Arguments.of(3300, null, null), // undefined min
            Arguments.of(3300, 3200, 100), // positive delta
            Arguments.of(3200, 3250, null), // negative delta treated as undefined
            Arguments.of(3230, 3230, 0) // zero delta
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

    @ParameterizedTest(name = "{index}: max={0}, storedMin={1} => expectedDelta={2}")
    @MethodSource("data")
    void testDelta(Integer max, Integer storedMin, Integer expected) {
        var context = new Context(this.controller, this.config, this.clock, this.ess);

        if (storedMin != null) {
            context.setMeasurementChargingMaxMinVoltage(storedMin);
        }

        if (max != null) {
            context.setMeasurementChargingMaxVoltage(max);
        }

        var delta = context.calculateCellVoltageDelta();
        if (expected == null) {
            assertNull(delta);
        } else {
            assertEquals(expected, delta);
        }
    }
}
