package io.openems.edge.energy;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.test.TestUtils.createDummyClock;

import java.time.Clock;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.manager.UserEventsEsh;
import io.openems.edge.controller.ess.single.userevent.EssUserEvent;
import io.openems.edge.controller.ess.single.userevent.EssUserEventManager;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
import io.openems.edge.controller.evse.cluster.LogVerbosity;
import io.openems.edge.controller.evse.scheduler.EvseEnergyScheduler;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.test.DummyEnergySchedulable;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;
import io.openems.edge.heat.askoma.HeatAskomaImpl;

public class EnergySchedulerTestUtils {

	private EnergySchedulerTestUtils() {
	}

	public static enum Controller {
		ESS_SINGLE("Ess.Controller.Single", //
				new Factory<EssSingleEshConfig>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<EssSingleEshConfig> configSupplier, Clock clock) {
						return io.openems.edge.controller.ess.single.EnergyScheduler.buildEnergyScheduleHandler(parent,
								context -> {
									final var config = configSupplier.get();
									return new io.openems.edge.controller.ess.single.EnergyScheduler.Config(//
											buildEssLimitControllerEshs(config, context), //
											buildEssSetPointControllerEshs(config, context), //
											config.internalModesForOptimization(), //
											config.surplusChargeObjectiveEnabled(), //
											buildEssUserEventsEsh(config, context), //
											config.isEssChargeFromGridAllowed(), //
											config.isEssDischargeToGridAllowed());
								});
					}

					@Override
					public JsonSerializer<EssSingleEshConfig> getSerializer(Clock clock) {
						return EssSingleEshConfig.serializer();
					}
				}),
		ESS_LIMIT_TOTAL_DISCHARGE("Controller.Ess.LimitTotalDischarge", //
				new Factory<io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler.Config>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler.Config> configSupplier,
							Clock clock) {
						return io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler
								.buildEnergyScheduleHandler(parent, configSupplier);
					}

					@Override
					public JsonSerializer<io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler.Config> getSerializer(
							Clock clock) {
						return io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler.Config.serializer();
					}
				}),
		ESS_FIX_ACTIVE_POWER("Controller.Ess.FixActivePower", //
				new Factory<io.openems.edge.controller.ess.fixactivepower.EnergyScheduler.Config>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<io.openems.edge.controller.ess.fixactivepower.EnergyScheduler.Config> configSupplier,
							Clock clock) {
						return io.openems.edge.controller.ess.fixactivepower.EnergyScheduler
								.buildEnergyScheduleHandler(parent, configSupplier);
					}

					@Override
					public JsonSerializer<io.openems.edge.controller.ess.fixactivepower.EnergyScheduler.Config> getSerializer(
							Clock clock) {
						return io.openems.edge.controller.ess.fixactivepower.EnergyScheduler.Config.serializer();
					}
				}),

		ESS_TIME_OF_USE_TARIFF("Controller.Ess.Time-Of-Use-Tariff", //
				new Factory<io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.Config>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.Config> configSupplier,
							Clock clock) {
						return io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler
								.buildEnergyScheduleHandler(parent, configSupplier);
					}

					@Override
					public JsonSerializer<io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.Config> getSerializer(
							Clock clock) {
						return io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.Config.serializer();
					}
				}),
		EVSE_CLUSTER("Evse.Controller.Cluster", //
				new Factory<EvseEnergyScheduler.ClusterEshConfig>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<EvseEnergyScheduler.ClusterEshConfig> configSupplier, Clock clock) {
						return EvseEnergyScheduler.buildEnergyScheduleHandler(parent, () -> clock, configSupplier);
					}

					@Override
					public JsonSerializer<EvseEnergyScheduler.ClusterEshConfig> getSerializer(Clock clock) {
						return EvseEnergyScheduler.ClusterEshConfig.serializer(clock);
					}
				}),
		HEAT_ASKOMA(HeatAskomaImpl.FACTORY_ID, //
				new Factory<io.openems.edge.heat.askoma.EnergyScheduler.Config>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<io.openems.edge.heat.askoma.EnergyScheduler.Config> configSupplier, Clock clock) {
						return io.openems.edge.heat.askoma.EnergyScheduler.buildEnergyScheduleHandler(parent,
								() -> clock, configSupplier);
					}

					@Override
					public JsonSerializer<io.openems.edge.heat.askoma.EnergyScheduler.Config> getSerializer(
							Clock clock) {
						return io.openems.edge.heat.askoma.EnergyScheduler.Config.serializer(clock);
					}
				}),
		BRAIINS_SINGLE("Controller.BraiinsOS.Single", //
				new Factory<io.openems.edge.braiinsos.EnergyScheduler.Config>() {
					@Override
					public EnergyScheduleHandler getFactory(OpenemsComponent parent,
							Supplier<io.openems.edge.braiinsos.EnergyScheduler.Config> configSupplier, Clock clock) {
						return io.openems.edge.braiinsos.EnergyScheduler.buildEnergyScheduleHandler(parent, () -> clock,
								configSupplier);
					}

					@Override
					public JsonSerializer<io.openems.edge.braiinsos.EnergyScheduler.Config> getSerializer(Clock clock) {
						return io.openems.edge.braiinsos.EnergyScheduler.Config.serializer(clock);
					}
				});

		public final String factoryPid;
		public final Factory<?> factory;

		private Controller(String factoryPid, Factory<?> factory) {
			this.factoryPid = factoryPid;
			this.factory = factory;
		}

		/**
		 * Gets the {@link Controller} enum for the given Factory-PID.
		 * 
		 * @param factoryPid the Factory-PID
		 * @return the {@link Controller}
		 */
		public static Controller fromFactoryPid(String factoryPid) {
			return Stream.of(Controller.values()) //
					.filter(c -> c.factoryPid.equals(factoryPid)) //
					.findFirst() //
					.orElseThrow(() -> new IllegalArgumentException(
							"DummyEnergySchedulable for Factory-PID [" + factoryPid + "] is not implemented"));
		}
	}

	public interface Factory<CONFIG> {
		/**
		 * Creates a new {@link EnergyScheduleHandler} for the given parent component
		 * and configuration supplier.
		 *
		 * @param parent         the parent {@link OpenemsComponent}
		 * @param configSupplier a supplier for the configuration
		 * @param clock          the clock used by the handler
		 * @return a new {@link EnergyScheduleHandler}
		 */
		EnergyScheduleHandler getFactory(OpenemsComponent parent, Supplier<CONFIG> configSupplier, Clock clock);

		/**
		 * Gets a {@link JsonSerializer} for the configuration type.
		 *
		 * @param clock the clock used by the serializer
		 * @return a {@link JsonSerializer} for the configuration type
		 */
		JsonSerializer<CONFIG> getSerializer(Clock clock);

		/**
		 * Creates a factory function for an {@link EnergyScheduleHandler} based on the
		 * given JSON source and clock.
		 *
		 * @param source the source {@link JsonElement} containing the configuration
		 * @param clock  the clock used by the handler and configuration serializer
		 * @return a factory function that takes an {@link OpenemsComponent} and returns
		 *         an {@link EnergyScheduleHandler}
		 */
		public default Function<OpenemsComponent, EnergyScheduleHandler> getEshFactory(JsonElement source,
				Clock clock) {
			return parent -> this.getFactory(parent, () -> this.deserializeConfig(source, clock), clock);
		}

		/**
		 * Deserializes the configuration from the given JSON source using the provided
		 * clock.
		 *
		 * @param source the source {@link JsonElement} containing the configuration
		 * @param clock  the clock used by the handler and configuration serializer
		 * @return the deserialized configuration, or null if the source is null or
		 *         empty
		 */
		public default CONFIG deserializeConfig(JsonElement source, Clock clock) {
			if (source == null || source.isJsonNull()) {
				return null;
			}

			final var serializer = this.getSerializer(clock);
			return serializer.deserialize(source);
		}
	}

	/**
	 * Creates a {@link DummyEnergySchedulable} from a source {@link JsonObject}.
	 * 
	 * @param parentFactoryPid  the Factory-PID
	 * @param parentComponentId the Component-ID
	 * @param source            the source {@link JsonElement}
	 * @param clock             the clock used by the handler and configuration
	 *                          serializer
	 * @return a new {@link DummyEnergySchedulable}
	 * @throws IllegalArgumentException on error
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> createFromJson(String parentFactoryPid,
			String parentComponentId, JsonElement source, Clock clock) throws IllegalArgumentException {
		try {
			return createFromJson(Controller.fromFactoryPid(parentFactoryPid), parentComponentId, source, clock);
		} catch (OpenemsNamedException e) {
			throw new IllegalArgumentException(e.getMessage(), e);
		}
	}

	/**
	 * Creates a {@link DummyEnergySchedulable} from a log message.
	 * 
	 * @param controller        the {@link Controller}
	 * @param parentComponentId the Component-ID
	 * @param source            the source {@link JsonElement}
	 * @param clock             the clock used by the handler and configuration
	 *                          serializer
	 * @return a new {@link DummyEnergySchedulable}
	 * @throws OpenemsNamedException on error
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> createFromJson(Controller controller,
			String parentComponentId, JsonElement source, Clock clock) throws OpenemsNamedException {
		return new DummyEnergySchedulable<>(controller.factoryPid, parentComponentId,
				controller.factory.getEshFactory(source, clock));
	}

	/**
	 * Creates a {@link DummyEnergySchedulable} for a given {@link Controller}.
	 * 
	 * @param controller  the {@link Controller}
	 * @param componentId the Component-ID
	 * @param eshFactory  factory for a {@link EnergyScheduleHandler}
	 * @return a new {@link DummyEnergySchedulable}
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> create(Controller controller,
			String componentId, Function<OpenemsComponent, ? extends EnergyScheduleHandler> eshFactory) {
		return new DummyEnergySchedulable<>(controller.factoryPid, componentId, eshFactory);
	}

	/**
	 * Builds a {@link DummyEnergySchedulable} of Ess.Controller.Single.
	 *
	 * @param componentId                  the Component-ID
	 * @param limitControllers             the limit {@link EssControllerEshConfig
	 *                                     EssControllerEshConfigs}
	 * @param setPointControllers          the set-point
	 *                                     {@link EssControllerEshConfig
	 *                                     EssControllerEshConfigs}
	 * @param internalModesForOptimization the internal {@link EssMode EssModes} for
	 *                                     optimization
	 * @return the {@link DummyEnergySchedulable}
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> dummyEssSingle(//
			String componentId, //
			ImmutableList<EssControllerEshConfig> limitControllers, //
			ImmutableList<EssControllerEshConfig> setPointControllers, //
			ImmutableSet<EssMode> internalModesForOptimization) {
		return create(Controller.ESS_SINGLE, componentId,
				component -> io.openems.edge.controller.ess.single.EnergyScheduler.buildEnergyScheduleHandler(component,
						context -> {
							final var essSingleEshConfig = new EssSingleEshConfig(//
									limitControllers, //
									setPointControllers, //
									internalModesForOptimization, false, ImmutableList.of(), true, true);
							return new io.openems.edge.controller.ess.single.EnergyScheduler.Config(//
									buildEssLimitControllerEshs(essSingleEshConfig, context), //
									buildEssSetPointControllerEshs(essSingleEshConfig, context), //
									internalModesForOptimization, false);
						}));
	}

	/**
	 * Builds a {@link DummyEnergySchedulable} of
	 * Controller.Ess.LimitTotalDischarge.
	 * 
	 * @param componentId the Component-ID
	 * @param minSoc      the configured Min-Soc
	 * @return the {@link DummyEnergySchedulable}
	 */
	protected static DummyEnergySchedulable<? extends EnergyScheduleHandler> dummyEssLimitTotalDischarge(
			String componentId, int minSoc) {
		return create(Controller.ESS_LIMIT_TOTAL_DISCHARGE, componentId,
				cmp -> io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler
						.buildEnergyScheduleHandler(cmp, () -> new io.openems.edge.controller.ess.limittotaldischarge. //
								EnergyScheduler.Config(minSoc)));
	}

	/**
	 * Builds a {@link DummyEnergySchedulable} of Controller.Ess.FixActivePower.
	 * 
	 * @param componentId the Component-ID
	 * @param mode        the
	 *                    {@link io.openems.edge.controller.ess.fixactivepower.enums.Mode}
	 * @param power       the configured power [W]
	 * @param targetSoc   the target state of charge (SoC) for the modes
	 *                    {@link io.openems.edge.controller.ess.fixactivepower.enums.Mode#CHARGE_ONCE}
	 *                    and
	 *                    {@link io.openems.edge.controller.ess.fixactivepower.enums.Mode#DISCHARGE_ONCE}
	 * @return the {@link DummyEnergySchedulable}
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> dummyEssFixActivePower(//
			String componentId, io.openems.edge.controller.ess.fixactivepower.enums.Mode mode, int power,
			Integer targetSoc) {
		return create(Controller.ESS_FIX_ACTIVE_POWER, componentId,
				cmp -> io.openems.edge.controller.ess.fixactivepower.EnergyScheduler //
						.buildEnergyScheduleHandler(cmp, () -> new io.openems.edge.controller.ess.fixactivepower. //
								EnergyScheduler.Config(mode, power, targetSoc)));
	}

	/**
	 * Builds a {@link DummyEnergySchedulable} of Evse.Controller.Cluster.
	 *
	 * @param componentId          the Component-ID
	 * @param distributionStrategy the {@link DistributionStrategy}
	 * @param singleParams         the {@link Params} of Evse.Controller.Single
	 * @return the {@link DummyEnergySchedulable}
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> dummyEvseCluster(String componentId,
			DistributionStrategy distributionStrategy, ImmutableMap<String, Params> singleParams) {
		final var clock = createDummyClock();
		return create(Controller.EVSE_CLUSTER, componentId, cmp -> EvseEnergyScheduler //
				.buildEnergyScheduleHandler(cmp, () -> clock,
						() -> new EvseEnergyScheduler.ClusterEshConfig(distributionStrategy, LogVerbosity.TRACE, false,
								singleParams)));
	}

	private static ImmutableMap<String, LimitControllerEnergyScheduleHandler<?, ?>> buildEssLimitControllerEshs(//
			EssSingleEshConfig config, //
			EssControllerOptimizationContext context) {
		final var result = ImmutableMap.<String, LimitControllerEnergyScheduleHandler<?, ?>>builder();
		for (var ctrl : config.limitControllerEshs()) {
			result.put(ctrl.componentId(),
					(LimitControllerEnergyScheduleHandler<?, ?>) ctrl.buildEssControllerEnergyScheduleHandler(context));
		}
		return result.build();
	}

	private static ImmutableMap<String, SetPointControllerEnergyScheduleHandler<?, ?>> buildEssSetPointControllerEshs(//
			EssSingleEshConfig config, //
			EssControllerOptimizationContext context) {
		final var result = ImmutableMap.<String, SetPointControllerEnergyScheduleHandler<?, ?>>builder();
		for (var ctrl : config.setPointControllerEshs()) {
			result.put(ctrl.componentId(), (SetPointControllerEnergyScheduleHandler<?, ?>) ctrl
					.buildEssControllerEnergyScheduleHandler(context));
		}
		return result.build();
	}

	private static UserEventsEsh<EssUserEvent> buildEssUserEventsEsh(//
			EssSingleEshConfig config, //
			EssControllerOptimizationContext context) {
		if (config.jsCalendar().isEmpty() || context.goc().periods().isEmpty()) {
			return UserEventsEsh.empty();
		}
		final var firstPeriodTime = context.goc().periods().getFirst().time();
		final var taskClock = Clock.fixed(firstPeriodTime.toInstant(), firstPeriodTime.getZone());
		final var manager = new EssUserEventManager(taskClock);
		try {
			manager.setStoredEventsByJsCalendar(config.jsCalendar());
			final var periodInfos = context.goc().periods().toUserEventPeriodInfos();
			return manager.createEshSnapshot(periodInfos);
		} finally {
			manager.dispose();
		}
	}

	private record EssSingleEshConfig(//
			ImmutableList<EssControllerEshConfig> limitControllerEshs, //
			ImmutableList<EssControllerEshConfig> setPointControllerEshs, //
			ImmutableSet<EssMode> internalModesForOptimization, //
			boolean surplusChargeObjectiveEnabled, //
			ImmutableList<JSCalendar.Task<StoredUserEvent.GenericPayload>> jsCalendar, //
			boolean isEssChargeFromGridAllowed, //
			boolean isEssDischargeToGridAllowed) {

		static JsonSerializer<EssSingleEshConfig> serializer() {
			final var serializer = EssControllerEshConfig.serializer();
			final var taskSerializer = JSCalendar.Task.serializer(StoredUserEvent.GenericPayload.serializer());
			return jsonObjectSerializer(json -> new EssSingleEshConfig(//
					json.getImmutableList("limitControllers", serializer), //
					json.getImmutableList("setPointControllers", serializer), //
					ImmutableSet.copyOf(
							json.getImmutableList("internalModesForOptimization", e -> e.getAsEnum(EssMode.class))), //
					json.getOptionalBoolean("surplusChargeObjectiveEnabled").orElse(true), //
					json.getOptionalImmutableList("jsCalendar", taskSerializer).orElse(ImmutableList.of()), //
					json.getOptionalBoolean("isEssChargeFromGridAllowed").orElse(true), //
					json.getOptionalBoolean("isEssDischargeToGridAllowed").orElse(true)), //
					_ -> {
						throw new UnsupportedOperationException(
								"Serialization is not supported for EssSingleEshConfig");
					});
		}
	}

	public record EssControllerEshConfig(String factoryPid, String componentId, Object config) {

		EssControllerEnergyScheduleHandler<?, ?> buildEssControllerEnergyScheduleHandler(
				EssControllerOptimizationContext context) {
			return switch (this.factoryPid) {
			case "Controller.Ess.EmergencyCapacityReserve" -> io.openems.edge.controller.ess.emergencycapacityreserve.//
					EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
							(io.openems.edge.controller.ess.emergencycapacityreserve.EnergyScheduler.Config) this.config);
			case "Controller.Symmetric.Balancing" -> io.openems.edge.controller.ess.balancing.//
					EnergyScheduler.buildEssControllerEnergyScheduleHandler();
			case "Controller.Ess.Time-Of-Use-Tariff" -> io.openems.edge.controller.ess.timeofusetariff.//
					EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(((Set<?>) this.config).stream()
							.map(EssMode.class::cast).collect(ImmutableSet.toImmutableSet()));
			case "Controller.Ess.GridOptimizedCharge" -> io.openems.edge.controller.ess.gridoptimizedcharge.//
					EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(context, ((Set<?>) this.config)
							.stream().map(EssMode.class::cast).collect(ImmutableSet.toImmutableSet()));
			default -> throw new IllegalArgumentException("Unknown ESS controller with factoryPid: " + this.factoryPid);
			};
		}

		private static JsonSerializer<EssControllerEshConfig> serializer() {
			return jsonObjectSerializer(json -> new EssControllerEshConfig(//
					json.getString("factoryPid"), //
					json.getString("componentId"), //
					parseSource(json)), //
					_ -> {
						throw new UnsupportedOperationException(
								"Serialization is not supported for EssControllerEshConfig");
					});
		}

		private static Object parseSource(io.openems.common.jsonrpc.serialization.JsonObjectPath json) {
			final var factoryPid = json.getString("factoryPid");
			return switch (factoryPid) {
			case "Controller.Ess.EmergencyCapacityReserve" ->
				io.openems.edge.controller.ess.emergencycapacityreserve.EnergyScheduler.Config.serializer()
						.deserialize(json.get());
			case "Controller.Symmetric.Balancing" -> null;
			case "Controller.Ess.Time-Of-Use-Tariff", "Controller.Ess.GridOptimizedCharge" ->
				ImmutableSet.copyOf(json.getImmutableList("modes", e -> e.getAsEnum(EssMode.class)));
			default -> throw new IllegalArgumentException("Unknown ESS controller with factoryPid: " + factoryPid);
			};
		}
	}
}
