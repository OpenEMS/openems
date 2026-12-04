package io.openems.edge.controller.evse.scheduler;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableMap.toImmutableMap;
import static com.google.common.collect.ImmutableSet.toImmutableSet;

import java.util.stream.Stream;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;

import io.openems.common.types.ChannelAddress;
import io.openems.common.types.Tuple2;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.energy.api.handler.DifferentModes.Modes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes.JointMode;
import io.openems.edge.meter.api.ElectricityMeter;

public class EshUtils {

	private EshUtils() {
	}

	protected static JointModes<Mode> generateModes(
			ImmutableList<EvseEnergyScheduler.OptimizationContextSingle> singles) {
		// Make sure SURPLUS is the default/fallback mode
		final var singleModes = Stream.concat(Stream.of(Mode.SURPLUS), Stream.of(Mode.values())) //
				.collect(toImmutableSet());

		final var allModes = Lists.cartesianProduct(//
				singles.stream() //
						.map(s -> singleModes.stream() //
								.map(mode -> new Tuple2<>(s, mode)) //
								.toList()) //
						.toList()) //
				.stream() //
				.map(l -> {
					var addToOptimizer = l.stream()
							.anyMatch(sm -> sm.a().userEventsEsh().getEshContext().isRequiresJeneticsModes());
					var eshPreference = l.stream().mapToInt(x -> x.b().getEshPreferenceRank()).sum();
					return new JointMode<Mode>(//
							l.stream() //
									.collect(toImmutableMap(t -> t.a().params().ctrlSingleId(), Tuple2::b)), //
							addToOptimizer, //
							eshPreference);
				}) //
				.collect(toImmutableList());

		final var channels = singles.stream()//
				.collect(ImmutableMap.toImmutableMap(//
						p -> p.params().ctrlSingleId(), //
						p -> new Modes.Channels(
								new ChannelAddress(p.params().ctrlSingleId(),
										ControllerEvseSingle.ChannelId.ACTUAL_MODE.id()),
								new ChannelAddress(p.params().chargePointId(),
										ElectricityMeter.ChannelId.ACTIVE_POWER.id()))));

		return new JointModes<Mode>(channels, allModes);
	}
}
