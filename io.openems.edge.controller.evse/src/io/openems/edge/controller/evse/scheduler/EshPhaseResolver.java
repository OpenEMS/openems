package io.openems.edge.controller.evse.scheduler;

import static io.openems.edge.evse.api.common.ApplySetPoint.Ability.EMPTY_APPLY_SET_POINT_ABILITY;

import io.openems.edge.common.type.Phase;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;

interface EshPhaseResolver {

	static EshPhaseResolver create(Params params) {
		final var phaseSwitch = params.combinedAbilities().phaseSwitch();
		if (phaseSwitch != null && phaseSwitch.oppositePhaseApplySetPoint() != null
				&& !phaseSwitch.oppositePhaseApplySetPoint().equals(EMPTY_APPLY_SET_POINT_ABILITY)) {
			final var minSinglePhasePower = params.createApplySetPointForAllPhases().min();
			return new EshAutoPhaseResolver(minSinglePhasePower);
		}

		return new EshFixedPhaseResolver(params.combinedAbilities().applySetPoint().phase());
	}

	EshResolvedPhase getPhase(Mode mode, int powerInWatt);

	enum EshResolvedPhase {
		OFF, DYNAMIC, THREE_PHASE, SINGLE_PHASE;

		public boolean isPhaseSwitchVeryLikely(EshResolvedPhase other) {
			return switch (this) {
			case OFF, DYNAMIC -> false;
			case SINGLE_PHASE, THREE_PHASE -> {
				yield switch (other) {
				case OFF, DYNAMIC -> false;
				case SINGLE_PHASE, THREE_PHASE -> this != other;
				};
			}
			};
		}
	}

	class EshAutoPhaseResolver implements EshPhaseResolver {
		private final int minSinglePhasePower;

		private EshAutoPhaseResolver(int minSinglePhasePower) {
			this.minSinglePhasePower = minSinglePhasePower;
		}

		@Override
		public EshResolvedPhase getPhase(Mode mode, int powerInWatt) {
			if (powerInWatt == 0) {
				return EshResolvedPhase.OFF;
			}

			return switch (mode) {
			case FORCE -> EshResolvedPhase.THREE_PHASE;
			case SURPLUS -> EshResolvedPhase.DYNAMIC;
			case MINIMUM -> {
				if (powerInWatt <= this.minSinglePhasePower) {
					yield EshResolvedPhase.SINGLE_PHASE;
				} else {
					yield EshResolvedPhase.DYNAMIC;
				}
			}
			case ZERO -> EshResolvedPhase.OFF;
			};
		}
	}

	public static class EshFixedPhaseResolver implements EshPhaseResolver {
		private final Phase.SingleOrThreePhase fixedPhase;

		private EshFixedPhaseResolver(Phase.SingleOrThreePhase fixedPhase) {
			this.fixedPhase = fixedPhase;
		}

		@Override
		public EshResolvedPhase getPhase(Mode mode, int powerInWatt) {
			if (powerInWatt == 0) {
				return EshResolvedPhase.OFF;
			}

			return switch (this.fixedPhase) {
			case SINGLE_PHASE -> EshResolvedPhase.SINGLE_PHASE;
			case THREE_PHASE -> EshResolvedPhase.THREE_PHASE;
			};
		}
	}
}
