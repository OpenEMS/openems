package io.openems.edge.energy.api.handler;

import java.time.ZonedDateTime;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;

import com.google.common.base.MoreObjects.ToStringHelper;
import com.google.common.collect.ImmutableSortedMap;

import io.openems.edge.energy.api.handler.OneMode.Evaluator;
import io.openems.edge.energy.api.handler.OneMode.Simulator;
import io.openems.edge.energy.api.handler.OneMode.SimulatorBeforeControllers;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

public final class EshWithOnlyOneMode<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> //
		extends AbstractEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> //
		implements EnergyScheduleHandler.WithOnlyOneMode {

	private final SimulatorBeforeControllers<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers;
	private final Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator;
	private final Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator;
	private final SortedMap<ZonedDateTime, OneMode.Period<OPTIMIZATION_CONTEXT>> schedule = new TreeMap<>();

	protected EshWithOnlyOneMode(//
			String parentFactoryPid, String parentId, //
			Serializer<?> serializer, //
			Function<GlobalOptimizationContext, OPTIMIZATION_CONTEXT> cocFunction, //
			Function<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> cscFunction, //
			SimulatorBeforeControllers<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers, //
			Simulator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator, //
			Evaluator<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator) {
		super(parentFactoryPid, parentId, serializer, cocFunction, cscFunction);
		this.simulatorBeforeControllers = simulatorBeforeControllers;
		this.simulator = simulator;
		this.evaluator = evaluator;
	}

	@SuppressWarnings("unchecked")
	@Override
	public final SCHEDULE_CONTEXT createScheduleContext() {
		return super.createScheduleContext();
	}

	@SuppressWarnings("unchecked")
	@Override
	public void simulateBeforeControllers(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
			Object csc, EnergyFlow.Model ef, Fitness.Builder fitness) {
		this.simulatorBeforeControllers.simulate(this.getParentId(), period, gsc, this.coc, (SCHEDULE_CONTEXT) csc, ef,
				fitness);
	}

	@SuppressWarnings("unchecked")
	@Override
	public void simulate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, Object csc,
			EnergyFlow.Model ef, Fitness.Builder fitness) {
		this.simulator.simulate(this.getParentId(), period, gsc, this.coc, (SCHEDULE_CONTEXT) csc, ef, fitness);
	}

	@SuppressWarnings("unchecked")
	@Override
	public void evaluate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, Object csc, EnergyFlow ef,
			Fitness.Builder fitness) {
		this.evaluator.evaluate(this.getParentId(), period, gsc, this.coc, (SCHEDULE_CONTEXT) csc, ef, fitness);
	}

	@Override
	protected void buildToString(ToStringHelper toStringHelper) {
	}

	@Override
	public void applySchedule(ImmutableSortedMap<ZonedDateTime, OneMode.Period.Transition> schedule) {
		final var coc = this.coc;
		synchronized (this.schedule) {
			// Clear all entries
			this.schedule.clear();

			schedule.forEach((k, t) -> {
				this.schedule.put(k, OneMode.Period.fromTransitionRecord(t, coc));
			});
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public ImmutableSortedMap<ZonedDateTime, OneMode.Period<OPTIMIZATION_CONTEXT>> getSchedule() {
		synchronized (this.schedule) {
			return ImmutableSortedMap.copyOfSorted(this.schedule);
		}
	}
}