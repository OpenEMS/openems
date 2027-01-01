package io.openems.edge.timeofusetariff.octopus.dynamic.gridbuy;

/**
 * Octopus Energy markets with their Kraken API. Only Germany is tested; other
 * countries may need a different price conversion, e.g. pence or yen.
 */
public enum Country {
	GERMANY("https://api.oeg-kraken.energy/v1/graphql/", true), //
	UNITED_KINGDOM("https://api.octopus.energy/v1/graphql/", false), //
	FRANCE("https://api.oefr-kraken.energy/v1/graphql/", false), //
	ITALY("https://api.oeit-kraken.energy/v1/graphql/", false), //
	SPAIN("https://api.oees-kraken.energy/v1/graphql/", false), //
	JAPAN("https://api.oejp-kraken.energy/v1/graphql/", false), //
	USA("https://api.oeus-kraken.energy/v1/graphql/", false), //
	;

	private final String apiUrl;
	private final boolean supported;

	private Country(String apiUrl, boolean supported) {
		this.apiUrl = apiUrl;
		this.supported = supported;
	}

	/**
	 * Gets the URL of the Kraken GraphQL API.
	 *
	 * @return the API URL
	 */
	public String getApiUrl() {
		return this.apiUrl;
	}

	/**
	 * Whether this country is supported yet.
	 *
	 * @return true if supported
	 */
	public boolean isSupported() {
		return this.supported;
	}
}
