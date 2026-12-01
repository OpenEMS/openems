package io.openems.edge.energy.api.test;

import static com.google.common.base.MoreObjects.toStringHelper;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

import io.openems.edge.energy.api.handler.AbstractEnergyScheduleHandler;
import io.openems.edge.energy.api.handler.DifferentModes.InitialPopulation.Transition;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext.Period;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodData;

public class EnergyScheduleTester {

	/**
	 * Builds an {@link EnergyScheduleTester}.
	 * 
	 * @param eshs the {@link EnergyScheduleHandler}s
	 * @return the {@link EnergyScheduleTester}
	 */
	public static EnergyScheduleTester from(EnergyScheduleHandler... eshs) {
		var perEsh = ImmutableList.<EshContainer>builder();
		var goc = DummyGlobalOptimizationContext.fromHandlers(eshs);
		for (var esh : eshs) {
			final var csc = ((AbstractEnergyScheduleHandler<?, ?>) esh /* this is safe */).initialize(goc);
			final var initialPopulation = (esh instanceof EshWithDifferentModes<?, ?, ?> ewdf) //
					? ewdf.getInitialPopulation(goc) //
					: null;
			perEsh.add(new EshContainer(initialPopulation, csc));
		}
		return new EnergyScheduleTester(goc, perEsh.build());
	}

	public final GlobalOptimizationContext goc;

	public record EshContainer(ImmutableList<Transition> initialPopulation, Object csc) {
	}

	public final ImmutableList<EshContainer> perEsh;
	public final ImmutableMap<EnergyScheduleHandler, Object> cscs;

	private int nextPeriod;

	private EnergyScheduleTester(GlobalOptimizationContext goc, ImmutableList<EshContainer> perEsh) {
		this.goc = goc;
		this.perEsh = perEsh;

		final var cscsBuilder = ImmutableMap.<EnergyScheduleHandler, Object>builder();
		for (var esh : goc.eshs()) {
			var csc = esh.createScheduleContext();
			if (csc != null) {
				cscsBuilder.put(esh, csc);
			}
		}
		this.cscs = cscsBuilder.build();
	}

	public static record SimulatedPeriod(Period period, GlobalScheduleContext gsc, EnergyFlow.Model ef,
			Fitness.Builder fitness) {
	}

	/**
	 * Test next Period.
	 *
	 * @param fitness the {@link Fitness.Builder} result
	 * @param modes   simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriod(Fitness.Builder fitness, int... modes) {
		var index = this.nextPeriod++;
		var gsc = GlobalScheduleContext.from(this.goc);
		var period = this.goc.periods().get(index);

		final var ef = EnergyFlow.Model.from(gsc, period);
		// Penalize unmet predicted consumption even though the model clamps it to
		// available supply.
		final int predictedConsumption = period.data().consumption() //
				.map(PeriodData.Prediction::riskAdjusted) //
				.orElse(0);
		if (predictedConsumption > ef.getConsumption()) {
			fitness.addHardConstraintViolation();
		}

		this.simulate(period, gsc, ef, fitness, modes);
		return new SimulatedPeriod(period, gsc, ef, fitness);
	}

	/**
	 * Test next Period.
	 *
	 * @param modes simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriod(int... modes) {
		var fitness = Fitness.builder();
		return this.simulatePeriod(fitness, modes);
	}

	/**
	 * Test Period with given index.
	 *
	 * @param index the index of the period
	 * @param modes simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriodIndex(int index, int... modes) {
		return this.simulatePeriodIndex(index, Fitness.builder(), modes);
	}

	/**
	 * Test Period with given index.
	 *
	 * @param index   the index of the period
	 * @param fitness the {@link Fitness.Builder} result
	 * @param modes   simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriodIndex(int index, Fitness.Builder fitness, int... modes) {
		this.nextPeriod = index;
		return this.simulatePeriod(fitness, modes);
	}

	private void simulate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow.Model ef,
			Fitness.Builder fitness, int... modes) {
		var eshIndex = 0;
		for (var esh : this.goc.eshs()) {
			var csc = this.cscs.get(esh);
			switch (esh) {
			case EnergyScheduleHandler.WithDifferentModes e -> {
				final var modeIndex = modes.length > eshIndex //
						? modes[eshIndex++] //
						: -1;
				final var preProcessedMode = e.preProcessPeriod(period, gsc, modeIndex);
				e.simulate(period, gsc, csc, ef, preProcessedMode, fitness, false);
			}
			case EnergyScheduleHandler.WithOnlyOneMode e //
				-> e.simulate(period, gsc, csc, ef, fitness);
			}
		}
	}

	/**
	 * Test next Period and include simulateBeforeControllers in lifecycle.
	 *
	 * @param fitness the {@link Fitness.Builder} result
	 * @param modes   simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriodWithBeforeControllers(Fitness.Builder fitness, int... modes) {
		var index = this.nextPeriod++;
		var gsc = GlobalScheduleContext.from(this.goc);
		var period = this.goc.periods().get(index);

		final var ef = EnergyFlow.Model.from(gsc, period);
		// Penalize unmet predicted consumption even though the model clamps it to
		// available supply.
		final int predictedConsumption = period.data().consumption() //
				.map(PeriodData.Prediction::riskAdjusted) //
				.orElse(0);
		if (predictedConsumption > ef.getConsumption()) {
			fitness.addHardConstraintViolation();
		}

		this.simulateBeforeControllers(period, gsc, ef, fitness, modes);
		this.simulate(period, gsc, ef, fitness, modes);
		return new SimulatedPeriod(period, gsc, ef, fitness);
	}

	/**
	 * Test next Period and include simulateBeforeControllers in lifecycle.
	 *
	 * @param modes simulated Modes
	 * @return a {@link SimulatedPeriod} record
	 */
	public SimulatedPeriod simulatePeriodWithBeforeControllers(int... modes) {
		return this.simulatePeriodWithBeforeControllers(Fitness.builder(), modes);
	}

	/**
	 * Runs simulateBeforeControllers for all handlers for the given period.
	 *
	 * @param period  the period to simulate
	 * @param gsc     the global schedule context
	 * @param ef      the mutable energy flow model
	 * @param fitness the {@link Fitness.Builder} result
	 * @param modes   simulated Modes
	 */
	public void simulateBeforeControllers(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
			EnergyFlow.Model ef, Fitness.Builder fitness, int... modes) {
		var eshIndex = 0;
		for (var esh : this.goc.eshs()) {
			var csc = this.cscs.get(esh);
			switch (esh) {
			case EnergyScheduleHandler.WithDifferentModes e -> {
				final var modeIndex = modes.length > eshIndex //
						? modes[eshIndex++] //
						: -1;
				final var preProcessedMode = e.preProcessPeriod(period, gsc, modeIndex);
				e.simulateBeforeControllers(period, gsc, csc, ef, preProcessedMode, fitness);
			}
			case EnergyScheduleHandler.WithOnlyOneMode e -> e.simulateBeforeControllers(period, gsc, csc, ef, fitness);
			}
		}
	}

	/**
	 * Evaluates all handlers for a previously simulated period.
	 *
	 * @param simulatedPeriod the simulated period result
	 * @param fitness         the {@link Fitness.Builder} to update
	 * @param modes           simulated Modes
	 */
	public void evaluatePeriod(SimulatedPeriod simulatedPeriod, Fitness.Builder fitness, int... modes) {
		final var ef = simulatedPeriod.ef().solve();
		var eshIndex = 0;
		for (var esh : this.goc.eshs()) {
			var csc = this.cscs.get(esh);
			switch (esh) {
			case EnergyScheduleHandler.WithDifferentModes e -> {
				final var modeIndex = modes.length > eshIndex //
						? modes[eshIndex++] //
						: -1;
				final var preProcessedMode = e.preProcessPeriod(simulatedPeriod.period(), simulatedPeriod.gsc(),
						modeIndex);
				e.evaluate(simulatedPeriod.period(), simulatedPeriod.gsc(), csc, ef, preProcessedMode, fitness, false);
			}
			case EnergyScheduleHandler.WithOnlyOneMode e ->
				e.evaluate(simulatedPeriod.period(), simulatedPeriod.gsc(), csc, ef, fitness);
			}
		}
	}

	@Override
	public String toString() {
		return toStringHelper(this) //
				.addValue(this.goc) //
				.add("perEsh", this.perEsh) //
				.add("cscs", this.cscs) //
				.toString();
	}
}
