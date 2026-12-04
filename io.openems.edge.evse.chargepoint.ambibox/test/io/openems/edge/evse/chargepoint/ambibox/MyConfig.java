package io.openems.edge.evse.chargepoint.ambibox;

import io.openems.common.test.AbstractComponentConfig;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	protected static class Builder {

		private String id = "evseChargePoint0";
		private boolean enabled = true;
		private boolean readOnly = false;
		private String mqttId = "mqtt0";
		private String topicPrefix = "ambibox/cp0";
		private int maxHwPower = 11000;
		private int minDcPower = 600;
		private double efficiency = 0.95;

		public Builder setId(String id) {
			this.id = id;
			return this;
		}

		public Builder setReadOnly(boolean readOnly) {
			this.readOnly = readOnly;
			return this;
		}

		public Builder setMqttId(String mqttId) {
			this.mqttId = mqttId;
			return this;
		}

		public Builder setTopicPrefix(String topicPrefix) {
			this.topicPrefix = topicPrefix;
			return this;
		}

		public Builder setMaxHwPower(int maxHwPower) {
			this.maxHwPower = maxHwPower;
			return this;
		}

		public Builder setMinDcPower(int minDcPower) {
			this.minDcPower = minDcPower;
			return this;
		}

		public Builder setEfficiency(double efficiency) {
			this.efficiency = efficiency;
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
	public boolean readOnly() {
		return this.builder.readOnly;
	}

	@Override
	public String mqtt_id() {
		return this.builder.mqttId;
	}

	@Override
	public String topicPrefix() {
		return this.builder.topicPrefix;
	}

	@Override
	public int maxHwPower() {
		return this.builder.maxHwPower;
	}

	@Override
	public int minDcPower() {
		return this.builder.minDcPower;
	}

	@Override
	public double efficiency() {
		return this.builder.efficiency;
	}

}
