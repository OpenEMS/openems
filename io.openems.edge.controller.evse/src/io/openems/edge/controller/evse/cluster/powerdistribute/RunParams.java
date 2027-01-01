package io.openems.edge.controller.evse.cluster.powerdistribute;

import java.util.List;

import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;

public record RunParams(Params params, Mode mode, Options options) {

	public RunParams {
		if (params.isExternalChargeDisallowed()) {
			mode = Mode.ZERO;
		} else if (mode != Mode.ZERO && params.hasExternalStaticChargePower()) {
			mode = Mode.FORCE;
		}
	}

	/**
	 * Maps a {@link Params} object to a {@link RunParams} object.
	 *
	 * @param params the {@link Params} object to map
	 * @return the mapped {@link RunParams} object
	 */
	public static RunParams map(Params params) {
		return new RunParams(params, params.mode(), Options.empty());
	}

	/**
	 * Maps a list of {@link Params} objects to a list of {@link RunParams} objects.
	 *
	 * @param paramsList the list of {@link Params} objects to map
	 * @return the mapped list of {@link RunParams} objects
	 */
	public static List<RunParams> map(List<Params> paramsList) {
		return paramsList.stream().map(RunParams::map).toList();
	}

	public record Options(Integer maxPower) {

		public static Builder builder() {
			return new Builder();
		}

		/**
		 * Creates an empty {@link Options} object with no maxPower set.
		 *
		 * @return an empty {@link Options} object
		 */
		public static Options empty() {
			return new Options(null);
		}

		public static class Builder {
			private Integer maxPower;

			public Builder withMaxPower(Integer maxPower) {
				this.maxPower = maxPower;
				return this;
			}

			public Options build() {
				return new Options(this.maxPower);
			}
		}

	}
}
