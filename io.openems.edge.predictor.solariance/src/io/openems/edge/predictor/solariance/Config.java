package io.openems.edge.predictor.solariance;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

import io.openems.edge.predictor.api.prediction.LogVerbosity;

@ObjectClassDefinition(//
		name = "Predictor Solariance", //
		description = "PV production forecast from the Solariance API (solariance.de). "
				+ "Optionally uploads the measured production to calibrate the forecast.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "predictor0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled?", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name = "Access Token", description = "Solariance API token with the permission "
			+ "'Read and upload measured data' (Upload), created at solariance.de/user/entwickler", type = AttributeType.PASSWORD)
	String accessToken() default "";

	@AttributeDefinition(name = "System-IDs", description = "IDs of the PV systems on solariance.de; "
			+ "the forecasts of several systems are summed per quarter hour")
	String[] systemIds() default {};

	@AttributeDefinition(name = "Upload measured production?", description = "Uploads the measured production "
			+ "(_sum/ProductionActiveEnergy) of the last two hours every hour, to the first System-ID; "
			+ "only if third-party usage is accepted in Core Meta")
	boolean uploadEnabled() default true;

	@AttributeDefinition(name = "API base URL", description = "Base URL of the Solariance API")
	String apiBase() default SolarianceApi.DEFAULT_API_BASE;

	@AttributeDefinition(name = "Channel-Addresses", description = "List of Channel-Addresses this Predictor is used for")
	String[] channelAddresses() default { //
			"_sum/ProductionActivePower" };

	@AttributeDefinition(name = "Log-Verbosity", description = "The log verbosity.")
	LogVerbosity logVerbosity() default LogVerbosity.NONE;

	String webconsole_configurationFactory_nameHint() default "Predictor Solariance [{id}]";

}
