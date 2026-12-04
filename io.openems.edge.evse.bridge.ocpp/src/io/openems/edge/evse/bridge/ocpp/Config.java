package io.openems.edge.evse.bridge.ocpp;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "Bridge OCPP", //
		description = "Implements an OCPP 1.6J (JSON over WebSocket) server (CSMS); charge points connect to ws://<host>:<port>/<chargeBoxId>")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "ocpp0";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Port", description = "The WebSocket port to listen on.")
	int port() default 8887;

	String webconsole_configurationFactory_nameHint() default "Bridge OCPP [{id}]";

}
