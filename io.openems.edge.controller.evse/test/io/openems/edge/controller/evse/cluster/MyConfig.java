package io.openems.edge.controller.evse.cluster;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	public static class Builder {
		private String id;
		private DistributionStrategy distributionStrategy;
		private boolean surplusEssHasPriority = false;
		private String[] ctrlIds;
		private LogVerbosity logVerbosity;

		private Builder() {
		}

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setDistributionStrategy(DistributionStrategy distributionStrategy) {
			this.distributionStrategy = distributionStrategy;
			return this;
		}

		public Builder setSurplusEssHasPriority(boolean surplusEssHasPriority) {
			this.surplusEssHasPriority = surplusEssHasPriority;
			return this;
		}

		public Builder setCtrlIds(String... ctrlIds) {
			this.ctrlIds = ctrlIds;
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
	public DistributionStrategy distributionStrategy() {
		return this.builder.distributionStrategy;
	}

	@Override
	public boolean surplusEssHasPriority() {
		return this.builder.surplusEssHasPriority;
	}

	@Override
	public String[] ctrl_ids() {
		return this.builder.ctrlIds;
	}

	@Override
	public LogVerbosity logVerbosity() {
		return this.builder.logVerbosity;
	}
}
