package io.openems.edge.controller.ess.sohcycle.statemachine;

import static io.openems.edge.ess.api.SymmetricEss.ChannelId.MIN_CELL_VOLTAGE;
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

import io.openems.edge.common.test.TestUtils;
import io.openems.edge.controller.ess.sohcycle.Config;
import io.openems.edge.controller.ess.sohcycle.ControllerEssSohCycleImpl;
import io.openems.edge.controller.ess.sohcycle.MyConfig;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ContextRefreshMinVoltageParamTest {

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
            // initial, update, expected stored value after refresh
            Arguments.of(3200, 3250, 3250), // increases
            Arguments.of(3250, 3200, 3250), // decreases -> keep max
            Arguments.of(3200, 3200, 3200), // same -> keep
            Arguments.of(null, 3180, 3180) // start undefined -> set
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

    @ParameterizedTest(name = "{index}: initial={0}, update={1}, expected={2}")
    @MethodSource("data")
    void testRefreshSequence(Integer initial, Integer update, Integer expected) {
        var context = new Context(this.controller, this.config, this.clock, this.ess);

        // Initial
        if (initial != null) {
            TestUtils.withValue(this.ess, MIN_CELL_VOLTAGE, initial);
            context.refreshMeasurementChargingVoltageRange();
            assertEquals(initial, context.getMeasurementChargingMaxMinVoltage());
        } else {
            // explicitly ensure it's null
            assertNull(context.getMeasurementChargingMaxMinVoltage());
        }

        // Update
        TestUtils.withValue(this.ess, MIN_CELL_VOLTAGE, update);
        context.refreshMeasurementChargingVoltageRange();
        assertEquals(expected, context.getMeasurementChargingMaxMinVoltage());
    }
}
