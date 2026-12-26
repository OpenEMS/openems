package io.openems.edge.energy.optimizer;

import static io.jenetics.engine.Limits.byFixedGeneration;
import static io.openems.edge.energy.api.EnergyUtils.filterEshsWithDifferentModes;
import static io.openems.edge.energy.api.EnergyUtils.socToEnergy;
import static io.openems.edge.energy.api.test.DummyGlobalOptimizationContext.CLOCK;
import static io.openems.edge.energy.api.test.DummyGlobalOptimizationContext.TIME;
import static io.openems.edge.energy.optimizer.SimulationResult.EMPTY_SIMULATION_RESULT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedSet;

import io.jenetics.util.RandomRegistry;
import io.openems.common.types.ChannelAddress;
import io.openems.common.types.OptionsEnum;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.test.DummyController;
import io.openems.edge.energy.api.Environment;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.handler.DifferentModes.InitialPopulation;
import io.openems.edge.energy.api.handler.DifferentModes.Modes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes.JointMode;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.SingleModes;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.energy.api.handler.OneMode;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext.Period;
import io.openems.edge.energy.api.simulation.periods.Periods;
import io.openems.edge.energy.api.test.DummyGlobalOptimizationContext;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;
import io.openems.edge.meter.api.ElectricityMeter;

public class SimulatorTest {

	public static final EnergyScheduleHandler.WithOnlyOneMode ESH0 = //
			new OneMode.Builder<Integer, Void>("Controller.Dummy", "esh0") //
					.setOptimizationContext(goc -> goc.ess().totalEnergy()) //
					.setSimulator((_, _, gsc, _, _, ef, _) -> {
						var minEnergy = socToEnergy(gsc.goc.ess().totalEnergy(), 10 /* [%] */);
						ef.setEssLessOrEquals(Math.max(0, gsc.ess.getInitialEnergy() - minEnergy));
					}) //
					.build();

	public static final ManagedSymmetricEss ESS = new DummyManagedSymmetricEss("ess0") //
			.withMaxApparentPower(10_000) //
			.withAllowedChargePower(8_000) //
			.withAllowedDischargePower(8_000) //
			.withCapacity(22_000);

	public static final EshWithDifferentModes<//
			EssMode, //
			io.openems.edge.controller.ess.single.EnergyScheduler.OptimizationContext, //
			io.openems.edge.controller.ess.single.EnergyScheduler.ScheduleContext> //
	ESH_ESS_SINGLE_CTRL = //
			io.openems.edge.controller.ess.single.EnergyScheduler //
					.buildEnergyScheduleHandler(new DummyController("ctrlEssSingle0"), //
							_ -> new io.openems.edge.controller.ess.single.EnergyScheduler.Config(//
									ImmutableMap.of(), //
									ImmutableMap.of(//
											"ctrlBalancing0",
											io.openems.edge.controller.ess.balancing.EnergyScheduler
													.buildEssControllerEnergyScheduleHandler(), //
											"ctrlTimeOfUseTariff0",
											io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler
													.buildSetPointControllerEnergyScheduleHandler(ImmutableSet
															.of(EssMode.DELAY_DISCHARGE, EssMode.CHARGE_FROM_GRID_25))), //
									ImmutableSet.of(), false));

	protected static enum Esh2State implements OptionsEnum {
		FOO(1, "Foo"), //
		BAR(2, "Bar");

		private final int value;
		private final String name;

		private Esh2State(int value, String name) {
			this.value = value;
			this.name = name;
		}

		@Override
		public int getValue() {
			return this.value;
		}

		@Override
		public String getName() {
			return this.name;
		}

		@Override
		public OptionsEnum getUndefined() {
			return FOO;
		}
	}

	public static final EshWithDifferentModes<Esh2State, Void, Void> ESH2 = //
			new DifferentModes.Builder<Esh2State, Void, Void>("Controller.Dummy", "esh2") //
					.setModes(() -> new SingleModes<Esh2State>(null, Esh2State.values())) //
					.setInitialPopulationsProvider((goc, _, _) -> {
						return ImmutableSortedSet.of(//
								new InitialPopulation<Esh2State>(goc.periods().stream() //
										.map(p -> p.index() % 3 == 0 //
												? Esh2State.BAR //
												: Esh2State.FOO) //
										.toArray(Esh2State[]::new)));
					}) //
					.build();

	public static final EshWithDifferentModes<JointMode<io.openems.edge.controller.evse.single.Mode>, Void, Void> ESH_EVSE_CLUSTER = //
			new DifferentModes.Builder<JointMode<io.openems.edge.controller.evse.single.Mode>, Void, Void>(//
					"Evse.Controller.Cluster", //
					"ctrlEvseCluster0") //
					.setModes(() -> new JointModes<io.openems.edge.controller.evse.single.Mode>(//
							ImmutableMap.of(//
									"ctrlEvseSingle0", new Modes.Channels(//
											new ChannelAddress(//
													"ctrlEvseSingle0", //
													ControllerEvseSingle.ChannelId.ACTUAL_MODE.id()), //
											new ChannelAddress(//
													"evseChargePoint0", //
													ElectricityMeter.ChannelId.ACTIVE_POWER.id())), //
									"ctrlEvseSingle1", new Modes.Channels(//
											new ChannelAddress(//
													"ctrlEvseSingle1", //
													ControllerEvseSingle.ChannelId.ACTUAL_MODE.id()), //
											new ChannelAddress(//
													"evseChargePoint1", //
													ElectricityMeter.ChannelId.ACTIVE_POWER.id()))), //
							ImmutableList.of(//
									new JointMode<>(//
											ImmutableMap.of(//
													"ctrlEvseSingle0", //
													io.openems.edge.controller.evse.single.Mode.FORCE, //
													"ctrlEvseSingle1", //
													io.openems.edge.controller.evse.single.Mode.SURPLUS), //
											true, //
											null)))) //
					.build();

	public static final GlobalOptimizationContext GOC = DummyGlobalOptimizationContext.fromHandlers(ESH0,
			ESH_ESS_SINGLE_CTRL, ESH2, ESH_EVSE_CLUSTER);

	public static final Simulator DUMMY_SIMULATOR = //
			new Simulator(GOC);

	public static final SimulationResult DUMMY_PREVIOUS_RESULT = //
			SimulationResult.fromQuarters(//
					GOC, //
					new int[] { 3, 2, 1 }, //
					0, //
					0);

	@BeforeEach
	void before() {
		// Make reproducible results
		System.setProperty("io.jenetics.util.defaultRandomGenerator", "Random");
		RandomRegistry.random(new Random(123));
	}

	/**
	 * Generates a dummy {@link SimulationResult}.
	 *
	 * @return the {@link SimulationResult}
	 */
	public static SimulationResult generateDummySimulationResult() {
		final var simulator = DUMMY_SIMULATOR;
		final var result = new AtomicReference<OptimizationResult>();

		simulator.runOptimization(//
				() -> EMPTY_SIMULATION_RESULT, //
				() -> false /* current period is not fixed */, //
				engine -> engine //
						.populationSize(1), //
				stream -> stream //
						.limit(byFixedGeneration(1)), //
				result::set);

		final var optimizationResult = result.get();
		assertNotNull(optimizationResult);
		assertEquals(OptimizationResult.Type.FINAL, optimizationResult.type());

		return optimizationResult.simulationResult();
	}

	@Test
	void testPeriods_shouldHaveCorrectIndexes_whenGlobalOptimizationContextIsCreated() {
		final var periods = GOC.periods();
		int expectedIndex = 0;

		for (var i = 0; i < periods.size(); i++) {
			final var period = periods.get(i);

			assertEquals(i, period.index(), "Index is not set correctly");

			if (i < 24) {
				assertInstanceOf(Period.Quarter.class, period);
				expectedIndex++;
			} else {
				assertInstanceOf(Period.Hour.class, period);

				final var quarterPeriods = ((Period.Hour) period).quarterPeriods();

				for (var j = 0; j < 4; j++) {
					final var quarterPeriod = quarterPeriods.get(j);
					assertInstanceOf(Period.Quarter.class, quarterPeriod);
					assertEquals(expectedIndex, quarterPeriod.index(), "Index is not set correctly");
					expectedIndex++;
				}
			}
		}
	}

	@Test
	void testRunOptimization_shouldSimulateQuarterlySchedule_whenNoOptimizableEshExists() {
		final var goc = DummyGlobalOptimizationContext.fromHandlers(ESH0);
		final var simulator = new Simulator(goc);
		final var result = new AtomicReference<OptimizationResult>();
		final var resultCount = new AtomicInteger();

		simulator.runOptimization(//
				() -> EMPTY_SIMULATION_RESULT, //
				() -> false, //
				null, //
				null, //
				optimizationResult -> {
					result.set(optimizationResult);
					resultCount.incrementAndGet();
				});

		final var optimizationResult = result.get();
		assertNotNull(optimizationResult);
		assertEquals(1, resultCount.get());
		assertEquals(OptimizationResult.Type.FINAL, optimizationResult.type());
		assertEquals(1, optimizationResult.simulationResult().simulationsCounter());
		assertEquals(0, optimizationResult.simulationResult().generationsCounter());
		assertTrue(optimizationResult.simulationResult().eshsWithOnlyOneMode().contains(ESH0));
		assertEquals(//
				Periods.copyOfQuarterly(goc.periods()).size(), //
				optimizationResult.simulationResult().periods().size());
		assertTrue(optimizationResult.simulationResult().periods().values().stream() //
				.allMatch(period -> period.period() instanceof Period.Quarter));
	}

	@Test
	void testRunOptimization_shouldCreateExpectedSchedules_whenSingleGenerationIsEvaluated() {
		final var simulationResult = generateDummySimulationResult();

		assertEquals(3, simulationResult.schedules().size());

		simulationResult.schedules() //
				.forEach(EnergyScheduleHandler.WithDifferentModes::applySchedule);

		assertEquals("BALANCING", ESH_ESS_SINGLE_CTRL.getCurrentPeriod().mode().toString());
		assertEquals("FOO", ESH2.getCurrentPeriod().mode().toString());
		assertEquals("ctrlEvseSingle0:FORCE+ctrlEvseSingle1:SURPLUS",
				ESH_EVSE_CLUSTER.getCurrentPeriod().mode().toString());
	}

	@ParameterizedTest
	@CsvSource({ "1200, 400, 100, 2", "400, 400, 100, 1", "300, 300, 0, 1" })
	void testSimulation_shouldClampConsumptionAndCountViolations_whenSimulatingSupplyLimits(
			final int predictedConsumption, final int expectedConsumption, final int expectedGrid,
			final int expectedViolations) {
		final var periods = Periods.builder(Environment.TEST) //
				.addPeriodIfValid(TIME, null, 200, predictedConsumption, 100., null) //
				.addPeriodIfValid(TIME.plusMinutes(15), null, 0, 1200, 100., null) //
				.build();
		final var goc = new GlobalOptimizationContext(//
				CLOCK, Environment.TEST, TIME, //
				ImmutableList.of(), ImmutableList.of(), //
				new GlobalOptimizationContext.Grid(400, 400, 400,
						io.openems.common.jscalendar.JSCalendar.Tasks.empty()), //
				new GlobalOptimizationContext.Ess(100, 1000, 400, 400), //
				periods);

		final var result = SimulationResult.fromQuarters(goc, new int[] { 0, 0 }, 0, 0);

		assertEquals(2, result.periods().size());
		assertEquals(expectedViolations, result.fitness().hardConstraintViolations());

		final var first = result.periods().get(TIME);
		assertEquals(expectedConsumption, first.energyFlow().getUnmanagedConsumption());
		assertEquals(200, first.energyFlow().getProduction());
		assertEquals(100, first.energyFlow().getEss());
		assertEquals(expectedGrid, first.energyFlow().getGrid());
		assertEquals(predictedConsumption, first.period().data().consumption().orElseThrow().riskAdjusted());

		final var second = result.periods().get(TIME.plusMinutes(15));
		assertEquals(0, second.essInitialEnergy());
		assertEquals(100, second.energyFlow().getUnmanagedConsumption());
		assertEquals(0, second.energyFlow().getProduction());
		assertEquals(0, second.energyFlow().getEss());
		assertEquals(100, second.energyFlow().getGrid());
		assertEquals(1200, second.period().data().consumption().orElseThrow().riskAdjusted());
	}

	@Test
	void testSimulation_shouldPreferBalancing_whenGridBuyPriceIsFlatNegative() {
		final var goc = createSinglePeriodContextWithGridBuyPrice(-50.0);
		final var modeCombinations = ModeCombinations.fromGlobalOptimizationContext(goc);

		final int balancingModeIndex = findModeCombinationIndex(modeCombinations, "BALANCING");
		final int chargeGridModeIndex = findModeCombinationIndex(modeCombinations, "CHARGE_FROM_GRID_25");

		final var balancingResult = SimulationResult.fromQuarters(//
				goc, //
				new int[] { balancingModeIndex }, //
				0, //
				0);

		final var chargeGridResult = SimulationResult.fromQuarters(//
				goc, //
				new int[] { chargeGridModeIndex }, //
				0, //
				0);

		final var balancingPeriod = //
				balancingResult.periods().firstEntry().getValue();

		final var chargeGridPeriod = //
				chargeGridResult.periods().firstEntry().getValue();

		assertEquals(0, balancingPeriod.energyFlow().getEss());

		assertTrue(//
				chargeGridPeriod.energyFlow().getEss() < 0);

		assertTrue(//
				chargeGridResult.fitness().gridBuyCostScore() //
						> balancingResult.fitness().gridBuyCostScore());
	}

	@Test
	void testSimulation_shouldUseConfiguredRoundTripEfficiency_whenChargingFromGrid() {
		final double builtInModel = getChargeFromGridCost(null);
		final double lossless = getChargeFromGridCost(100);
		final double lowEfficiency = getChargeFromGridCost(50);

		assertTrue(lossless < builtInModel);
		assertTrue(lowEfficiency > builtInModel);
	}

	private static double getChargeFromGridCost(Integer roundTripEfficiency) {
		final var goc = createSinglePeriodContextWithGridBuyPrice(100.0, roundTripEfficiency);
		final var modeCombinations = ModeCombinations.fromGlobalOptimizationContext(goc);
		final int chargeGridModeIndex = findModeCombinationIndex(modeCombinations, "CHARGE_FROM_GRID_25");
		return SimulationResult.fromQuarters(goc, new int[] { chargeGridModeIndex }, 0, 0) //
				.fitness().gridBuyCostScore();
	}

	@Test
	void testSimulate_shouldCallPreProcessPeriodOnlyOncePerPeriod() {
		final var preProcessCalls = new AtomicInteger();
		final var beforeMode = new AtomicReference<Esh2State>();
		final var simulateMode = new AtomicReference<Esh2State>();
		final var evaluateMode = new AtomicReference<Esh2State>();

		final var esh = new DifferentModes.Builder<Esh2State, Void, Void>("Controller.Dummy", "ctrlPreProcess0") //
				.setModes(() -> new SingleModes<Esh2State>(null, Esh2State.values())) //
				.setPreProcessor((_, _, _) -> {
					preProcessCalls.incrementAndGet();
					return Esh2State.BAR;
				}) //
				.setSimulatorBeforeControllers((_, _, _, _, _, _, mode, _) -> beforeMode.set(mode)) //
				.setSimulator((_, _, _, _, _, _, mode, _, _) -> {
					simulateMode.set(mode);
					return mode;
				}) //
				.setEvaluator((_, _, _, _, _, _, mode, _, _) -> evaluateMode.set(mode)) //
				.build();

		final var eshs = ImmutableList.<EnergyScheduleHandler>of(esh);
		final var periods = Periods.builder(Environment.TEST) //
				.addPeriodIfValid(TIME, null, 0, 1000, 100., null) //
				.build();
		final var goc = new GlobalOptimizationContext(//
				CLOCK, Environment.TEST, TIME, eshs, //
				filterEshsWithDifferentModes(eshs).collect(ImmutableList.toImmutableList()), //
				new GlobalOptimizationContext.Grid(20_000, 20_000, 19_000,
						io.openems.common.jscalendar.JSCalendar.Tasks.empty()), //
				new GlobalOptimizationContext.Ess(2_200, 22_000, 16_000, 16_000), //
				periods);
		esh.initialize(goc);

		SimulationResult.fromQuarters(goc, new int[] { 0 }, 0, 0);

		assertEquals(1, preProcessCalls.get());
		assertEquals(Esh2State.BAR, beforeMode.get());
		assertEquals(Esh2State.BAR, simulateMode.get());
		assertEquals(Esh2State.BAR, evaluateMode.get());
	}

	private static int findModeCombinationIndex(//
			ModeCombinations modeCombinations, //
			String modeName) {
		return modeCombinations.combinations().stream() //
				.filter(c -> c.modes().stream() //
						.anyMatch(m -> modeName.equals(m.name()))) //
				.mapToInt(ModeCombinations.ModeCombination::index) //
				.findFirst() //
				.orElseThrow(() -> new IllegalStateException(//
						"Mode not found: " + modeName));
	}

	private static GlobalOptimizationContext createSinglePeriodContextWithGridBuyPrice(double price) {
		return createSinglePeriodContextWithGridBuyPrice(price, null);
	}

	private static GlobalOptimizationContext createSinglePeriodContextWithGridBuyPrice(double price,
			Integer roundTripEfficiency) {
		final var eshs = ImmutableList.<EnergyScheduleHandler>of(ESH0, ESH_ESS_SINGLE_CTRL);
		final var periods = Periods.builder(Environment.TEST) //
				.addPeriodIfValid(//
						TIME, //
						null, //
						0, //
						1000, //
						price, //
						null) //
				.build();

		return new GlobalOptimizationContext(//
				CLOCK, //
				Environment.TEST, //
				TIME, //
				eshs, //
				filterEshsWithDifferentModes(eshs) //
						.collect(ImmutableList.toImmutableList()), //
				new GlobalOptimizationContext.Grid(//
						20_000, //
						20_000, //
						19_000, //
						io.openems.common.jscalendar.JSCalendar.Tasks.empty()), //
				new GlobalOptimizationContext.Ess(//
						2_200, //
						22_000, //
						16_000, //
						16_000, //
						roundTripEfficiency), //
				periods);
	}
}
