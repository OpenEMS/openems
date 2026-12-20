package io.openems.edge.timeofusetariff.rabotcharge;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	public static class Builder {
		private String id;
		private boolean enabled = true;
		private String backendOAuthClientIdentifier;
		private String customerToken = "";

		private Builder() {
		}

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setEnabled(boolean enabled) {
			this.enabled = enabled;
			return this;
		}

		public Builder setbackendOAuthClientIdentifier(String backendOAuthClientIdentifier) {
			this.backendOAuthClientIdentifier = backendOAuthClientIdentifier;
			return this;
		}

		public Builder setCustomerToken(String customerToken) {
			this.customerToken = customerToken;
			return this;
		}

		public MyConfig build() {
			return new MyConfig(this);
		}
	}

	/**
	 * Create a Config builder.
	 *
	 * @return a {@link Builder}
	 */
	public static Builder create() {
		return new Builder();
	}

	private final Builder builder;

	private MyConfig(Builder builder) {
		super(Config.class, builder.id);
		this.builder = builder;
	}

	@Override
	public boolean enabled() {
		return this.builder.enabled;
	}

	@Override
	public String backendOAuthClientIdentifier() {
		return this.builder.backendOAuthClientIdentifier;
	}

	@Override
	public String customerToken() {
		return this.builder.customerToken;
	}

}
