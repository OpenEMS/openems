package io.openems.edge.controller.evse;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.type.Phase.SingleOrThreePhase.THREE_PHASE;
import static java.util.Arrays.stream;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import io.openems.common.exceptions.OpenemsRuntimeException;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.test.TimeLeapClock;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.controller.evse.cluster.ControllerEvseClusterImpl;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.single.CombinedAbilities;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.evse.single.ControllerEvseSingleImpl;
import io.openems.edge.controller.evse.single.EvseSingleState;
import io.openems.edge.controller.evse.single.LogVerbosity;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.single.PhaseSwitching;
import io.openems.edge.controller.evse.single.Types.History;
import io.openems.edge.controller.evse.test.DummyControllerEvseSingle;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.controller.test.ControllerTest;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointAbilities;
import io.openems.edge.evse.api.chargepoint.dummy.DummyEvseChargePoint;
import io.openems.edge.evse.api.chargepoint.test.DummyElectricVehicle;
import io.openems.edge.evse.api.common.ApplySetPoint;
import io.openems.edge.evse.api.electricvehicle.Profile.ElectricVehicleAbilities;

public class TestUtils {

	private TestUtils() {
	}

	public record ClusterSut(TimeLeapClock clock, ControllerTest test, ControllerEvseClusterImpl cluster,
			SingleSut... singles) {
	}

	/**
	 * Generates a {@link ClusterSut}.
	 * 
	 * @param clusterConfig a callback for Cluster-Config
	 * @param singleConfigs a callback for Single-Config
	 * @return the {@link ClusterSut}
	 * @throws Exception on error
	 */
	@SafeVarargs
	public static ClusterSut generateClusterSut(
			Consumer<io.openems.edge.controller.evse.cluster.MyConfig.Builder> clusterConfig,
			Consumer<io.openems.edge.controller.evse.single.MyConfig.Builder>... singleConfigs) throws Exception {

		final var clock = createDummyClock();
		final var singleConfigCounter = new AtomicInteger(0);
		final var singleSuts = stream(singleConfigs) //
				.map(config -> generateSingleSut(clock, singleConfigCounter.getAndIncrement(), config)) //
				.toArray(SingleSut[]::new);
		final var myConfig = io.openems.edge.controller.evse.cluster.MyConfig.create() //
				.setId("ctrlEvseCluster0") //
				.setDistributionStrategy(DistributionStrategy.EQUAL_POWER) //
				.setCtrlIds("ctrlEvseSingle0") //
				.setLogVerbosity(io.openems.edge.controller.evse.cluster.LogVerbosity.NONE);
		clusterConfig.accept(myConfig);

		final var ctrlCluster = new ControllerEvseClusterImpl();
		final var test = new ControllerTest(ctrlCluster) //
				.addReference("sum", new DummySum()) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("ctrls", stream(singleSuts) //
						.map(SingleSut::ctrlSingle) //
						.toList()); //
		stream(singleSuts).map(SingleSut::chargePoint) //
				.forEach(cp -> test.addComponent(cp));
		stream(singleSuts).map(SingleSut::electricVehicle) //
				.forEach(ev -> test.addComponent(ev));
		test.activate(myConfig.build());

		return new ClusterSut(clock, test, ctrlCluster, singleSuts);
	}

	public record SingleSut(ControllerTest test, ControllerEvseSingleImpl ctrlSingle, DummyEvseChargePoint chargePoint,
			DummyElectricVehicle electricVehicle) {
	}

	/**
	 * Generates a {@link SingleSut}.
	 * 
	 * @param config a MyConfig callback
	 * @return {@link SingleSut}
	 * @throws OpenemsRuntimeException on error
	 */
	public static SingleSut generateSingleSut(Consumer<io.openems.edge.controller.evse.single.MyConfig.Builder> config)
			throws OpenemsRuntimeException {
		return generateSingleSut(createDummyClock(), 0, config);
	}

	/**
	 * Generates a {@link SingleSut}.
	 * 
	 * @param clock  the {@link Clock}
	 * @param count  sets the Component-ID
	 * @param config a MyConfig callback
	 * @return {@link SingleSut}
	 * @throws OpenemsRuntimeException on error
	 */
	public static SingleSut generateSingleSut(Clock clock, int count,
			Consumer<io.openems.edge.controller.evse.single.MyConfig.Builder> config) throws OpenemsRuntimeException {
		final var ctrlSingle = new ControllerEvseSingleImpl();
		final var chargePoint = new DummyEvseChargePoint("chargePoint0");
		final var electricVehicle = new DummyElectricVehicle("electricVehicle0");
		final var myConfig = io.openems.edge.controller.evse.single.MyConfig.create() //
				.setId("ctrlEvseSingle" + count) //
				.setMode(Mode.MINIMUM) //
				.setChargePointId("chargePoint0") //
				.setElectricVehicleId("electricVehicle0") //
				.setPhaseSwitching(PhaseSwitching.DISABLE) //
				.setOneShot("") //
				.setJsCalendar("[]") //
				.setManualEnergySessionLimit(10_000) //
				.setLogVerbosity(LogVerbosity.NONE);
		config.accept(myConfig);

		try {
			final var test = new ControllerTest(ctrlSingle) //
					.addReference("componentManager", new DummyComponentManager(clock)) //
					.addReference("chargePoint", chargePoint) //
					.addReference("electricVehicle", electricVehicle) //
					.activate(myConfig.build());
			return new SingleSut(test, ctrlSingle, chargePoint, electricVehicle);
		} catch (Exception e) {
			throw new OpenemsRuntimeException(e);
		}
	}

	public static final class CtrlBuilder {
		private final ChargePointAbilities.Builder chargePointAbilities = ChargePointAbilities.create() //
				.setApplySetPoint(new ApplySetPoint.Ability.MilliAmpere(THREE_PHASE, 6000, 16000)) //
				.setIsReadyForCharging(true);
		private final ElectricVehicleAbilities.Builder electricVehicleAbilities = ElectricVehicleAbilities.create() //
				.setCapacity(64000) //
				.setSinglePhaseLimitInMilliAmpere(6000, 32000) //
				.setThreePhaseLimitInMilliAmpere(6000, 16000); //
		private final Clock clock;

		private String ctrlSingleId = "ctrlEvseSingle0";
		private String chargePointId = "evseChargePoint0";
		private Mode mode = Mode.ZERO;
		private Integer activePower = null;
		private ChargeSession chargeSession;
		private Integer sessionEnergyLimit = null;
		private Long probableNextPhaseSwitchEpochSeconds = null;
		private History history = new History();
		private PhaseSwitching phaseSwitching = PhaseSwitching.DISABLE;
		private Integer externalMinChargePower = null;
		private Integer externalMaxChargePower = null;
		private Integer externalStaticChargePower = null;
		private Consumer<CombinedAbilities.Builder> combinedAbilitiesCallback;
		private EvseSingleState state;
		private JSCalendar.Tasks<StoredUserEvent.GenericPayload> tasks;

		public CtrlBuilder(Clock clock) {
			this.clock = clock;
			this.chargeSession = ChargeSession.create(clock);
		}

		public CtrlBuilder setCtrlSingleId(String ctrlSingleId) {
			this.ctrlSingleId = ctrlSingleId;
			return this;
		}

		public CtrlBuilder setChargePointId(String chargePointId) {
			this.chargePointId = chargePointId;
			return this;
		}

		public CtrlBuilder setMode(Mode mode) {
			this.mode = mode;
			return this;
		}

		public CtrlBuilder setActivePower(int activePower) {
			this.activePower = activePower;
			return this;
		}

		public CtrlBuilder setChargeSession(ChargeSession chargeSession) {
			this.chargeSession = chargeSession;
			return this;
		}

		public CtrlBuilder setSessionEnergy(int sessionEnergy) {
			this.chargeSession = ChargeSession.create(this.clock, sessionEnergy);
			return this;
		}

		public CtrlBuilder setSessionEnergyLimit(Integer sessionEnergyLimit) {
			this.sessionEnergyLimit = sessionEnergyLimit;
			return this;
		}

		public CtrlBuilder setProbableNextPhaseSwitchEpochSeconds(Long probableNextPhaseSwitchEpochSeconds) {
			this.probableNextPhaseSwitchEpochSeconds = probableNextPhaseSwitchEpochSeconds;
			return this;
		}

		public CtrlBuilder setHistory(History history) {
			this.history = history;
			return this;
		}

		public CtrlBuilder setPhaseSwitching(PhaseSwitching phaseSwitching) {
			this.phaseSwitching = phaseSwitching;
			return this;
		}

		public CtrlBuilder setExternalMinChargePower(Integer externalMinChargePower) {
			this.externalMinChargePower = externalMinChargePower;
			return this;
		}

		public CtrlBuilder setExternalMaxChargePower(Integer externalMaxChargePower) {
			this.externalMaxChargePower = externalMaxChargePower;
			return this;
		}

		public CtrlBuilder setExternalStaticChargePower(Integer externalStaticChargePower) {
			this.externalStaticChargePower = externalStaticChargePower;
			return this;
		}

		public CtrlBuilder setChargePointAbilities(Consumer<ChargePointAbilities.Builder> chargePointAbilities) {
			chargePointAbilities.accept(this.chargePointAbilities);
			return this;
		}

		public CtrlBuilder setElectricVehicleAbilities(
				Consumer<ElectricVehicleAbilities.Builder> electricVehicleAbilities) {
			electricVehicleAbilities.accept(this.electricVehicleAbilities);
			return this;
		}

		public CtrlBuilder setCombinedAbilities(Consumer<CombinedAbilities.Builder> combinedAbilitiesCallback) {
			this.combinedAbilitiesCallback = combinedAbilitiesCallback;
			return this;
		}

		public CtrlBuilder setTasks(JSCalendar.Tasks<StoredUserEvent.GenericPayload> tasks) {
			this.tasks = tasks;
			return this;
		}

		public CtrlBuilder setState(EvseSingleState state) {
			this.state = state;
			return this;
		}

		public DummyControllerEvseSingle build() {
			var combinedAbilities = CombinedAbilities.createFrom(this.chargePointAbilities.build(),
					this.electricVehicleAbilities.build());
			if (this.combinedAbilitiesCallback != null) {
				this.combinedAbilitiesCallback.accept(combinedAbilities);
			}
			final var builtCombinedAbilities = combinedAbilities.build();

			var userEventManager = EvseUserEventManager.byTasks(this.tasks, this.clock,
					new EvseUserEventManager.EvseState(builtCombinedAbilities.chargePointAbilities().isEvConnected(),
							this.chargeSession));

			var params = new Params(this.ctrlSingleId, this.chargePointId, this.mode, this.activePower,
					this.chargeSession, this.sessionEnergyLimit, this.history, this.state, this.phaseSwitching,
					builtCombinedAbilities, new Params.ExternalLimits(this.externalMinChargePower,
							this.externalMaxChargePower, this.externalStaticChargePower),
					userEventManager);

			var ctrl = new DummyControllerEvseSingle(this.ctrlSingleId) //
					.withParams(params);

			if (this.probableNextPhaseSwitchEpochSeconds != null) {
				ctrl.channel(ControllerEvseSingle.ChannelId.PROBABLE_NEXT_PHASE_SWITCH_EPOCH_SECONDS)
						.setNextValue(this.probableNextPhaseSwitchEpochSeconds);
			}
			return ctrl;
		}
	}

	/**
	 * Generates a {@link DummyControllerEvseSingle} via {@link CtrlBuilder}.
	 *
	 * @param clock the {@link Clock}
	 * @return a new {@link CtrlBuilder}
	 */
	public static CtrlBuilder createSingleCtrl(Clock clock) {
		return new CtrlBuilder(clock);
	}
}
