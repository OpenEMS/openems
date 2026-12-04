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

	@AttributeDefinition(name = "MQTT Topic prefix", description = "MQTT topic prefix of the charger, e.g. 'ambibox/<chargeBoxId>'; sub-topics info/, session/, measurement/, limit/, control/ are appended")
	String topicPrefix() default "ambibox/<chargeBoxId>";

	@AttributeDefinition(name = "Maximum hardware power", description = "Maximum charging power of the Charger in W (AC).", required = true)
	int maxHwPower() default 11000;

	@AttributeDefinition(name = "Minimum DC power", description = "Minimum DC charge power in W that is sent to 'control/limitChargePower'. Below approx. 510 W the charger drops the session.", required = true)
	int minDcPower() default 600;

	@AttributeDefinition(name = "Efficiency AC to DC", description = "Factor to convert an AC set-point in W to the DC-side 'limitChargePower' in W, e.g. 0.95.", required = true)
	double efficiency() default 0.95;

	String webconsole_configurationFactory_nameHint() default "EVSE Charge-Point Ambibox (MQTT) [{id}]";

}
