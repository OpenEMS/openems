package io.openems.edge.thermometer.core;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	protected static class Builder {
		private String id;
		private String sourceComponentId;
		private String sourceChannelId;

		private Builder() {
		}

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setSourceComponentId(String sourceComponentId) {
			this.sourceComponentId = sourceComponentId;
			return this;
		}

		public Builder setSourceChannelId(String sourceChannelId) {
			this.sourceChannelId = sourceChannelId;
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
	public String sourceComponentId() {
		return this.builder.sourceComponentId;
	}

	@Override
	public String sourceChannelId() {
		return this.builder.sourceChannelId;
	}

	@Override
	public String webconsole_configurationFactory_nameHint() {
		return "Thermometer from Channel [" + this.id() + "]";
	}
}
