package io.openems.edge.energy.api;

import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;

public interface EnergySchedulable extends OpenemsComponent {

	/**
	 * Whether this component participates in energy scheduling.
	 *
	 * @return whether its handler should be included in the optimization
	 */
	public default boolean isEnergySchedulingEnabled() {
		return true;
	}

	/**
	 * Get the {@link EnergyScheduleHandler}.
	 * 
	 * @return {@link EnergyScheduleHandler}
	 */
	public EnergyScheduleHandler getEnergyScheduleHandler();
}
