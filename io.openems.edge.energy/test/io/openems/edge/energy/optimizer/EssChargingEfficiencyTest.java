package io.openems.edge.energy.optimizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EssChargingEfficiencyTest {

	private static final int ESS_CAPACITY_WH = 10_000;
	private static final double REFERENCE_C_RATE = 0.2;
	private static final double REFERENCE_ROUND_TRIP_EFFICIENCY = 0.9;

	@ParameterizedTest(name = "charge power {0} W -> efficiency factor {1}")
	@CsvSource({ //
			"0,     1.0", //
			"2500,  1.068", //
			"5000,  1.147", //
			"7500,  1.238", //
			"10000, 1.345" //
	})
	void shouldCalculateEfficiencyFactorForDifferentChargePowers(double chargePowerW, double expectedFactor) {
		double result = EssChargingEfficiency.calculateEfficiencyFactor(//
				chargePowerW, //
				ESS_CAPACITY_WH, //
				REFERENCE_C_RATE, //
				REFERENCE_ROUND_TRIP_EFFICIENCY);

		assertEquals(expectedFactor, result, 1e-3);
	}

	@ParameterizedTest(name = "round-trip efficiency {0} % -> efficiency factor {1}")
	@CsvSource({ //
			"100, 1.0", //
			"90,  1.111", //
			"78,  1.282", //
			"50,  2.0" //
	})
	void shouldCalculateEfficiencyFactorForRoundTripEfficiency(int roundTripEfficiency, double expectedFactor) {
		assertEquals(expectedFactor, EssChargingEfficiency.calculateEfficiencyFactor(roundTripEfficiency), 1e-3);
	}

	@ParameterizedTest(name = "round-trip efficiency {0} % is rejected")
	@CsvSource({ "0", "-10", "101" })
	void shouldRejectInvalidRoundTripEfficiency(int roundTripEfficiency) {
		assertThrows(//
				IllegalArgumentException.class, //
				() -> EssChargingEfficiency.calculateEfficiencyFactor(roundTripEfficiency));
	}

	@Test
	void shouldRejectNegativeChargePower() {
		assertThrows(//
				IllegalArgumentException.class, //
				() -> EssChargingEfficiency.calculateEfficiencyFactor(//
						-100, //
						ESS_CAPACITY_WH, //
						REFERENCE_C_RATE, //
						REFERENCE_ROUND_TRIP_EFFICIENCY));
	}
}