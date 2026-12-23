package io.openems.edge.io.shelly.shellyplusaddon;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(//
		name = "IO Shelly Plus AddOn", //
		description = "Reads all sensors attached to a Shelly Plus AddOn. "
				+ "Attached sensors are detected automatically from the device status; "
				+ "the detection can be overridden manually.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "ioShellyAddOn0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "MDNS Name", description = "The mDNS name of the Shelly device, e.g. "
			+ "'shellyplus1pm-XXXXXXXXXXXX'. If set, the IP address is resolved automatically and kept up to date.", //
			required = false)
	String mdnsName();

	@AttributeDefinition(name = "IP-Address", description = "The IP address of the Shelly device. Used as fallback "
			+ "while the mDNS name is not yet resolved; required if no mDNS name is configured.", //
			required = false)
	String ip();

	@AttributeDefinition(name = "Auto-detect sensors?", description = "If enabled, the AddOn's own sensors "
			+ "(temperature, humidity, voltmeter, analog and digital input; instance id 100 and higher) are detected "
			+ "and read automatically. The Shelly host device's own components (e.g. input:0) are not read automatically.")
	boolean autoDetect() default true;

	@AttributeDefinition(name = "Additional sensors", description = "Sensors that are always read, even if they are not "
			+ "(yet) reported by the device. Use the device's status keys, e.g. 'temperature:104' or 'voltmeter:100'. "
			+ "Auto-detection only reads AddOn sensors (id 100 and higher); to also read the Shelly's own input, add it "
			+ "here, e.g. 'input:0'. With auto-detection disabled, this is the complete list of sensors to read.")
	String[] additionalSensors() default {};

	@AttributeDefinition(name = "Excluded sensors", description = "Sensors that are never read, even if the device "
			+ "reports them. Use the device's status keys, e.g. 'input:100'.")
	String[] excludedSensors() default {};

	String webconsole_configurationFactory_nameHint() default "IO Shelly Plus AddOn [{id}]";
}
