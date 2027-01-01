package io.openems.edge.controller.ess.single;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
class MyConfig extends AbstractComponentConfig implements Config {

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
	public String ess_id() {
		return this.builder.essId;
	}

	@Override
	public ModeSelectionStrategy modeSelectionStrategy() {
		return this.builder.modeSelectionStrategy;
	}

	@Override
	public EssModeConfig manualMode() {
		return this.builder.manualMode;
	}

	@Override
	public DefaultEssMode defaultMode() {
		return this.builder.defaultMode;
	}

	@Override
	public LogVerbosity logVerbosity() {
		return this.builder.logVerbosity;
	}

	@Override
	public boolean gridSellOptimization() {
		return this.builder.gridSellOptimization;
	}

	@Override
	public boolean surplusChargeObjectiveEnabled() {
		return this.builder.surplusChargeObjectiveEnabled;
	}

	@Override
	public boolean dischargeToGridEnabled() {
		return this.builder.dischargeToGridEnabled;
	}

	@Override
	public String jsCalendar() {
		return this.builder.jsCalendar;
	}

	static Builder create() {
		return new Builder();
	}

	static class Builder {
		private String id = "ctrlEssSingle0";
		private boolean enabled = true;
		private String essId = "ess0";
		private ModeSelectionStrategy modeSelectionStrategy = ModeSelectionStrategy.AUTOMATIC;
		private EssModeConfig manualMode = EssModeConfig.BALANCING;
		private DefaultEssMode defaultMode = DefaultEssMode.BALANCING;
		private LogVerbosity logVerbosity = LogVerbosity.NONE;
		private boolean gridSellOptimization = true;
		private boolean surplusChargeObjectiveEnabled = true;
		private boolean dischargeToGridEnabled = false;
		private String jsCalendar = "[]";

		private Builder() {
		}

		Builder setId(String id) {
			this.id = id;
			return this;
		}

		Builder setEssId(String essId) {
			this.essId = essId;
			return this;
		}

		Builder setEnabled(boolean enabled) {
			this.enabled = enabled;
			return this;
		}

		Builder setModeSelectionStrategy(ModeSelectionStrategy modeSelectionStrategy) {
			this.modeSelectionStrategy = modeSelectionStrategy;
			return this;
		}

		Builder setManualMode(EssModeConfig manualMode) {
			this.manualMode = manualMode;
			return this;
		}

		Builder setDefaultMode(DefaultEssMode defaultMode) {
			this.defaultMode = defaultMode;
			return this;
		}

		Builder setLogVerbosity(LogVerbosity logVerbosity) {
			this.logVerbosity = logVerbosity;
			return this;
		}

		Builder setGridSellOptimization(boolean enabled) {
			this.gridSellOptimization = enabled;
			return this;
		}

		Builder setSurplusChargeObjectiveEnabled(boolean enabled) {
			this.surplusChargeObjectiveEnabled = enabled;
			return this;
		}

		Builder setDischargeToGridEnabled(boolean enabled) {
			this.dischargeToGridEnabled = enabled;
			return this;
		}

		Builder setJsCalendar(String jsCalendar) {
			this.jsCalendar = jsCalendar;
			return this;
		}

		MyConfig build() {
			return new MyConfig(this);
		}
	}
}
