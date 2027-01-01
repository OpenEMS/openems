package io.openems.backend.luox;

import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.time.Instant;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.backend.common.edge.EdgeManager;
import io.openems.backend.luox.api.LuoxBackendApi;
import io.openems.common.utils.JsonUtils;

@Component
public class LuoxPowerMeasurementProviderImpl implements LuoxPowerMeasurementProvider {

	@Reference(policy = DYNAMIC, policyOption = GREEDY, cardinality = OPTIONAL)
	private volatile EdgeManager edgeManager;

	@Override
	public LuoxBackendApi.Measurements getMeasurements(String edgeId) {
		final var localEdgeManager = this.edgeManager;
		if (localEdgeManager == null) {
			return null;
		}

		final var edgeCache = localEdgeManager.getEdgeCacheForEdgeId(edgeId);
		if (edgeCache == null) {
			return null;
		}

		final var timestampedValue = edgeCache.getChannelValueWithTimestamp("_sum/GridActivePower");
		if (timestampedValue == null) {
			return null;
		}

		final var productionRaw = edgeCache.getChannelValueWithTimestamp("_sum/ProductionActivePower");
		final var production = productionRaw != null ? JsonUtils.getAsOptionalInt(productionRaw.value()).orElse(null)
				: null;

		final var gridActivePower = JsonUtils.getAsOptionalInt(timestampedValue.value()).orElse(null);
		if (gridActivePower == null) {
			return null;
		}
		return new LuoxBackendApi.Measurements(Instant.ofEpochMilli(timestampedValue.timestamp()),
				convertToLuoxPowerOnGridValue(gridActivePower), production);
	}

	/**
	 * Converts an OpenEMS grid power value to the LUOX value convention.
	 *
	 * <p>
	 * OpenEMS uses the following semantics:
	 * <ul>
	 * <li>negative value = feed-in into the grid</li>
	 * <li>positive value = feed-out from the grid</li>
	 * </ul>
	 * </p>
	 *
	 * <p>
	 * LUOX uses the opposite semantics:
	 * <ul>
	 * <li>negative value = feed-out from the grid</li>
	 * <li>positive value = feed-in into the grid</li>
	 * </ul>
	 * </p>
	 *
	 * @param gridActivePower the OpenEMS grid active power value
	 * @return the equivalent LUOX grid power value
	 */
	private static int convertToLuoxPowerOnGridValue(int gridActivePower) {
		return -gridActivePower;
	}

}
