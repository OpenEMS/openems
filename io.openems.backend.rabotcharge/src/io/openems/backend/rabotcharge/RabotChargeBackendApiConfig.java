package io.openems.backend.rabotcharge;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(name = "RabotCharge Backend Api", description = "Backend-side connection to the rabot.charge Partner API. Holds the partner credentials and manages the rabot access token.")
public @interface RabotChargeBackendApiConfig {

	@AttributeDefinition(name = "Auth URL", description = "Token endpoint of the rabot auth server.")
	String authUrl() default "https://auth.rabot-charge.de/connect/token";

	@AttributeDefinition(name = "API URL", description = "Base URL of the rabot partner API.")
	String apiUrl() default "https://api.rabot-charge.de/partner/v1";

	@AttributeDefinition(name = "Client Id", description = "Partner client id issued by rabot.charge.")
	String clientId() default "";

	@AttributeDefinition(name = "Client Secret", description = "Partner client secret issued by rabot.charge.", type = AttributeType.PASSWORD)
	String clientSecret() default "";

	@AttributeDefinition(name = "Customer Token Secret", description = "Dedicated secret for signing the customer tokens issued to edges. If empty, the Client Secret is used as fallback. Set a dedicated secret so that rotating the partner client secret does not invalidate all customer tokens.", type = AttributeType.PASSWORD)
	String customerTokenSecret() default "";

	@AttributeDefinition(name = "Task Pool Size")
	int taskPoolSize() default 5;

	@AttributeDefinition(name = "Token Refresh Interval", description = "Fallback lifetime of the partner access token in minutes; used only if the token response contains no expires_in.")
	int tokenRefreshIntervalMinutes() default 5;

	@AttributeDefinition(name = "Price Poll Hour", description = "Hour of day (Europe/Berlin, local time) at which day-ahead working prices are polled.")
	int pricePollHour() default 16;

}
