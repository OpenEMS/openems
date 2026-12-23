package io.openems.edge.ess.controller.api;

import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.ess.api.ManagedSymmetricEss;

/**
 * Controls independent execution of a controller for a
 * {@link ManagedSymmetricEss}.
 */
public interface EssRunControl extends OpenemsComponent {

	/**
	 * Enables independent execution of {@link Controller#run()}.
	 */
	void enableRun();

	/**
	 * Disables independent execution of {@link Controller#run()}.
	 */
	void disableRun();

	/**
	 * Gets the ID of the controlled {@link ManagedSymmetricEss}.
	 *
	 * @return the ESS-ID
	 */
	String getEssId();
}
