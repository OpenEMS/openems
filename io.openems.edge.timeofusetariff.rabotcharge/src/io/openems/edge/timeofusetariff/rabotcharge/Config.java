package io.openems.edge.timeofusetariff.rabotcharge;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Time-Of-Use Tariff rabot.energy", //
		description = "Time-Of-Use Tariff implementation for rabot.energy. Prices are fetched by the OpenEMS Backend and pushed to this Edge.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "timeOfUseTariff0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Backend OAuth Client Identifier")
	String backendOAuthClientIdentifier() default "rabot_prod";

	@AttributeDefinition(name = "Customer Token", description = "Token issued by the OpenEMS Backend after the OAuth customer-link flow. The plain customer number is never stored on the Edge.", type = AttributeType.PASSWORD)
	String customerToken() default "";

	String webconsole_configurationFactory_nameHint() default "Time-Of-Use Tariff rabot.energy [{id}]";
}
