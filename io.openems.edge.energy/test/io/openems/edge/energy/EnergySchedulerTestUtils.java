package io.openems.edge.energy;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.test.TestUtils.createDummyClock;

import java.time.Clock;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.ess.fixactivepower.EnergyScheduler;
import io.openems.edge.controller.evse.cluster.DistributionStrategy;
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

	private static final Clock CLOCK = createDummyClock();

	public static enum Controller {
		ESS_SINGLE("Ess.Controller.Single", //
				new Factory<>(//
						(comp, configSupplier) -> io.openems.edge.controller.ess.single.EnergyScheduler
								.buildEnergyScheduleHandler(comp, context -> {
									final var config = configSupplier.get();
									return new io.openems.edge.controller.ess.single.EnergyScheduler.Config(//
											buildEssLimitControllerEshs(config, context), //
											buildEssSetPointControllerEshs(config, context), //
											config.internalModesForOptimization(), //
											config.surplusChargeObjectiveEnabled());
								}), //
						EssSingleEshConfig.serializer())),
		ESS_LIMIT_TOTAL_DISCHARGE("Controller.Ess.LimitTotalDischarge", //
				new Factory<>(//
						io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler::buildEnergyScheduleHandler,
						io.openems.edge.controller.ess.limittotaldischarge.EnergyScheduler.Config.serializer())),
		ESS_FIX_ACTIVE_POWER("Controller.Ess.FixActivePower", //
				new Factory<>(//
						EnergyScheduler::buildEnergyScheduleHandler,
						io.openems.edge.controller.ess.fixactivepower.EnergyScheduler.Config.serializer())),
		EVSE_CLUSTER("Evse.Controller.Cluster", //
				new Factory<>(//
						(comp, conf) -> io.openems.edge.controller.evse.cluster.EnergyScheduler
								.buildEnergyScheduleHandler(comp, () -> CLOCK, conf),
						io.openems.edge.controller.evse.cluster.EnergyScheduler.ClusterEshConfig.serializer(CLOCK))),
		HEAT_ASKOMA(HeatAskomaImpl.FACTORY_ID, //
				new Factory<>(//
						(comp, conf) -> io.openems.edge.heat.askoma.EnergyScheduler.buildEnergyScheduleHandler(comp,
								() -> CLOCK, conf),
						io.openems.edge.heat.askoma.EnergyScheduler.Config.serializer(CLOCK))),
		BRAIINS_SINGLE("Controller.BraiinsOS.Single", //
				new Factory<>(//
						(comp, conf) -> io.openems.edge.braiinsos.EnergyScheduler.buildEnergyScheduleHandler(comp,
								() -> CLOCK, conf),
						io.openems.edge.braiinsos.EnergyScheduler.Config.serializer(CLOCK)));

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

	private record Factory<CONFIG>(
			BiFunction<OpenemsComponent, Supplier<CONFIG>, ? extends EnergyScheduleHandler> factory,
			JsonSerializer<CONFIG> serializer) {

		@SuppressWarnings("unchecked")
		public <ESH> Function<OpenemsComponent, ESH> getEshFactory(JsonElement source) {
			return parent -> (ESH) this.factory.apply(parent, //
					() -> source == null || source.isJsonNull() //
							? null //
							: this.serializer.deserialize(source));
		}
	}

	/**
	 * Creates a {@link DummyEnergySchedulable} from a source {@link JsonObject}.
	 * 
	 * @param parentFactoryPid  the Factory-PID
	 * @param parentComponentId the Component-ID
	 * @param source            the source {@link JsonElement}
	 * @return a new {@link DummyEnergySchedulable}
	 * @throws IllegalArgumentException on error
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> createFromJson(String parentFactoryPid,
			String parentComponentId, JsonElement source) throws IllegalArgumentException {
		try {
			return createFromJson(Controller.fromFactoryPid(parentFactoryPid), parentComponentId, source);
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
	 * @return a new {@link DummyEnergySchedulable}
	 * @throws OpenemsNamedException on error
	 */
	public static DummyEnergySchedulable<? extends EnergyScheduleHandler> createFromJson(Controller controller,
			String parentComponentId, JsonElement source) throws OpenemsNamedException {
		return new DummyEnergySchedulable<>(controller.factoryPid, parentComponentId,
				controller.factory.getEshFactory(source));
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
									internalModesForOptimization, false);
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
		return create(Controller.EVSE_CLUSTER, componentId,
				cmp -> io.openems.edge.controller.evse.cluster.EnergyScheduler //
						.buildEnergyScheduleHandler(cmp, () -> CLOCK, () -> new io.openems.edge.controller.evse.cluster. //
								EnergyScheduler.ClusterEshConfig(distributionStrategy, singleParams)));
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

	private record EssSingleEshConfig(//
			ImmutableList<EssControllerEshConfig> limitControllerEshs, //
			ImmutableList<EssControllerEshConfig> setPointControllerEshs, //
			ImmutableSet<EssMode> internalModesForOptimization, //
			boolean surplusChargeObjectiveEnabled) {

		static JsonSerializer<EssSingleEshConfig> serializer() {
			final var serializer = EssControllerEshConfig.serializer();
			return jsonObjectSerializer(json -> new EssSingleEshConfig(//
					json.getImmutableList("limitControllers", serializer), //
					json.getImmutableList("setPointControllers", serializer), //
					ImmutableSet.copyOf(
							json.getImmutableList("internalModesForOptimization", e -> e.getAsEnum(EssMode.class))), //
					json.getOptionalBoolean("surplusChargeObjectiveEnabled").orElse(true)), //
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
