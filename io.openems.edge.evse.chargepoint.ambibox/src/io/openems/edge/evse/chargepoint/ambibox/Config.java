package io.openems.edge.evse.chargepoint.ambibox;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "EVSE Charge-Point Ambibox (MQTT)", //
		description = "Implements the Ambibox ambiCHARGE Home bidirectional EV charger via its MQTT (IPC) interface for charge management")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "evseChargePoint0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Read only", description = "Defines that this charge point is read only.", required = true)
	boolean readOnly() default false;

	@AttributeDefinition(name = "MQTT-ID", description = "ID of the MQTT bridge")
	String mqtt_id() default "mqtt0";

	String webconsole_configurationFactory_nameHint() default "EVSE Charge-Point Ambibox (MQTT) [{id}]";

}
