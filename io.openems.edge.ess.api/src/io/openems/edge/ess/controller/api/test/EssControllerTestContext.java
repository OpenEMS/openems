package io.openems.edge.ess.controller.api.test;

import static io.openems.edge.energy.api.test.DummyGlobalOptimizationContext.CLOCK;
import static io.openems.edge.energy.api.test.DummyGlobalOptimizationContext.TIME;

import com.google.common.collect.ImmutableList;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.edge.energy.api.Environment;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext.Period;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodData;
import io.openems.edge.energy.api.simulation.periods.Periods;

/**
 * A single quarter-hour context for testing ESS controller handlers directly.
 */
public record EssControllerTestContext(Period period, GlobalScheduleContext gsc, EnergyFlow.Model ef) {

	/**
	 * Creates a builder with the given energy predictions.
	 *
	 * @param production  production [Wh]
	 * @param consumption unmanaged consumption [Wh]
	 * @return the builder
	 */
	public static Builder builder(int production, int consumption) {
		return new Builder(production, consumption);
	}

	/**
	 * Returns the global optimization context.
	 *
	 * @return the context used to initialize the handler
	 */
	public GlobalOptimizationContext goc() {
		return this.gsc.goc;
	}

	public static final class Builder {
		private final int production;
		private final int consumption;
		private int essInitialEnergy = 8000;
		private int essTotalEnergy = 22000;
		private int essMaxChargePower = 10000;
		private int gridMaxBuyPower = 16000;

		private Builder(int production, int consumption) {
			this.production = production;
			this.consumption = consumption;
		}

		/**
		 * Sets the ESS energy and capacity.
		 *
		 * @param initialEnergy stored energy at the start of the period [Wh]
		 * @param totalEnergy   ESS capacity [Wh]
		 * @return this builder
		 */
		public Builder withEssEnergy(int initialEnergy, int totalEnergy) {
			this.essInitialEnergy = initialEnergy;
			this.essTotalEnergy = totalEnergy;
			return this;
		}

		/**
		 * Sets the maximum ESS charge power.
		 *
		 * @param power maximum charge power [W]
		 * @return this builder
		 */
		public Builder withEssMaxChargePower(int power) {
			this.essMaxChargePower = power;
			return this;
		}

		/**
		 * Sets the maximum grid-buy power.
		 *
		 * @param power maximum grid-buy power [W]
		 * @return this builder
		 */
		public Builder withGridMaxBuyPower(int power) {
			this.gridMaxBuyPower = power;
			return this;
		}

		/**
		 * Builds an independent context and mutable energy flow.
		 *
		 * @return the test context
		 */
		public EssControllerTestContext build() {
			final var data = PeriodData.builder() //
					.withProduction(this.production) //
					.withConsumption(new PeriodData.Prediction(this.consumption, this.consumption)) //
					.build();
			final var period = new Period.Quarter(0, TIME, null, data);
			final var goc = new GlobalOptimizationContext(//
					CLOCK, Environment.TEST, TIME, ImmutableList.of(), ImmutableList.of(), //
					new GlobalOptimizationContext.Grid(this.gridMaxBuyPower, 20000, 19000, JSCalendar.Tasks.empty()), //
					new GlobalOptimizationContext.Ess(this.essInitialEnergy, this.essTotalEnergy,
							this.essMaxChargePower, 10000), //
					Periods.of(ImmutableList.of(period)));
			final var gsc = GlobalScheduleContext.from(goc);
			return new EssControllerTestContext(period, gsc, EnergyFlow.Model.from(gsc, period));
		}
	}
}
