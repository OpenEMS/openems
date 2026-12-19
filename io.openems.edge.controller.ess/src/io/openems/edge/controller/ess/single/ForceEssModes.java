package io.openems.edge.controller.ess.single;

import static java.lang.Math.max;

import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.ess.api.HybridEss;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssMode;

final class ForceEssModes {

	private ForceEssModes() {
	}

	static boolean isMode(EssMode mode) {
		return switch (mode) {
		case FORCE_CHARGE, //
				FORCE_DISCHARGE //
			-> true;

		default -> false;
		};
	}

	static PowerFlow.SetPoint resolveSetPoint(//
			EssMode mode, //
			Integer powerW, //
			ManagedSymmetricEss ess, //
			PowerFlow powerFlow) {
		final var dcSetPoint = toSignedDcPower(mode, powerW);
		if (dcSetPoint == null) {
			return null;
		}

		final Integer acSetPoint = switch (ess) {
		case HybridEss e -> {
			final Integer essActivePower = ess.getActivePower().get();
			final Integer essDcDischargePower = e.getDcDischargePower().get();

			if (essActivePower == null || essDcDischargePower == null) {
				yield null;
			}

			yield max(0, essActivePower - essDcDischargePower) + dcSetPoint;
		}
		default -> dcSetPoint;
		};

		if (acSetPoint == null) {
			return null;
		}

		final var limitedSetPoint = powerFlow.applyLimits(mode, acSetPoint);
		return new PowerFlow.SetPoint(mode, limitedSetPoint.value());
	}

	static void simulate(//
			EssMode mode, //
			Integer powerW, //
			GlobalOptimizationContext.Period period, //
			EnergyFlow.Model ef) {
		final var dcPower = toSignedDcPower(mode, powerW);
		if (dcPower == null) {
			return;
		}

		ef.commitEss(period.duration().convertPowerToEnergy(dcPower));
	}

	private static Integer toSignedDcPower(EssMode mode, Integer powerW) {
		if (powerW == null || powerW < 0) {
			return null;
		}
		return switch (mode) {
		case FORCE_CHARGE -> -powerW;
		case FORCE_DISCHARGE -> powerW;
		default -> throw new IllegalArgumentException("Unsupported force ESS mode: " + mode);
		};
	}
}
