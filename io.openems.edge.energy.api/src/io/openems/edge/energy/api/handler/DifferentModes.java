package io.openems.edge.energy.api.handler;

import static com.google.common.base.MoreObjects.toStringHelper;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static java.util.Arrays.stream;
import static java.util.stream.Collectors.joining;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSortedSet;

import io.openems.common.types.ChannelAddress;
import io.openems.common.types.OptionsEnum;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;

/**
 * Helper methods and classes for
 * {@link EnergyScheduleHandler.WithDifferentModes}.
 */
public class DifferentModes {

	public static final class Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> extends
			AbstractEnergyScheduleHandler.Builder<Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		private BiFunction<GlobalOptimizationContext, OPTIMIZATION_CONTEXT, Modes<?, MODE>> modesFunction;
		private InitialPopulationsProvider<MODE, OPTIMIZATION_CONTEXT> initialPopulationsProvider = InitialPopulationsProvider
				.empty();
		private SimulatorBeforeControllers<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers = SimulatorBeforeControllers
				.doNothing();
		private Simulator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator = Simulator.doNothing();
		private Evaluator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator = Evaluator.doNothing();
		private PreProcessor<MODE, OPTIMIZATION_CONTEXT> preProcessor = PreProcessor.doNothing();

		/**
		 * Sets the parent Factory-PID and Component-ID as unique ID for easier
		 * debugging.
		 * 
		 * @param parent the parent {@link OpenemsComponent}
		 */
		protected Builder(OpenemsComponent parent) {
			super(parent);
		}

		/**
		 * Sets the parent Factory-PID and Component-ID as unique ID for easier
		 * debugging.
		 * 
		 * @param parentFactoryPid the parent Factory-PID
		 * @param parentId         the parent ID
		 */
		public Builder(String parentFactoryPid, String parentId) {
			super(parentFactoryPid, parentId);
		}

		protected Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> self() {
			return this;
		}

		/**
		 * Sets a {@link Supplier} for {@link Modes}.
		 * 
		 * <p>
		 * First given Mode is used as default or fallback.
		 * 
		 * @param supplier a {@link Modes} supplier
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setModes(Supplier<Modes<?, MODE>> supplier) {
			this.modesFunction = (_, _) -> supplier.get();
			return this;
		}

		/**
		 * Sets a {@link Function} for {@link Modes}.
		 * 
		 * <p>
		 * First given Mode is used as default or fallback.
		 * 
		 * @param function a {@link Modes} function
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setModes(
				BiFunction<GlobalOptimizationContext, OPTIMIZATION_CONTEXT, Modes<?, MODE>> function) {
			this.modesFunction = function;
			return this;
		}

		/**
		 * Sets a {@link InitialPopulationsProvider} to provide
		 * {@link InitialPopulation}s.
		 * 
		 * @param initialPopulationsProvider the {@link InitialPopulationsProvider}
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setInitialPopulationsProvider(
				InitialPopulationsProvider<MODE, OPTIMIZATION_CONTEXT> initialPopulationsProvider) {
			this.initialPopulationsProvider = initialPopulationsProvider;
			return this;
		}

		/**
		 * Sets a {@link PreProcessor} to exchange a Mode of a Period before Simulation,
		 * i.e. replace with fixed or manually planned Mode.
		 * 
		 * @param preProcessor the {@link PreProcessor}
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setPreProcessor(
				PreProcessor<MODE, OPTIMIZATION_CONTEXT> preProcessor) {
			this.preProcessor = preProcessor;
			return this;
		}

		/**
		 * Sets a {@link SimulatorBeforeControllers} that simulates a Mode for one
		 * Period of a Schedule; at
		 * {@link EdgeEventConstants#TOPIC_CYCLE_BEFORE_CONTROLLERS}.
		 *
		 * @param simulatorBeforeControllers a {@link SimulatorBeforeControllers}
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulatorBeforeControllers(
				SimulatorBeforeControllers<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulatorBeforeControllers) {
			this.simulatorBeforeControllers = simulatorBeforeControllers;
			return this;
		}

		/**
		 * Sets a {@link Simulator} that simulates a Mode for one Period of a Schedule.
		 * 
		 * @param simulator a {@link Simulator}
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setSimulator(
				Simulator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> simulator) {
			this.simulator = simulator;
			return this;
		}

		/**
		 * Sets a {@link Evaluator} that evaluates one simulated period, adjusting
		 * fitness as needed.
		 *
		 * @param evaluator a {@link Evaluator}
		 * @return myself
		 */
		public Builder<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> setEvaluator(
				Evaluator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> evaluator) {
			this.evaluator = Objects.requireNonNullElseGet(evaluator, Evaluator::doNothing);
			return this;
		}

		/**
		 * Builds an instance of {@link EshWithDifferentModes}.
		 *
		 * @return a {@link EshWithDifferentModes}
		 */
		public EshWithDifferentModes<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> build() {
			return new EshWithDifferentModes<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT>(//
					this.parentFactoryPid, this.parentId, this.serializer, //
					this.modesFunction, //
					this.cocFunction, //
					this.cscFunction, //
					this.initialPopulationsProvider, //
					this.preProcessor, //
					this.simulatorBeforeControllers, //
					this.simulator, //
					this.evaluator);
		}
	}

	public abstract static sealed class Modes<WRAPPER extends Modes.Mode<MODE>, MODE>
			permits Modes.SingleModes, Modes.JointModes {

		public static record Channels(ChannelAddress mode, ChannelAddress managedConsumptionPower) {
		}

		/**
		 * Wrapper for a typed Mode of {@link EnergyScheduleHandler.WithDifferentModes}.
		 * 
		 * @param <MODE> the type of the Mode
		 */
		public static sealed interface Mode<MODE> permits SingleModes.SingleMode, JointModes.JointMode {

			/**
			 * The typed MODE.
			 * 
			 * @return mode
			 */
			MODE mode();

			/**
			 * Should this Mode be made available to the Optimizer?.
			 * 
			 * @return true for available
			 */
			boolean addToOptimizer();

			/**
			 * A preference rank for the Optimizer.
			 * 
			 * @return preferenceRank
			 */
			Integer preferenceRank();
		}

		public static final class SingleModes<MODE extends OptionsEnum>
				extends Modes<SingleModes.SingleMode<MODE>, MODE> {

			public final Channels channels;

			public SingleModes(Channels channels, MODE[] modes) {
				this(channels, Arrays.stream(modes) //
						.map(m -> new SingleModes.SingleMode<MODE>(m, true, null)) //
						.collect(toImmutableList()));
			}

			public SingleModes(Channels channels, ImmutableList<SingleMode<MODE>> modes) {
				super(modes);
				this.channels = channels;
			}

			public record SingleMode<MODE>(MODE mode, boolean addToOptimizer, Integer preferenceRank)
					implements Mode<MODE> {
			}
		}

		public static final class JointModes<SUBMODE extends OptionsEnum>
				extends Modes<JointModes.JointMode<SUBMODE>, JointModes.JointMode<SUBMODE>> {

			public record JointMode<SUBMODE>(ImmutableMap<String, SUBMODE> submodes, boolean addToOptimizer,
					Integer preferenceRank) implements Modes.Mode<JointModes.JointMode<SUBMODE>> {

				@Override
				public JointModes.JointMode<SUBMODE> mode() {
					return this;
				}

				/**
				 * Gets the MODE of the given Component.
				 * 
				 * @param componentId the Component-ID
				 * @return the mode or null
				 */
				public SUBMODE getMode(String componentId) {
					return this.submodes.get(componentId);
				}

				@Override
				public final String toString() {
					return this.submodes.entrySet().stream() //
							.map(e -> e.getKey() + ":" + e.getValue()) //
							.collect(joining("+"));
				}
			}

			public final ImmutableMap<String, Channels> channels;

			public JointModes(ImmutableMap<String, Channels> channels,
					ImmutableList<JointModes.JointMode<SUBMODE>> modes) {
				super(modes);
				this.channels = channels;
			}
		}

		private final ImmutableList<WRAPPER> allModes;
		private final ImmutableList<WRAPPER> optimizerModes;

		protected Modes(ImmutableList<WRAPPER> modes) {
			this.allModes = modes;
			this.optimizerModes = this.allModes.stream() //
					.filter(Mode::addToOptimizer) //
					.collect(toImmutableList());
		}

		/**
		 * Are any MODEs available?.
		 * 
		 * @return boolean
		 */
		public boolean isEmpty() {
			return this.allModes.isEmpty();
		}

		/**
		 * Are any MODEs with the `addToOptimizer` property available?.
		 * 
		 * @return boolean
		 */
		public boolean hasForOptimizer() {
			return !this.optimizerModes.isEmpty();
		}

		/**
		 * Creates a {@link Stream} with all {@link Mode}s.
		 * 
		 * @return the {@link Stream}
		 */
		public Stream<? extends Mode<MODE>> streamAll() {
			return this.allModes.stream();
		}

		/**
		 * Creates an {@link IntStream} with indices of all {@link Mode}s.
		 * 
		 * @return the {@link IntStream}
		 */
		public IntStream streamAllIndices() {
			return IntStream.range(0, this.allModes.size());
		}

		/**
		 * Creates a {@link Stream} of MODEs.
		 * 
		 * @return the {@link Stream}
		 */
		public Stream<MODE> streamForOptimizer() {
			return this.optimizerModes.stream() //
					.map(Mode::mode);
		}

		/**
		 * Gets the `addToOptimizer` property for the given index.
		 * 
		 * @param index the index
		 * @return the property; or false
		 */
		public boolean addToOptimizer(int index) {
			return this._get(index) //
					.map(Mode::addToOptimizer) //
					.orElse(false);
		}

		/**
		 * Gets the MODE for the given index.
		 * 
		 * @param index the index
		 * @return the given MODE; first MODE as fallback; null if modes is empty or
		 *         index is negative
		 */
		public MODE get(int index) {
			return this._get(index) //
					.map(Mode::mode) //
					.orElse(null);
		}

		/**
		 * Gets the preference rank of the MODE for the given index.
		 *
		 * @param index the index
		 * @return the preference rank
		 */
		public Integer getPreferenceRank(int index) {
			return this.allModes.get(index).preferenceRank();
		}

		/**
		 * Gets a String representation of the MODE for the given index.
		 * 
		 * @param index the index
		 * @return the String; fallback to "UNDEFINED"
		 */
		public String getAsString(int index) {
			var mode = this.get(index);
			return mode == null //
					? "UNDEFINED" //
					: mode.toString();
		}

		private Optional<Mode<MODE>> _get(int index) {
			if (this.allModes.isEmpty() || index < 0) {
				return Optional.empty();
			} else if (index < this.allModes.size()) {
				return Optional.of(this.allModes.get(index));
			} else {
				return Optional.of(this.allModes.getFirst());
			}
		}

		/**
		 * Gets the index for the given MODE.
		 * 
		 * @param mode the MODE
		 * @return the index; or zero if not found
		 */
		public int getIndex(MODE mode) {
			for (var i = 0; i < this.allModes.size(); i++) {
				if (this.allModes.get(i).mode().equals(mode)) {
					return i;
				}
			}
			return 0;
		}

		@Override
		public final String toString() {
			var t = toStringHelper(this.getClass());
			this.allModes.stream() //
					.forEach(m -> t.addValue(m.toString()));
			return t.toString();
		}
	}

	public static record InitialPopulation<MODE>(MODE[] modes) implements Comparable<InitialPopulation<MODE>> {

		/**
		 * This class is only used internally to apply the InitialPopulation.
		 */
		public static record Transition(int[] modeIndexes) implements Comparable<Transition> {
			@Override
			public final String toString() {
				return toStringHelper("InitialPopulation") //
						.addValue(Arrays.toString(this.modeIndexes)) //
						.toString();
			}

			@Override
			public int compareTo(Transition o) {
				return Arrays.compare(this.modeIndexes, o.modeIndexes);
			}
		}

		/**
		 * Creates a {@link InitialPopulation} record.
		 * 
		 * @param <MODE> the type of the Mode
		 * @param modes  the MODEs
		 * @return a {@link InitialPopulation} record
		 */
		public static <MODE> InitialPopulation<MODE> of(MODE[] modes) {
			return new InitialPopulation<MODE>(modes);
		}

		protected Transition toTansition(ToIntFunction<MODE> toModeIndex) {
			return new Transition(stream(this.modes) //
					.mapToInt(m -> toModeIndex.applyAsInt(m)) //
					.toArray());
		}

		@Override
		public final String toString() {
			return toStringHelper("InitialPopulation") //
					.addValue(Arrays.toString(this.modes)) //
					.toString();
		}

		@Override
		public int compareTo(InitialPopulation<MODE> o) {
			return this.toString().compareTo(o.toString());
		}
	}

	public static record Period<MODE, OPTIMIZATION_CONTEXT>(
			/** Duration of the Period */
			PeriodDuration duration,
			/** MODE of the Period */
			MODE mode,
			/** Grid-Buy Price [1/MWh]; possibly null */
			Double gridBuyPrice, //
			/** Grid-Sell Price [1/MWh]; possibly null */
			Double gridSellPrice, //
			/** ControllerOptimizationContext */
			OPTIMIZATION_CONTEXT coc, //
			/** Simulated EnergyFlow */
			EnergyFlow energyFlow, //
			/** the initial ESS energy in the beginning of the period in [Wh] */
			int essInitialEnergy) implements EnergyScheduleHandler.Period<OPTIMIZATION_CONTEXT> {

		/**
		 * This class is only used internally to apply the Schedule.
		 */
		public static record Transition(PeriodDuration duration, int modeIndex, Double gridBuyPrice,
				Double gridSellPrice, EnergyFlow energyFlow, int essInitialEnergy) {
		}

		/**
		 * Builds a {@link EnergyScheduleHandler.WithDifferentModes.Period} from a
		 * {@link DifferentModes.Period.Transition} record.
		 * 
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param t                      the {@link DifferentModes.Period.Transition}
		 *                               record
		 * @param getMode                a method to translate a 'modeIndex' to a MODE
		 * @param coc                    the ControllerOptimizationContext used during
		 *                               simulation
		 * @return a {@link Period} record
		 */
		public static <MODE, OPTIMIZATION_CONTEXT> Period<MODE, OPTIMIZATION_CONTEXT> fromTransitionRecord(
				Period.Transition t, IntFunction<MODE> getMode, OPTIMIZATION_CONTEXT coc) {
			return new Period<>(t.duration, getMode.apply(t.modeIndex), t.gridBuyPrice, t.gridSellPrice, coc,
					t.energyFlow, t.essInitialEnergy);
		}
	}

	public static interface InitialPopulationsProvider<MODE, OPTIMIZATION_CONTEXT> {

		/**
		 * Provide no initial population.
		 * 
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param <SCHEDULE_CONTEXT>     the type of the ControllerScheduleContext
		 * @return empty provider
		 */
		public static <MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> InitialPopulationsProvider<MODE, OPTIMIZATION_CONTEXT> empty() {
			return (_, _, _) -> ImmutableSortedSet.of();
		}

		/**
		 * Provides initial populations.
		 *
		 * @param goc   the {@link GlobalOptimizationContext}
		 * @param coc   the ControllerOptimizationContext
		 * @param modes the {@link Modes}
		 * @return a list of {@link InitialPopulation}s
		 */
		public ImmutableSortedSet<InitialPopulation<MODE>> get(GlobalOptimizationContext goc, OPTIMIZATION_CONTEXT coc,
				Modes<?, MODE> modes);
	}

	public static interface PreProcessor<MODE, OPTIMIZATION_CONTEXT> {

		/**
		 * A 'do-nothing' {@link PreProcessor}.
		 * 
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @return the same Mode
		 */
		public static <MODE, OPTIMIZATION_CONTEXT> PreProcessor<MODE, OPTIMIZATION_CONTEXT> doNothing() {
			return (_, _, state) -> state;
		}

		/**
		 * Pre-Process a Mode of a Period before Simulation, i.e. replace with fixed or
		 * manually planned Mode.
		 * 
		 * @param period the {@link GlobalOptimizationContext.Period}
		 * @param coc    the ControllerOptimizationContext
		 * @param mode   the initial Mode
		 * @return the new Mode
		 */
		public MODE preProcess(GlobalOptimizationContext.Period period, OPTIMIZATION_CONTEXT coc, MODE mode);
	}

	public interface SimulatorBeforeControllers<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * A 'do-nothing' {@link SimulatorBeforeControllers}.
		 *
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param <SCHEDULE_CONTEXT>     the type of the ControllerScheduleContext
		 * @return a {@link SimulatorBeforeControllers} that performs no operation
		 */
		static <MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> SimulatorBeforeControllers<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _, _, _, _) -> {
			};
		}

		/**
		 * Simulates a Mode for one Period of a Schedule; at
		 * {@link EdgeEventConstants#TOPIC_CYCLE_BEFORE_CONTROLLERS}.
		 *
		 * @param parentComponentId the parent Component-ID
		 * @param period            the {@link GlobalOptimizationContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the {@link EnergyFlow.Model}
		 * @param mode              the simulated Mode
		 * @param fitness           the {@link Fitness.Builder} result
		 */
		void simulate(String parentComponentId, GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
				OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow.Model ef, MODE mode,
				Fitness.Builder fitness);
	}

	public static interface Simulator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * A 'do-nothing' {@link Simulator}.
		 * 
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param <SCHEDULE_CONTEXT>     the type of the ControllerScheduleContext
		 * @return zero cost
		 */
		public static <MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> Simulator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _, _, mode, _, _) -> mode;
		}

		/**
		 * Simulates a Mode for one Period of a Schedule.
		 *
		 * @param parentComponentId the parent Component-ID
		 * @param period            the {@link GlobalOptimizationContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the {@link EnergyFlow.Model}
		 * @param mode              the simulated Mode
		 * @param fitness           the {@link Fitness.Builder} result
		 * @param isFinalRun        is this the final simulation run?
		 * @return the post-processed Mode
		 */
		public MODE simulate(String parentComponentId, GlobalOptimizationContext.Period period,
				GlobalScheduleContext gsc, OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow.Model ef,
				MODE mode, Fitness.Builder fitness, boolean isFinalRun);
	}

	public interface Evaluator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> {

		/**
		 * A 'do-nothing' {@link Evaluator}.
		 *
		 * @param <MODE>                 the type of the Mode
		 * @param <OPTIMIZATION_CONTEXT> the type of the ControllerOptimizationContext
		 * @param <SCHEDULE_CONTEXT>     the type of the ControllerScheduleContext
		 * @return an {@link Evaluator} that performs no action
		 */
		static <MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> Evaluator<MODE, OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> doNothing() {
			return (_, _, _, _, _, _, _, _, _) -> {
			};
		}

		/**
		 * Evaluates one simulated period, adjusting fitness as needed.
		 *
		 * @param parentComponentId the parent component ID
		 * @param period            the {@link GlobalOptimizationContext.Period}
		 * @param gsc               the {@link GlobalScheduleContext}
		 * @param coc               the ControllerOptimizationContext
		 * @param csc               the ControllerScheduleContext
		 * @param ef                the {@link EnergyFlow}
		 * @param mode              the simulated mode
		 * @param fitness           the {@link Fitness.Builder} to update
		 * @param isFinalRun        true if this is the final simulation run
		 */
		void evaluate(String parentComponentId, GlobalOptimizationContext.Period period, GlobalScheduleContext gsc,
				OPTIMIZATION_CONTEXT coc, SCHEDULE_CONTEXT csc, EnergyFlow ef, MODE mode, Fitness.Builder fitness,
				boolean isFinalRun);
	}

	private DifferentModes() {
	}
}
