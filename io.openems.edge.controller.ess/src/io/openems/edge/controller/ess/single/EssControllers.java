package io.openems.edge.controller.ess.single;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;

class EssControllers<T extends EssController> {

	private final List<T> allControllers;

	private EssControllers(List<T> allControllers) {
		this.allControllers = List.copyOf(allControllers);
	}

	EssControllers() {
		this(List.of());
	}

	T getActiveController(EssMode mode) {
		return this.getActiveControllersByMode().get(mode);
	}

	List<T> getAllControllers() {
		return this.allControllers;
	}

	Map<EssMode, T> getActiveControllersByMode() {
		final var newMap = new EnumMap<EssMode, T>(EssMode.class);
		for (var ctrl : this.allControllers) {
			final Set<EssMode> modes = switch (ctrl) {
			case EssController.WithLimit<?, ?> withLimit -> //
				EnumSet.of(withLimit.getEssMode());
			case EssController.WithSetPoint<?, ?> withSetPoint -> //
				withSetPoint.getEssModes();
			};

			// Include only if none of its modes is already claimed
			if (modes.stream().noneMatch(newMap::containsKey)) {
				for (var mode : modes) {
					newMap.put(mode, ctrl);
				}
			}
		}
		return Map.copyOf(newMap);
	}

	EssControllers<T> withController(T controller) {
		final var controllers = new ArrayList<>(this.allControllers);
		controllers.add(controller);
		return new EssControllers<>(controllers);
	}

	EssControllers<T> withoutController(T controller) {
		final var controllers = new ArrayList<>(this.allControllers);
		controllers.remove(controller);
		return new EssControllers<>(controllers);
	}
}
