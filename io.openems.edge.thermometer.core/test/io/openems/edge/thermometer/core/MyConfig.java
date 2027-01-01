package io.openems.edge.thermometer.core;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	protected static class Builder {
		private String id;
		private String sourceChannelAddress;
		private InputUnit sourceUnit = InputUnit.AUTO;

		private Builder() {
		}

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setSourceChannelAddress(String sourceChannelAddress) {
			this.sourceChannelAddress = sourceChannelAddress;
			return this;
		}

		public Builder setSourceUnit(InputUnit sourceUnit) {
			this.sourceUnit = sourceUnit;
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
	public String sourceChannelAddress() {
		return this.builder.sourceChannelAddress;
	}

	@Override
	public InputUnit sourceUnit() {
		return this.builder.sourceUnit;
	}

	@Override
	public String webconsole_configurationFactory_nameHint() {
		return "Thermometer from Channel [" + this.id() + "]";
	}
}
