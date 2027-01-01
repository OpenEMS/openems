package io.openems.edge.thermometer.core;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Thermometer from Channel", //
		description = "Exposes the value of any (temperature) Channel as a Thermometer component.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "therm0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Source Component-ID", //
			description = "ID of the source Component, e.g. 'host0'.")
	String sourceComponentId();

	@AttributeDefinition(name = "Source Channel-ID", //
			description = "ID of the source Channel within the source Component, e.g. 'CpuTemperature'.")
	String sourceChannelId();

	String webconsole_configurationFactory_nameHint() default "Thermometer from Channel [{id}]";

}
