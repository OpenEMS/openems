package io.openems.edge.controller.ess.single;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static io.openems.edge.controller.ess.single.ControllerEssSingle.isInternalMode;
import static io.openems.edge.energy.api.EnergyUtils.energyToSoc;

import java.util.Collection;
import java.util.EnumSet;
import java.util.function.Function;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.userevent.manager.UserEventsEsh;
import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.controller.ess.single.userevent.EssUserEvent;
import io.openems.edge.controller.ess.single.userevent.EssUserEventRunContext;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;

public final class EnergyScheduler {

	private EnergyScheduler() {
	}

	public record Config(//
			ImmutableMap<String, LimitControllerEnergyScheduleHandler<?, ?>> limitControllerEshsByControllerId, //
			ImmutableMap<String, SetPointControllerEnergyScheduleHandler<?, ?>> setPointControllerEshsByControllerId, //
			ImmutableSet<EssMode> internalModesForOptimization, //
			boolean surplusChargeObjectiveEnabled, //
			UserEventsEsh<EssUserEvent> userEventsEsh, //
			boolean chargeFromGridAllowed, //
			boolean dischargeToGridAllowed) {

		public Config(//
				ImmutableMap<String, LimitControllerEnergyScheduleHandler<?, ?>> limitControllerEshsByControllerId, //
				ImmutableMap<String, SetPointControllerEnergyScheduleHandler<?, ?>> setPointControllerEshsByControllerId, //
				ImmutableSet<EssMode> internalModesForOptimization, //
				boolean surplusChargeObjectiveEnabled) {
			this(limitControllerEshsByControllerId, setPointControllerEshsByControllerId, internalModesForOptimization,
					surplusChargeObjectiveEnabled, UserEventsEsh.empty(), false, false);
		}
	}

	public record SetPointControllerEshs(//
			ImmutableMap<String, SetPointControllerEnergyScheduleHandler<?, ?>> byControllerId, //
			ImmutableMap<EssMode, SetPointControllerEnergyScheduleHandler<?, ?>> byMode) {

		static SetPointControllerEshs from(//
				ImmutableMap<String, SetPointControllerEnergyScheduleHandler<?, ?>> byControllerId) {
			final var byModeBuilder = ImmutableMap.<EssMode, SetPointControllerEnergyScheduleHandler<?, ?>>builder();
			byControllerId.values().forEach(esh -> {
				esh.getModes().forEach(mode -> byModeBuilder.put(mode, esh));
			});

			return new SetPointControllerEshs(byControllerId, byModeBuilder.build());
		}
	}

	public record OptimizationContext(//
			ImmutableMap<String, LimitControllerEnergyScheduleHandler<?, ?>> limitControllerEshsByControllerId, //
			SetPointControllerEshs setPointControllerEshs, //
			ImmutableSet<EssMode> internalModesForOptimization, //
			boolean surplusChargeObjectiveEnabled, //
			EssControllerOptimizationContext essContext, //
			UserEventsEsh<EssUserEvent> userEventsEsh, //
			boolean chargeFromGridAllowed, //
			boolean dischargeToGridAllowed) {

		static OptimizationContext from(EssControllerOptimizationContext context, Config config) {
			return new OptimizationContext(//
					config.limitControllerEshsByControllerId(), //
					SetPointControllerEshs.from(config.setPointControllerEshsByControllerId()), //
					config.internalModesForOptimization(), //
					config.surplusChargeObjectiveEnabled(), //
					context, //
					config.userEventsEsh(), //
					config.chargeFromGridAllowed(), //
					config.dischargeToGridAllowed());
		}
	}

	public record ScheduleContext(//
			ImmutableMap<EssControllerEnergyScheduleHandler<?, ?>, EssControllerEnergyScheduleHandler.ScheduleContext> essControllerCscs, //
			EshSchedule<EssUserEvent> userEventsSchedule) {
	}

	/**
	 * Builds the {@link EnergyScheduleHandler}.
	 *
	 * @param parent        the parent {@link OpenemsComponent}
	 * @param configFactory factory for {@link Config}
	 * @return a {@link EnergyScheduleHandler}
	 */
	public static EshWithDifferentModes<EssMode, OptimizationContext, ScheduleContext> buildEnergyScheduleHandler(//
			OpenemsComponent parent, //
			Function<EssControllerOptimizationContext, Config> configFactory) {
		return EnergyScheduleHandler.WithDifferentModes.<EssMode, OptimizationContext, ScheduleContext>create(parent)//

				.setOptimizationContext(goc -> {
					final var context = EssControllerOptimizationContext.from(goc);
					final var config = configFactory.apply(context);
					return OptimizationContext.from(context, config);
				})//

				.setModes((_, coc) -> {
					final var modesForOptimization = EnumSet.noneOf(EssMode.class);

					// Internal ControllerEssSingle modes
					modesForOptimization.addAll(//
							coc.internalModesForOptimization());

					// Modes provided by external SetPointControllers
					coc.setPointControllerEshs()//
							.byControllerId()//
							.values()//
							.forEach(esh -> modesForOptimization.addAll(//
									esh.getModesForOptimization()));

					return new DifferentModes.Modes.SingleModes<>(//
							new DifferentModes.Modes.Channels(//
									new ChannelAddress(parent.id(), ControllerEssSingle.ChannelId.ACTUAL_MODE.id()), //
									null), //
							EnumSet.allOf(EssMode.class).stream()//
									.map(mode -> new DifferentModes.Modes.SingleModes.SingleMode<>(//
											mode, //
											modesForOptimization.contains(mode), //
											preferenceRankFor(mode)))//
									.collect(toImmutableList()));
				})//

				.setScheduleContext(coc -> {
					final var cscsBuilder = ImmutableMap.<EssControllerEnergyScheduleHandler<?, ?>, EssControllerEnergyScheduleHandler.ScheduleContext>builder();
					addScheduleContexts(cscsBuilder, coc.setPointControllerEshs().byControllerId().values());
					addScheduleContexts(cscsBuilder, coc.limitControllerEshsByControllerId().values());
					return new ScheduleContext(cscsBuilder.build(), coc.userEventsEsh().createRun());
				})//

				.setSimulatorBeforeControllers((_, period, gsc, coc, csc, ef, mode, _) -> {
					// Simulate limit controllers
					for (var esh : coc.limitControllerEshsByControllerId().values()) {
						simulate(esh, csc, period, gsc, ef, mode);
					}

					// Reserve surplus for ESS charging according to the selected mode
					if (isInternalMode(mode)) {
						simulateInternalModeBeforeControllers(ef, mode);
					} else {
						final var esh = coc.setPointControllerEshs().byMode().get(mode);
						if (esh != null) {
							simulateBeforeControllers(esh, csc, period, gsc, ef, mode);
						}
					}
				})//

				.setSimulator((_, period, gsc, coc, csc, ef, mode, _, isFinalRun) -> {
					// Snapshot after limits, before setpoints, used for post-processing
					final var efAfterLimits = isFinalRun ? EnergyFlow.Model.copyOf(ef) : null;

					final var userEventOverride = evaluateUserEvent(period, gsc, coc, csc);
					final var hasUserEventMode = userEventOverride != null && userEventOverride.getMode() != null;
					final var effectiveMode = hasUserEventMode ? userEventOverride.getMode() : mode;
					final var eventPower = hasUserEventMode ? userEventOverride.getPowerW() : null;

					if (isInternalMode(effectiveMode)) {
						simulateInternalMode(period, gsc, ef, effectiveMode, eventPower);

					} else {
						final var esh = coc.setPointControllerEshs().byMode().get(effectiveMode);
						if (esh != null) {
							simulate(esh, csc, period, gsc, ef, effectiveMode);
						}
					}

					if (!isFinalRun || ForceEssModes.isMode(effectiveMode)) {
						return effectiveMode;
					}

					// Post-process to correct the displayed mode
					final var finalEf = ef.solve();
					var postProcessedMode = effectiveMode;

					for (var esh : coc.limitControllerEshsByControllerId().values()) {
						postProcessedMode = esh.postProcess(//
								period, //
								gsc, //
								finalEf, //
								postProcessedMode, //
								EnergyFlow.Model.copyOf(efAfterLimits));
					}

					for (var esh : coc.setPointControllerEshs().byControllerId().values()) {
						postProcessedMode = esh.postProcess(//
								period, //
								gsc, //
								finalEf, //
								postProcessedMode, //
								EnergyFlow.Model.copyOf(efAfterLimits));
					}

					postProcessedMode = GridSellEssModes.postProcess(//
							postProcessedMode, //
							finalEf, //
							EnergyFlow.Model.copyOf(efAfterLimits));

					return StandardEssModes.postProcess(postProcessedMode, period, gsc, finalEf);
				})//

				.setEvaluator((_, period, gsc, coc, csc, ef, mode, fitness, _) -> {
					for (var event : csc.userEventsSchedule().getEvents()) {
						event.evaluatePeriod(period, gsc, ef, fitness);
					}
					if (coc.surplusChargeObjectiveEnabled()) {
						coc.essContext().surplusChargeTarget().evaluate(period, gsc, ef, fitness);
					}
					for (var esh : coc.setPointControllerEshs().byControllerId().values()) {
						esh.evaluate(period, gsc, ef, mode, fitness);
					}
				})//

				.build();
	}

	@VisibleForTesting
	static Integer preferenceRankFor(EssMode mode) {
		return switch (mode) {
		case LIMIT_CHARGE -> 1;
		case BALANCING -> 2;
		case DELAY_DISCHARGE, DELAY_CHARGE -> 3;
		case DISCHARGE_CONSUMPTION -> 4;
		case CHARGE_FROM_GRID_25 -> 5;
		case CHARGE_FROM_GRID_50 -> 6;
		case CHARGE_FROM_GRID_75 -> 7;
		case CHARGE_FROM_GRID_100 -> 8;
		case DISCHARGE_TO_GRID -> 9;
		default -> 10;
		};
	}

	private static void addScheduleContexts(//
			ImmutableMap.Builder<EssControllerEnergyScheduleHandler<?, ?>, EssControllerEnergyScheduleHandler.ScheduleContext> builder, //
			Collection<? extends EssControllerEnergyScheduleHandler<?, ?>> eshs) {
		for (var esh : eshs) {
			final var csc = esh.createScheduleContext();
			if (csc != null) {
				builder.put(esh, csc);
			}
		}
	}

	private static EssUserEventRunContext evaluateUserEvent(//
			GlobalOptimizationContext.Period period, //
			GlobalScheduleContext gsc, //
			OptimizationContext coc, //
			ScheduleContext csc) {
		final var schedule = csc.userEventsSchedule();
		final var activeEvent = schedule.getEventByPeriod(period.indexRange());
		if (activeEvent == null) {
			return null;
		}
		final var simulatedSoc = energyToSoc(gsc.ess.getInitialEnergy(), gsc.goc.ess().totalEnergy());
		final var runContext = new EssUserEventRunContext(simulatedSoc, coc.chargeFromGridAllowed(),
				coc.dischargeToGridAllowed());
		if (!activeEvent.isExecutionPossible(runContext)) {
			return null;
		}
		activeEvent.run(runContext, () -> schedule.markEventAsCompleted(period.indexRange().from(), activeEvent));
		return runContext;
	}

	private static void simulateInternalModeBeforeControllers(//
			EnergyFlow.Model ef, //
			EssMode mode) {

		if (StandardEssModes.isMode(mode) || GridSellEssModes.isMode(mode)) {
			ef.reserveEssSurplusCharge(0);
			return;
		}

		throw new IllegalArgumentException("Unsupported internal ESS mode: " + mode);
	}

	private static void simulateInternalMode(//
			GlobalOptimizationContext.Period period, //
			GlobalScheduleContext gsc, //
			EnergyFlow.Model ef, //
			EssMode mode, //
			Integer eventPower) {

		if (StandardEssModes.isMode(mode)) {
			StandardEssModes.simulate(mode, period, gsc, ef);
			return;
		}

		if (GridSellEssModes.isMode(mode)) {
			GridSellEssModes.simulate(mode, period, ef);
			return;
		}

		if (ForceEssModes.isMode(mode)) {
			ForceEssModes.simulate(mode, eventPower, period, ef);
			return;
		}

		throw new IllegalArgumentException("Unsupported internal ESS mode: " + mode);
	}

	private static <//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
					void simulateBeforeControllers(//
							SetPointControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> essControllerEsh, //
							ScheduleContext csc, //
							GlobalOptimizationContext.Period period, //
							GlobalScheduleContext gsc, //
							EnergyFlow.Model ef, //
							EssMode mode) {
		@SuppressWarnings("unchecked")
		final var essControllerCsc = (SCHEDULE_CONTEXT) csc.essControllerCscs().get(essControllerEsh);
		essControllerEsh.simulateBeforeControllers(period, gsc, essControllerCsc, ef, mode);
	}

	private static <//
			OPTIMIZATION_CONTEXT extends EssController.OptimizationContext, //
			SCHEDULE_CONTEXT extends EssControllerEnergyScheduleHandler.ScheduleContext> //
					void simulate(//
							EssControllerEnergyScheduleHandler<OPTIMIZATION_CONTEXT, SCHEDULE_CONTEXT> essControllerEsh, //
							ScheduleContext csc, //
							GlobalOptimizationContext.Period period, //
							GlobalScheduleContext gsc, //
							EnergyFlow.Model ef, //
							EssMode mode) {
		@SuppressWarnings("unchecked")
		final var essControllerCsc = (SCHEDULE_CONTEXT) csc.essControllerCscs().get(essControllerEsh);
		essControllerEsh.simulate(period, gsc, essControllerCsc, ef, mode);
	}
}