package io.openems.edge.predictor.solariance;

import io.openems.common.test.AbstractComponentConfig;
import io.openems.edge.predictor.api.prediction.LogVerbosity;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	public static class Builder {
		private String id;
		private boolean enabled = true;
		private String accessToken;
		private String[] systemIds = {};
		private boolean uploadEnabled = true;
		private String apiBase = SolarianceApi.DEFAULT_API_BASE;
		private String[] channelAddresses = { "_sum/ProductionActivePower" };
		private LogVerbosity logVerbosity = LogVerbosity.NONE;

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

		public Builder setAccessToken(String accessToken) {
			this.accessToken = accessToken;
			return this;
		}

		public Builder setSystemIds(String... systemIds) {
			this.systemIds = systemIds;
			return this;
		}

		public Builder setUploadEnabled(boolean uploadEnabled) {
			this.uploadEnabled = uploadEnabled;
			return this;
		}

		public Builder setApiBase(String apiBase) {
			this.apiBase = apiBase;
			return this;
		}

		public Builder setChannelAddresses(String... channelAddresses) {
			this.channelAddresses = channelAddresses;
			return this;
		}

		public Builder setLogVerbosity(LogVerbosity logVerbosity) {
			this.logVerbosity = logVerbosity;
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
	public String accessToken() {
		return this.builder.accessToken;
	}

	@Override
	public String[] systemIds() {
		return this.builder.systemIds;
	}

	@Override
	public boolean uploadEnabled() {
		return this.builder.uploadEnabled;
	}

	@Override
	public String apiBase() {
		return this.builder.apiBase;
	}

	@Override
	public String[] channelAddresses() {
		return this.builder.channelAddresses;
	}

	@Override
	public LogVerbosity logVerbosity() {
		return this.builder.logVerbosity;
	}
}
