package io.openems.edge.controller.ess.single;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Controller Ess Single", //
		description = "Controls a single energy storage system by coordinating and applying limits and setpoints from other ESS controllers.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this component.")
	String id() default "ctrlEssSingle0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this component. Defaults to the component ID.")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Whether this component is enabled.")
	boolean enabled() default true;

	@AttributeDefinition(name = "Ess-ID", description = "ID of the ESS device.")
	String ess_id() default "ess0";

	@AttributeDefinition(name = "Mode Selection Strategy", description = "Select whether the controller determines the mode automatically or uses a manually configured mode.")
	ModeSelectionStrategy modeSelectionStrategy() default ModeSelectionStrategy.AUTOMATIC;

	@AttributeDefinition(name = "Manual mode", description = "ESS mode to apply when Mode Selection Strategy is set to MANUAL.")
	EssModeConfig manualMode() default EssModeConfig.BALANCING;

	@AttributeDefinition(name = "Default mode", description = "Default ESS mode used when no schedule mode is available.")
	DefaultEssMode defaultMode() default DefaultEssMode.BALANCING;

	@AttributeDefinition(name = "Grid sell optimization", description = "Enable automatic selection of modes that delay charging or discharge the ESS to optimize grid feed-in.")
	boolean gridSellOptimization() default true;

	@AttributeDefinition(name = "Surplus charge objective", description = "When no periods for the following day are known, prefer a full battery at the forecast surplus target time without increasing grid-buy cost or energy.")
	boolean surplusChargeObjectiveEnabled() default true;

	@AttributeDefinition(name = "Active discharging to grid", description = "Enable active discharging to the grid in this controller. Requires the global Meta permission to discharge to the grid.")
	boolean dischargeToGridEnabled() default false;

	@AttributeDefinition(name = "JSCalendar Tasks", description = "JSON array of JSCalendar tasks for ESS user events.")
	String jsCalendar() default "[]";

	@AttributeDefinition(name = "Log-Verbosity", description = "Log verbosity.")
	LogVerbosity logVerbosity() default LogVerbosity.NONE;

	String webconsole_configurationFactory_nameHint() default "ESS Controller Single [{id}]";
}
