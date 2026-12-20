package io.openems.edge.controller.evse.cluster;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "EVSE Controller Cluster of Charge-Points", //
		description = "Controls multiple EVSE Charge-Point-Controllers")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "ctrlEvseCluster0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Distribution Strategy", description = "How should power be distributed in Surplus-Mode?")
	DistributionStrategy distributionStrategy() default DistributionStrategy.EQUAL_POWER;

	@AttributeDefinition(name = "ESS has priority in Surplus-Mode", description = "Prioritize charging the ESS over EVSE surplus charging until the ESS is full.")
	boolean surplusEssHasPriority() default false;

	@AttributeDefinition(name = "Charge-Point-Controller-IDs", description = "IDs of EVSE Charge-Point-Controllers", required = true)
	String[] ctrl_ids() default { "ctrlEvseSingle0" };

	@AttributeDefinition(name = "Log-Verbosity", description = "The log verbosity.")
	LogVerbosity logVerbosity() default LogVerbosity.NONE;

	String webconsole_configurationFactory_nameHint() default "Controller EVSE: Cluster of Charge-Points [{id}]";
}
