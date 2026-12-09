package io.openems.edge.energy;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

import io.openems.edge.energy.api.Environment;
import io.openems.edge.energy.api.LogVerbosity;

@ObjectClassDefinition(//
		name = "Core Energy Scheduler", //
		description = "The global Energy Scheduler.")
@interface Config {

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Log-Verbosity", description = "The log verbosity")
	LogVerbosity logVerbosity() default LogVerbosity.DEBUG_LOG;

	@AttributeDefinition(name = "Environment", description = "")
	Environment environment() default Environment.PRODUCTION;

	@AttributeDefinition(name = "ESS round-trip efficiency [%]", description = "Round-trip efficiency of the ESS "
			+ "(AC to AC) in percent, e.g. measured over a longer period. Energy charged from the grid is then valued "
			+ "with 100 / efficiency. 0 = use the built-in model (90 % at 0.2 C, losses depending on the charge power)")
	int essRoundTripEfficiency() default 0;

	String webconsole_configurationFactory_nameHint() default "Core Energy Scheduler";
}