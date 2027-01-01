package io.openems.edge.controller.evse.scheduler;

import static com.google.common.collect.ImmutableMap.toImmutableMap;
import static io.openems.common.utils.IntUtils.minInt;
import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static io.openems.common.utils.JsonUtils.toJsonArray;
import static io.openems.edge.controller.evse.cluster.powerdistribute.EvsePowerDistributionManager.SumExcessPowerSupplier.ESS_PRIORITY_SOC_THRESHOLD;
import static io.openems.edge.controller.evse.scheduler.EshUtils.generateModes;

import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.types.IndexRange;
import io.openems.edge.common.component.ClockProvider;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.userevent.manager.UserEventsEsh;
import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.cluster.LogVerbosity;
import io.openems.edge.controller.evse.cluster.powerdistribute.EvsePowerDistributionManager;
import io.openems.edge.controller.evse.cluster.powerdistribute.RunParams;
import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.single.EvseSingleState;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.userevent.EvseUserEvent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes.JointMode;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;

public class EvseEnergyScheduler {

	public static final Fitness.CustomConstraint EVSE_AMOUNT_OF_SHORT_CHARGE_OR_NOT_CHARGE_STATES = new Fitness.CustomConstraint(
			"EVSE_AMOUNT_OF_SHORT_CHARGE_OR_NOT_CHARGE_STATES", //
			Fitness.CustomConstraint.Position.AFTER_HARD_CONSTRAINT_VIOLATIONS, //
			Fitness.CustomConstraint.Direction.LOWER_IS_BETTER);

	public static final Fitness.CustomConstraint EVSE_AMOUNT_OF_SHORT_PHASE_SWITCHES = new Fitness.CustomConstraint(
			"EVSE_AMOUNT_OF_SHORT_PHASE_SWITCHES", //
			Fitness.CustomConstraint.Position.AFTER_HARD_CONSTRAINT_VIOLATIONS, //
			Fitness.CustomConstraint.Direction.LOWER_IS_BETTER);

	public static record OptimizationContextSingle(//
			Params params, //
			UserEventsEsh<EvseUserEvent> userEventsEsh, //
			EvseUserEventManager.EshContext eventsEshContext) {
	}

	public static record OptimizationContext(//
			ClusterEshConfig clusterConfig, //
			Clock clock, //
			ImmutableList<OptimizationContextSingle> singles, //
			JointModes<Mode> modes) {
	}

	public static record ClusterScheduleContext(ImmutableMap<String, SingleScheduleContext> singleCscs) {

		/**
		 * Gets the {@link SingleScheduleContext} of the given Component.
		 * 
		 * @param componentId the Component-ID
		 * @return the csc
		 */
		public SingleScheduleContext getCsc(String componentId) {
			return this.singleCscs.get(componentId);
		}
	}

	public static class EvsePenaltyTracker {
		private final EshPhaseResolver phaseResolver;
		private final Clock clock;

		protected int amountOfShortChargeOrNotChargeStates = 0;
		protected int amountOfSinglePeriodPhaseSwitches = 0;

		private boolean isCurrentlyCharging;
		private IndexRange lastChargeStart;
		private IndexRange lastChargeStop;
		private EshPhaseResolver.EshResolvedPhase lastPhase;
		private int periodsWithCurrentPhase;

		private static final int SHORT_CHARGE_PERIODS_THRESHOLD = 2;

		public EvsePenaltyTracker(Params params, Clock clock) {
			this.phaseResolver = EshPhaseResolver.create(params);
			this.clock = clock;

			if (params.state() == EvseSingleState.CHARGING) {
				final var chargeStart = params.chargeSession().getTimeSinceThisChargeStarted();
				if (chargeStart != null && chargeStart.isBefore(this.clock.instant())) {
					var chargeDuration = Duration.between(chargeStart, this.clock.instant());
					if (chargeDuration.toSeconds() > 60 * 5) {
						// We only assume charging if the charge duration is longer than 5 minutes,
						// otherwise we assume that the EV was just connected and the charging has not
						// started yet.
						this.isCurrentlyCharging = true;
						this.lastChargeStart = new IndexRange((int) (chargeDuration.toSeconds() / (60L * 15) * -1), 0);
					}
				}
			}
		}

		/**
		 * Tracks the charging and not charging durations based on the power of each
		 * period.
		 *
		 * @param period the current period
		 * @param mode   the mode of the current period
		 * @param power  the power in W of the current period
		 */
		public void onPeriod(GlobalOptimizationContext.Period period, Mode mode, int power) {
			this.trackPhase(this.phaseResolver.getPhase(mode, power));
			this.trackCharging(power > 0, period);
		}

		private void trackPhase(EshPhaseResolver.EshResolvedPhase phase) {
			if (this.lastPhase == null) {
				this.periodsWithCurrentPhase = 1;
			} else if (this.lastPhase.isPhaseSwitchVeryLikely(phase)) {
				if (this.periodsWithCurrentPhase == 1) {
					this.amountOfSinglePeriodPhaseSwitches++;
				}
				this.periodsWithCurrentPhase = 1;
			} else {
				this.periodsWithCurrentPhase++;
			}
			this.lastPhase = phase;
		}

		private void trackCharging(boolean isCharging, GlobalOptimizationContext.Period period) {
			if (isCharging) {
				if (!this.isCurrentlyCharging) {
					if (this.lastChargeStop != null) {
						this.trackNotChargingDuration(period.indexRange().from() - this.lastChargeStop.from());
					}

					this.isCurrentlyCharging = true;
					this.lastChargeStart = period.indexRange();
				}
			} else {
				if (this.isCurrentlyCharging) {
					if (this.lastChargeStart != null) {
						this.trackChargingDuration(period.indexRange().from() - this.lastChargeStart.from());
					}

					this.isCurrentlyCharging = false;
					this.lastChargeStop = period.indexRange();
				}
			}
		}

		private void trackChargingDuration(int periodsInThisState) {
			if (periodsInThisState <= SHORT_CHARGE_PERIODS_THRESHOLD) {
				this.amountOfShortChargeOrNotChargeStates++;
			}
		}

		private void trackNotChargingDuration(int periodsInThisState) {
			if (periodsInThisState <= SHORT_CHARGE_PERIODS_THRESHOLD) {
				this.amountOfShortChargeOrNotChargeStates++;
			}
		}
	}

	public static class SingleScheduleContext {
		private final OptimizationContextSingle singleCoc;
		public final EvsePenaltyTracker penaltyTracker;
		public final EshSchedule<EvseUserEvent> userEventsEshSchedule;
		public final ChargeSession chargeSession;

		public SingleScheduleContext(OptimizationContextSingle singleCoc, Clock clock) {
			this.singleCoc = singleCoc;
			this.penaltyTracker = new EvsePenaltyTracker(singleCoc.params(), clock);
			this.chargeSession = singleCoc.params.chargeSession().copy();
			this.userEventsEshSchedule = singleCoc.userEventsEsh().createRun();
		}

		public Params getParams() {
			return this.singleCoc.params;
		}

		/**
		 * Applies the charged energy of the current period to the
		 * {@link ChargeSession}.
		 *
		 * @param chargedWh the charged energy in Wh
		 */
		public void applyCharge(int chargedWh) {
			this.chargeSession.addChargedWh(chargedWh);
		}
	}

	/**
	 * Builds the {@link EnergyScheduleHandler}.
	 * 
	 * <p>
	 * This is public so that it can be used by the EnergyScheduler integration
	 * test.
	 * 
	 * @param parent                the parent {@link OpenemsComponent}
	 * @param clockProvider         a {@link ClockProvider}
	 * @param clusterConfigSupplier supplier for {@link ClusterEshConfig}
	 * @return a {@link EnergyScheduleHandler}
	 */
	public static EshWithDifferentModes<JointMode<Mode>, OptimizationContext, ClusterScheduleContext> buildEnergyScheduleHandler(
			OpenemsComponent parent, ClockProvider clockProvider, Supplier<ClusterEshConfig> clusterConfigSupplier) {
		return EnergyScheduleHandler.WithDifferentModes
				.<JointMode<Mode>, OptimizationContext, ClusterScheduleContext>create(parent) //
				.setSerializer(ClusterEshConfig.serializer(clockProvider.getClock()), clusterConfigSupplier) //

				.setOptimizationContext(goc -> {
					final var clusterConfig = clusterConfigSupplier.get();

					final var singlesBuilder = ImmutableList.<OptimizationContextSingle>builder();
					for (var params : clusterConfig.singleParams().values()) {
						final var userEventsEsh = params.userEvents()
								.createEshSnapshot(goc.periods().toUserEventPeriodInfos());
						final var eventsEshContext = new EvseUserEventManager.EshContext();
						for (var event : userEventsEsh.getBaseEventInstances()) {
							event.buildEshDetails(eventsEshContext);
						}

						singlesBuilder.add(new OptimizationContextSingle(params, userEventsEsh, eventsEshContext));
					}

					final var singles = singlesBuilder.build();
					final var modes = generateModes(singles);

					return new OptimizationContext(clusterConfig, goc.clock(), singles, modes);
				})

				.setModes((_, coc) -> coc.modes()) //

				.setScheduleContext(coc -> {
					return new ClusterScheduleContext(coc.singles.stream() //
							.collect(toImmutableMap(//
									e -> e.params().ctrlSingleId(), // Component-ID
									e -> new SingleScheduleContext(e, coc.clock))));
				}) //

				.setSimulator((_, period, gsc, coc, csc, ef, mode, _, isFinalRun) -> {

					final int surplusPower;
					final var totalEnergy = gsc.goc.ess().totalEnergy();
					if (coc.clusterConfig.surplusEssHasPriority() && totalEnergy > 0
							&& (gsc.ess.getInitialEnergy() * 100L) / totalEnergy <= ESS_PRIORITY_SOC_THRESHOLD) {
						surplusPower = period.duration().convertEnergyToPower(ef.getSurplusAfterEss());
					} else {
						surplusPower = period.duration().convertEnergyToPower(ef.getSurplus());
					}
					final var runParams = buildRunParams(csc, period, mode);
					final var actualModesPerComponent = runParams.stream() //
							.collect(ImmutableMap.toImmutableMap(//
									p -> p.params().ctrlSingleId(), //
									RunParams::mode));

					final var distributionManager = new EvsePowerDistributionManager(runParams,
							coc.clusterConfig.distributionStrategy, null, coc.clusterConfig.logVerbosity,
							new EvsePowerDistributionManager.StaticExcessPowerSupplier(surplusPower), gsc.goc.clock());

					var simulationResult = distributionManager.runSimulation();
					for (var entry : simulationResult.entrySet()) {
						var power = period.duration().convertPowerToEnergy(entry.getValue().getSetPointInWatt());
						var actualManagedConsumption = ef.addManagedConsumption(entry.getKey(), power);

						var singleCsc = csc.getCsc(entry.getKey());
						singleCsc.applyCharge(actualManagedConsumption);
						singleCsc.penaltyTracker.onPeriod(period, actualModesPerComponent.get(entry.getKey()),
								entry.getValue().getSetPointInWatt());

						var activeEvent = singleCsc.userEventsEshSchedule.getEventByPeriod(period.indexRange());
						if (activeEvent != null) {
							activeEvent.trackChargedEnergy(actualManagedConsumption,
									getEventScheduleEditor(singleCsc, activeEvent, period.indexRange()));
						}
					}

					if (isFinalRun) {
						return coc.modes().streamAll() //
								// Find JointMode with all Modes same
								.filter(jm -> jm.mode().mode().submodes().equals(actualModesPerComponent)) //
								.findFirst().map(jm -> jm.mode().mode()) //
								.orElse(null);
					} else {
						return mode;
					}
				})

				.setEvaluator((_, period, gsc, _, csc, _, _, fitness, _) -> {
					if (period == gsc.goc.periods().getLast()) {

						for (var single : csc.singleCscs.values()) {
							for (var event : single.userEventsEshSchedule.getEvents()) {
								event.evaluateWholeEshRun(fitness);
							}

							fitness.addCustomConstraint(EVSE_AMOUNT_OF_SHORT_CHARGE_OR_NOT_CHARGE_STATES,
									single.penaltyTracker.amountOfShortChargeOrNotChargeStates);
							fitness.addCustomConstraint(EVSE_AMOUNT_OF_SHORT_PHASE_SWITCHES,
									single.penaltyTracker.amountOfSinglePeriodPhaseSwitches);
						}
					}
				}) //

				.build();
	}

	private static ImmutableList<RunParams> buildRunParams(ClusterScheduleContext csc,
			GlobalOptimizationContext.Period period, JointMode<Mode> eshMode) {
		var paramsBuilder = ImmutableList.<RunParams>builderWithExpectedSize(csc.singleCscs().size());
		for (var single : csc.singleCscs().values()) {
			paramsBuilder.add(buildRunParams(single, period, eshMode));
		}
		return paramsBuilder.build();
	}

	private static RunParams buildRunParams(SingleScheduleContext single, GlobalOptimizationContext.Period period,
			JointMode<Mode> eshMode) {
		var options = buildRunParamsOptions(single, period);

		var event = single.userEventsEshSchedule.getEventByPeriod(period.indexRange());
		if (event == null) {
			return new RunParams(single.getParams(), single.getParams().mode(), options);
		}

		var runContext = new EvseUserEventManager.RunContext(//
				eshMode.getMode(single.getParams().ctrlSingleId()), //
				single.getParams().mode(), //
				single.getParams().createApplySetPointForAllPhases(), //
				single.getParams().combinedAbilities().chargePointAbilities().isEvConnected() //
		);
		if (event.isExecutionPossible(runContext)) {
			event.run(runContext, getEventScheduleEditor(single, event, period.indexRange()));
		}

		final var targetMode = runContext.getModeToApply() != null ? runContext.getModeToApply()
				: single.getParams().mode();
		return new RunParams(single.getParams(), targetMode, options);
	}

	private static RunParams.Options buildRunParamsOptions(SingleScheduleContext single,
			GlobalOptimizationContext.Period period) {
		var options = RunParams.Options.builder();

		// Restrict maximum power limit based on session energy limit and EV capacity
		var sessionLimit = minInt(single.getParams().combinedAbilities().electricVehicleAbilities().capacity(),
				single.getParams().sessionEnergyLimit());
		var remainingWh = Math.max(0, sessionLimit - single.chargeSession.getChargedWh());
		if (remainingWh < single.getParams().combinedAbilities().applySetPoint().max()) {
			options.withMaxPower(period.duration().convertEnergyToPower(remainingWh));
		}

		return options.build();
	}

	private static ScheduleEditor getEventScheduleEditor(SingleScheduleContext single, EvseUserEvent userEvent,
			IndexRange periodRange) {
		return new ScheduleEditor() {
			@Override
			public void markEventAsCompleted() {
				single.userEventsEshSchedule.markEventAsCompleted(periodRange.increment(1), userEvent);
			}
		};
	}

	public static record ClusterEshConfig(//
			DistributionStrategy distributionStrategy, //
			LogVerbosity logVerbosity, //
			boolean surplusEssHasPriority, //
			ImmutableMap<String, Params> singleParams) {

		/**
		 * Creates a {@link ClusterEshConfig} from the given parameters.
		 * 
		 * @param distributionStrategy  the {@link DistributionStrategy}
		 * @param logVerbosity          the {@link LogVerbosity}
		 * @param surplusEssHasPriority whether storage has priority over surplus
		 *                              charging
		 * @param singleParams          the {@link Params} of all Single-Controllers
		 * @return the created {@link ClusterEshConfig}
		 */
		public static ClusterEshConfig from(//
				DistributionStrategy distributionStrategy, //
				LogVerbosity logVerbosity, //
				boolean surplusEssHasPriority, //
				ImmutableList<Params> singleParams) {
			return new ClusterEshConfig(distributionStrategy, logVerbosity, surplusEssHasPriority, singleParams.stream() //
					.collect(toImmutableMap(Params::ctrlSingleId, p -> p)));
		}

		/**
		 * Gets the {@link Params} of the given Component.
		 * 
		 * @param componentId the Component-ID
		 * @return the Params
		 */
		public Params getSingleParams(String componentId) {
			return this.singleParams.get(componentId);
		}

		/**
		 * Returns a {@link JsonSerializer} for a {@link ClusterEshConfig}.
		 *
		 * @param clock the {@link Clock}
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<ClusterEshConfig> serializer(Clock clock) {
			return JsonSerializerUtil.jsonObjectSerializer(json -> {
				return ClusterEshConfig.from(//
						json.getEnum("distributionStrategy", DistributionStrategy.class), //
						LogVerbosity.NONE, //
						json.getOptionalBoolean("surplusEssHasPriority").orElse(false), //
						json.getImmutableList("params", Params.serializer(clock)) //
				);
			}, obj -> {
				return buildJsonObject() //
						.addProperty("distributionStrategy", obj.distributionStrategy) //
						.addProperty("surplusEssHasPriority", obj.surplusEssHasPriority) //
						.add("params", obj.singleParams.values().stream() //
								.map(Params.serializer(clock)::serialize) //
								.collect(toJsonArray())) //
						.build();
			});
		}
	}

	private EvseEnergyScheduler() {
	}

}