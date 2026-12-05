package io.openems.edge.controller.ess.timeofusetariff;

import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyDelayCharge;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyDischargeConsumption;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyLimitCharge;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.buildEnergyScheduleHandler;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.buildSetPointControllerEnergyScheduleHandler;
import static io.openems.edge.energy.api.simulation.periods.PeriodDuration.QUARTER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.common.collect.ImmutableList;

import io.openems.edge.controller.test.DummyController;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodData;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.energy.api.test.EnergyScheduleTester;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;

class EnergySchedulerTest {

	@Nested
	class SingleControllerModesTest {

		private final SetPointControllerEnergyScheduleHandler<EmptyOptimizationContext, EmptyScheduleContext> handler = buildSetPointControllerEnergyScheduleHandler(
				Set.of(EssMode.DELAY_DISCHARGE, EssMode.CHARGE_FROM_GRID_25, EssMode.CHARGE_FROM_GRID_50,
						EssMode.CHARGE_FROM_GRID_75, EssMode.CHARGE_FROM_GRID_100));

		@ParameterizedTest
		@CsvSource({ //
				"CHARGE_FROM_GRID_25, QUARTER, -625", //
				"CHARGE_FROM_GRID_50, QUARTER, -1250", //
				"CHARGE_FROM_GRID_75, QUARTER, -1875", //
				"CHARGE_FROM_GRID_100, QUARTER, -2500", //
				"CHARGE_FROM_GRID_25, HOUR, -2500", //
				"CHARGE_FROM_GRID_50, HOUR, -5000", //
				"CHARGE_FROM_GRID_75, HOUR, -7500", //
				"CHARGE_FROM_GRID_100, HOUR, -10000" //
		})
		void shouldScaleChargingEnergyWithModeAndPeriodDuration(EssMode mode, PeriodDuration duration,
				int expectedEnergy) {
			final var ef = new EnergyFlow.Model(0, 0, 10000, 10000, 40000, 15000);

			this.handler.simulate(period(duration), scheduleContext(20), null, ef, mode);

			assertEquals(expectedEnergy, ef.solve().getEss());
		}

		@ParameterizedTest
		@CsvSource({ "0, 3000, 0", "6000, 2000, -1000" })
		void shouldPreventDischargeAndAllowProductionCharging(int production, int consumption, int expectedEnergy) {
			final var ef = new EnergyFlow.Model(QUARTER.convertPowerToEnergy(production),
					QUARTER.convertPowerToEnergy(consumption), 2500, 2500, 10000, 3750);

			this.handler.simulate(period(QUARTER), scheduleContext(20), null, ef, EssMode.DELAY_DISCHARGE);

			assertEquals(expectedEnergy, ef.solve().getEss());
		}

		@ParameterizedTest
		@CsvSource({ //
				"20, 10000, 10000, -2500, CHARGE_FROM_GRID_100", //
				"20, 7500, 10000, -1875, CHARGE_FROM_GRID_75", //
				"20, 5000, 10000, -1250, CHARGE_FROM_GRID_50", //
				"20, 2500, 10000, -625, CHARGE_FROM_GRID_25", //
				"20, 500, 10000, -125, CHARGE_FROM_GRID_25", //
				"20, 0, 10000, 0, DELAY_DISCHARGE", //
				"98, 10000, 10000, -200, CHARGE_FROM_GRID_25", //
				"99, 10000, 10000, 0, DELAY_DISCHARGE", //
				"100, 10000, 10000, 0, DELAY_DISCHARGE", //
				"20, 10000, 250, -250, CHARGE_FROM_GRID_25", //
				"20, 10000, 0, 0, DELAY_DISCHARGE" //
		})
		void shouldRespectLimitsAndChooseLowestEquivalentMode(int soc, int chargeLimitPower, int gridBuyLimit,
				int expectedEnergy, EssMode expectedMode) {
			final var beforeLimits = new EnergyFlow.Model(0, 0, QUARTER.convertPowerToEnergy(chargeLimitPower), 2500,
					gridBuyLimit, 3750);
			final var ef = EnergyFlow.Model.copyOf(beforeLimits);
			final var period = period(QUARTER);
			final var gsc = scheduleContext(soc);

			this.handler.simulate(period, gsc, null, ef, EssMode.CHARGE_FROM_GRID_100);
			final var result = ef.solve();

			assertEquals(expectedEnergy, result.getEss());
			assertEquals(expectedMode,
					this.handler.postProcess(period, gsc, result, EssMode.CHARGE_FROM_GRID_100, beforeLimits));
		}

		private static GlobalScheduleContext scheduleContext(int soc) {
			final var base = DummyGlobalOptimizationContext.fromHandlers();
			return GlobalScheduleContext.from(new GlobalOptimizationContext(base.clock(), base.environment(),
					base.startTime(), base.eshs(), base.eshsWithDifferentModes(), base.grid(),
					new GlobalOptimizationContext.Ess(soc * 200, 20000, 10000, 10000), base.periods()));
		}

		private static GlobalOptimizationContext.Period period(PeriodDuration duration) {
			final var data = PeriodData.builder().build();
			return switch (duration) {
			case QUARTER ->
				new GlobalOptimizationContext.Period.Quarter(0, DummyGlobalOptimizationContext.TIME, null, data);
			case HOUR -> new GlobalOptimizationContext.Period.Hour(0, DummyGlobalOptimizationContext.TIME, null, data,
					ImmutableList.of());
			};
		}
	}

	@Test
	void testNull() {
		var esh = buildEnergyScheduleHandler(new DummyController("ctrl0"), () -> null);
		var t = EnergyScheduleTester.from(esh);
		var t0 = t.simulatePeriod(0 /* BALANCING */);
		assertEquals(106 /* fallback to balancing */, t0.ef().solve().getEss());
	}

	@Test
	void testChargeConsumption() {
		var esh = buildEnergyScheduleHandler(new DummyController("ctrl0"),
				() -> new EnergyScheduler.Config(ControlMode.CHARGE_CONSUMPTION.modes, null, null));
		var t = EnergyScheduleTester.from(esh);

		// Initial Population: DELAY_DISCHARGE and CHARGE_GRID
		var ip = t.perEsh.get(0).initialPopulation();
		assertEquals(4, ip.size());
		assertEquals(//
				"[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(0).modeIndexes()));
		assertEquals(//
				"[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(1).modeIndexes()));
		assertEquals(//
				"[0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(2).modeIndexes()));
		assertEquals(//
				"[0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(3).modeIndexes()));

		assertEquals(106, t.simulatePeriod(0 /* BALANCING */).ef().solve().getEss());
		assertEquals(0, t.simulatePeriod(1 /* DELAY_DISCHARGE */).ef().solve().getEss());
		assertEquals(-1327, t.simulatePeriod(2 /* CHARGE_GRID */).ef().solve().getEss());
	}

	@Test
	void testDelayDischarge() {
		var esh = buildEnergyScheduleHandler(new DummyController("ctrl0"),
				() -> new EnergyScheduler.Config(ControlMode.DELAY_DISCHARGE.modes, null, null));
		var t = EnergyScheduleTester.from(esh);

		// Initial Population: DELAY_DISCHARGE only
		var ip = t.perEsh.get(0).initialPopulation();
		assertEquals(2, ip.size());
		assertEquals(//
				"[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(0).modeIndexes()));
		assertEquals(//
				"[0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]", //
				Arrays.toString(ip.get(1).modeIndexes()));

		assertEquals(106, t.simulatePeriod(0 /* BALANCING */).ef().solve().getEss());
		assertEquals(0, t.simulatePeriod(1 /* DELAY_DISCHARGE */).ef().solve().getEss());
	}

	@Test
	void testDischargeToGrid() {
		var esh = buildEnergyScheduleHandler(new DummyController("ctrl0"),
				() -> new EnergyScheduler.Config(ControlMode.DISCHARGE_TO_GRID.modes, null, null));
		var t = EnergyScheduleTester.from(esh);

		// Initial Population: DELAY_DISCHARGE, CHARGE_GRID and DISCHARGE_GRID
		var ip = t.perEsh.get(0).initialPopulation();
		assertEquals(5, ip.size());
	}

	@Nested
	@ExtendWith(MockitoExtension.class)
	@DisplayName("applyDelayCharge()")
	class ApplyDelayChargeTest {

		@Mock
		private EnergyFlow.Model model;

		@Test
		void shouldDelayCharge_whenSurplus() {
			when(this.model.getSurplus()).thenReturn(1000);
			applyDelayCharge(this.model);
			verify(this.model).commitEss(0);
		}

		@Test
		void shouldDischarge_whenNoSurplus() {
			when(this.model.getSurplus()).thenReturn(-1000);
			applyDelayCharge(this.model);
			verify(this.model).commitEss(1000);
		}

		@Test
		void shouldDelayCharge_whenExactlyZeroSurplus() {
			when(this.model.getSurplus()).thenReturn(0);
			applyDelayCharge(this.model);
			verify(this.model).commitEss(0);
		}
	}

	@Nested
	@ExtendWith(MockitoExtension.class)
	@DisplayName("applyLimitCharge()")
	class ApplyLimitChargeTest {

		@Mock
		private EnergyFlow.Model model;

		@Test
		void shouldLimitCharge_whenLimitLessThanSurplus() {
			when(this.model.getSurplus()).thenReturn(1000);
			applyLimitCharge(this.model, 500);
			verify(this.model).commitEss(-500);
		}

		@Test
		void shouldChargeSurplus_whenLimitGreaterThanSurplus() {
			when(this.model.getSurplus()).thenReturn(600);
			applyLimitCharge(this.model, 1000);
			verify(this.model).commitEss(-600);
		}

		@Test
		void shouldChargeSurplus_whenNoLimit() {
			when(this.model.getSurplus()).thenReturn(1000);
			applyLimitCharge(this.model, null);
			verify(this.model).commitEss(-1000);
		}

		@Test
		void shouldDischarge_whenNoSurplus() {
			when(this.model.getSurplus()).thenReturn(-1000);
			applyLimitCharge(this.model, 500);
			verify(this.model).commitEss(1000);
		}
	}

	@Nested
	@ExtendWith(MockitoExtension.class)
	@DisplayName("applyDischargeConsumption()")
	class ApplyDischargeConsumptionTest {

		@Mock
		private EnergyFlow.Model model;

		@Test
		void shouldDischargeConsumption() {
			when(this.model.getConsumption()).thenReturn(1000);
			applyDischargeConsumption(this.model);
			verify(this.model).commitEss(1000);
		}
	}
}