package io.openems.edge.energy;

import io.openems.common.test.AbstractComponentConfig;
import io.openems.edge.energy.api.Environment;
import io.openems.edge.energy.api.LogVerbosity;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	public static class Builder {
		private String id;
		private boolean enabled;
		private LogVerbosity logVerbosity;
		private Environment environment;
		private int essRoundTripEfficiency;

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

		public Builder setLogVerbosity(LogVerbosity logVerbosity) {
			this.logVerbosity = logVerbosity;
			return this;
		}

		public Builder setEnvironment(Environment environment) {
			this.environment = environment;
			return this;
		}

		public Builder setEssRoundTripEfficiency(int essRoundTripEfficiency) {
			this.essRoundTripEfficiency = essRoundTripEfficiency;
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
	public LogVerbosity logVerbosity() {
		return this.builder.logVerbosity;
	}

	@Override
	public Environment environment() {
		return this.builder.environment;
	}

	@Override
	public int essRoundTripEfficiency() {
		return this.builder.essRoundTripEfficiency;
	}
}