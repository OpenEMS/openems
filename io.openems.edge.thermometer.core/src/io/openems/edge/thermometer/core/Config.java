package io.openems.edge.thermometer.core;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Thermometer from Channel", //
		description = "Exposes the value of any (temperature) Channel as a Thermometer component.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "thermometer0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Source Channel-Address", //
			description = "The Channel-Address whose value is mirrored, e.g. 'battery0/Tower0Module0Temperature'.")
	String sourceChannelAddress();

	@AttributeDefinition(name = "Source Unit", //
			description = "Unit of the source Channel. AUTO reads the Channel's declared unit and converts it to 0.1 °C.")
	InputUnit sourceUnit() default InputUnit.AUTO;

	String webconsole_configurationFactory_nameHint() default "Thermometer from Channel [{id}]";

}
