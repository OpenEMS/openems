package io.openems.edge.app.peakshaving;

import java.util.List;

import io.openems.common.types.EdgeConfig;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties;
import io.openems.edge.goodwe.common.enums.ControlMode;

public class PeakShavingComponents {

	private PeakShavingComponents() {
	}

	/**
	 * Creates a ComponentDef for the battery inverter with the control mode being
	 * Remote.
	 * 
	 * @param batteryInverter the battery inverter component
	 * @return the ComponentDef for the battery inverter
	 */
	public static ComponentDef batteryInverter(final EdgeConfig.Component batteryInverter) {
		return new ComponentDef(batteryInverter.getId(), batteryInverter.getAlias(), batteryInverter.getFactoryId(),
				new ComponentProperties(List.of(//
						ComponentProperties.Property.of("controlMode") //
								.withValue(ControlMode.REMOTE.toString()) //
								.withPriority(10) //
								.withForceUpdate(true))),
				ComponentDef.Configuration.defaultConfig());
	}
}
