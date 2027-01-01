package io.openems.edge.io.shelly.shellyplusaddon;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	protected static class Builder {
		private String id;
		private String ip = "";
		private String mdnsName = "";
		private boolean autoDetect = true;
		private String[] additionalSensors = {};
		private String[] excludedSensors = {};

		private Builder() {
		}

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setIp(String ip) {
			this.ip = ip;
			return this;
		}

		public Builder setMdnsName(String mdnsName) {
			this.mdnsName = mdnsName;
			return this;
		}

		public Builder setAutoDetect(boolean autoDetect) {
			this.autoDetect = autoDetect;
			return this;
		}

		public Builder setAdditionalSensors(String... additionalSensors) {
			this.additionalSensors = additionalSensors;
			return this;
		}

		public Builder setExcludedSensors(String... excludedSensors) {
			this.excludedSensors = excludedSensors;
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
	public String ip() {
		return this.builder.ip;
	}

	@Override
	public String mdnsName() {
		return this.builder.mdnsName;
	}

	@Override
	public boolean autoDetect() {
		return this.builder.autoDetect;
	}

	@Override
	public String[] additionalSensors() {
		return this.builder.additionalSensors;
	}

	@Override
	public String[] excludedSensors() {
		return this.builder.excludedSensors;
	}
}
