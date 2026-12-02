package io.openems.edge.controller.ess.emergencycapacityreserve;

import static io.openems.common.jsonrpc.serialization.JsonSerializerUtil.jsonObjectSerializer;
import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static io.openems.edge.energy.api.EnergyUtils.socToEnergy;

import java.util.function.Supplier;

import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;

public final class EnergyScheduler {

	public record Config(Integer minSoc, boolean isEssChargeFromGridAllowed) {

		/**
		 * Returns a {@link JsonSerializer} for a {@link Config}.
		 *
		 * @return the created {@link JsonSerializer}
		 */
		public static JsonSerializer<Config> serializer() {
			return jsonObjectSerializer(Config.class, json -> {
				return new Config(//
						json.getOptionalInt("minSoc").orElse(null), //
						json.getOptionalBoolean("isEssChargeFromGridAllowed").orElse(false) //
				);
			}, obj -> {
				return buildJsonObject() //
						.addPropertyIfNotNull("minSoc", obj.minSoc) //
						.addProperty("isEssChargeFromGridAllowed", obj.isEssChargeFromGridAllowed) //
						.build();
			});
		}
	}

	public record OptimizationContext(int minEnergy, boolean isEssChargeFromGridAllowed)
			implements EssController.OptimizationContext {

		static OptimizationContext from(GlobalOptimizationContext goc, Config config) {
			if (config == null || config.minSoc() == null) {
				return null;
			}

			final int minEnergy = socToEnergy(goc.ess().totalEnergy(), config.minSoc());
			return new OptimizationContext(minEnergy, config.isEssChargeFromGridAllowed());
		}
	}

	/**
	 * Builds the standalone handler used while the reserve runs independently.
	 *
	 * @param parent         the parent component
	 * @param configSupplier supplier for the reserve configuration
	 * @return the standalone schedule handler
	 */
	public static EnergyScheduleHandler.WithOnlyOneMode buildEnergyScheduleHandler(OpenemsComponent parent,
			Supplier<Config> configSupplier) {
		return EnergyScheduleHandler.WithOnlyOneMode.<OptimizationContext, Void>create(parent) //
				.setSerializer(Config.serializer(), configSupplier) //
				.setOptimizationContext(goc -> OptimizationContext.from(goc, configSupplier.get())) //
				.setSimulator((_, _, gsc, coc, _, ef, _) -> {
					if (coc != null) {
						applyReserveLimit(gsc.ess.getInitialEnergy(), coc, ef);
					}
				}) //
				.build();
	}

	/**
	 * Builds the {@link LimitControllerEnergyScheduleHandler}.
	 *
	 * @param goc    the {@link GlobalOptimizationContext}
	 * @param config the {@link Config}
	 * @return a {@link LimitControllerEnergyScheduleHandler}
	 */
	public static LimitControllerEnergyScheduleHandler<OptimizationContext, EmptyScheduleContext> buildEssControllerEnergyScheduleHandler(//
			GlobalOptimizationContext goc, Config config) {
		return LimitControllerEnergyScheduleHandler.<OptimizationContext, EmptyScheduleContext>create()//

				.setOptimizationContext(OptimizationContext.from(goc, config))//

				.setSimulator((_, gsc, coc, _, ef) -> {
					if (coc == null) {
						return;
					}
					applyReserveLimit(gsc.ess.getInitialEnergy(), coc, ef);
				})//

				.setPostProcessor((_, gsc, coc, finalEf, mode, efAfterLimit) -> {
					if (coc == null || gsc.ess.getInitialEnergy() > coc.minEnergy()) {
						return mode;
					}
					final var reserveLimit = applyReserveLimit(gsc.ess.getInitialEnergy(), coc, efAfterLimit);
					return finalEf.getEss() == reserveLimit //
							? EssMode.EMERGENCY_CAPACITY_RESERVE //
							: mode;
				})//

				.build();
	}

	private static int applyReserveLimit(int initialEnergy, OptimizationContext coc, EnergyFlow.Model ef) {
		var upperBound = initialEnergy - coc.minEnergy();
		if (upperBound < 0 && !coc.isEssChargeFromGridAllowed()) {
			upperBound = Math.clamp((long) ef.getConsumption() - ef.getProduction(), upperBound, 0);
		}
		return ef.setEssLessOrEquals(upperBound);
	}

	private EnergyScheduler() {
	}
}
