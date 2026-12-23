package io.openems.edge.timeofusetariff.manual.fixed.gridbuy;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Tariff Manual Fixed Grid-Buy", //
		description = "Implementation of a grid-buy tariff with a fixed grid-buy price.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "timeOfUseTariff0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Fixed Grid-Buy Price [Currency/MWh]", description = "Fixed price for electricity bought from the grid, in the currency configured in Core.Meta per MWh.")
	double fixedGridBuyPrice() default 0.0;

	String webconsole_configurationFactory_nameHint() default "Tariff Manual Fixed Grid-Buy [{id}]";
}
