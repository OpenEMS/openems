package io.openems.edge.core.meta;

import io.openems.common.test.AbstractComponentConfig;
import io.openems.common.types.CurrencyConfig;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.meta.ThirdPartyUsageAcceptance;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.meta.types.EnvironmentStatus;
import io.openems.edge.common.meta.types.SubdivisionCode;

@SuppressWarnings("all")
public class MyConfig extends AbstractComponentConfig implements Config {

	public static class Builder {

		private Meta meta;
		private CurrencyConfig currency;
		private GridFeedInLimitationType gridFeedInLimitationType = GridFeedInLimitationType.NO_LIMITATION;
		private boolean isEssChargeFromGridAllowed;
		private boolean isEssDischargeToGridAllowed;
		private int maximumGridFeedInLimit = 0;
		private int installedPvPeakPower = 0;
		private int gridConnectionPointFuseLimit;
		private SubdivisionCode subdivisionCode = SubdivisionCode.UNDEFINED;
		private String placeName = "";
		private String postcode = "";
		private double latitude = -999.0;
		private double longitude = -999.0;
		private String timezone = "";
		private int staticGridBuySoftLimit = -1;
		private String gridBuySoftLimit = "[]";
		private ThirdPartyUsageAcceptance thirdPartyUsageAcceptance = ThirdPartyUsageAcceptance.UNDECIDED;
		private Environment environment = Environment.STABLE;
		private EnvironmentStatus environmentStatus = EnvironmentStatus.STABLE;

		private Builder() {
		}

		public Builder setCurrency(CurrencyConfig currency) {
			this.currency = currency;
			return this;
		}

		public Builder setIsEssChargeFromGridAllowed(boolean isEssChargeFromGridAllowed) {
			this.isEssChargeFromGridAllowed = isEssChargeFromGridAllowed;
			return this;
		}

		public Builder setIsEssDischargeToGridAllowed(boolean isEssDischargeToGridAllowed) {
			this.isEssDischargeToGridAllowed = isEssDischargeToGridAllowed;
			return this;
		}

		public Builder setGridConnectionPointFuseLimit(int gridConnectionPointFuseLimit) {
			this.gridConnectionPointFuseLimit = gridConnectionPointFuseLimit;
			return this;
		}

		public Builder setGridFeedInLimitationType(GridFeedInLimitationType gridFeedInLimitationType) {
			this.gridFeedInLimitationType = gridFeedInLimitationType;
			return this;
		}

		public Builder setSubdivisionCode(SubdivisionCode subdivisionCode) {
			this.subdivisionCode = subdivisionCode;
			return this;
		}

		public Builder setPlaceName(String placeName) {
			this.placeName = placeName;
			return this;
		}

		public Builder setPostcode(String postcode) {
			this.postcode = postcode;
			return this;
		}

		public Builder setLatitude(double latitude) {
			this.latitude = latitude;
			return this;
		}

		public Builder setLongitude(double longitude) {
			this.longitude = longitude;
			return this;
		}

		public Builder setTimezone(String timezone) {
			this.timezone = timezone;
			return this;
		}

		public Builder setInstalledPvPeakPower(int installedPvPeakPower) {
			this.installedPvPeakPower = installedPvPeakPower;
			return this;
		}

		public Builder setMaximumGridFeedInLimit(int maximumGridFeedInLimit) {
			this.maximumGridFeedInLimit = maximumGridFeedInLimit;
			return this;
		}

		public Builder setStaticGridBuySoftLimit(int staticGridBuySoftLimit) {
			this.staticGridBuySoftLimit = staticGridBuySoftLimit;
			return this;
		}

		public Builder setGridBuySoftLimit(String gridBuySoftLimit) {
			this.gridBuySoftLimit = gridBuySoftLimit;
			return this;
		}

		public Builder setThirdPartyUsageAcceptance(ThirdPartyUsageAcceptance thirdPartyUsageAcceptance) {
			this.thirdPartyUsageAcceptance = thirdPartyUsageAcceptance;
			return this;
		}

		public Builder setEnvironment(Environment environment) {
			this.environment = environment;
			return this;
		}

		public Builder setEnvironmentStatus(EnvironmentStatus environmentStatus) {
			this.environmentStatus = environmentStatus;
			return this;
		}

		public Builder setMeta(Meta meta) {
			this.meta = meta;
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
		super(Config.class, Meta.SINGLETON_COMPONENT_ID);
		this.builder = builder;
	}

	@Override
	public CurrencyConfig currency() {
		return this.builder.currency;
	}

	@Override
	public GridFeedInLimitationType gridFeedInLimitationType() {
		return this.builder.gridFeedInLimitationType;
	}

	@Override
	public boolean isEssChargeFromGridAllowed() {
		return this.builder.isEssChargeFromGridAllowed;
	}

	@Override
	public boolean isEssDischargeToGridAllowed() {
		return this.builder.isEssDischargeToGridAllowed;
	}

	@Override
	public int gridConnectionPointFuseLimit() {
		return this.builder.gridConnectionPointFuseLimit;
	}

	@Override
	public int maximumGridFeedInLimit() {
		return this.builder.maximumGridFeedInLimit;
	}

	@Override
	public int installedPvPeakPower() {
		return this.builder.installedPvPeakPower;
	}

	@Override
	public SubdivisionCode subdivisionCode() {
		return this.builder.subdivisionCode;
	}

	@Override
	public String placeName() {
		return this.builder.placeName;
	}

	@Override
	public String postcode() {
		return this.builder.postcode;
	}

	@Override
	public double latitude() {
		return this.builder.latitude;
	}

	@Override
	public double longitude() {
		return this.builder.longitude;
	}

	@Override
	public String timezone() {
		return this.builder.timezone;
	}

	@Override
	public int staticGridBuySoftLimit() {
		return this.builder.staticGridBuySoftLimit;
	}

	@Override
	public String gridBuySoftLimit() {
		return this.builder.gridBuySoftLimit;
	}

	@Override
	public ThirdPartyUsageAcceptance thirdPartyUsageAcceptance() {
		return this.builder.thirdPartyUsageAcceptance;
	}

	@Override
	public Environment environment() {
		return this.builder.environment;
	}

	@Override
	public EnvironmentStatus environmentStatus() {
		return this.builder.environmentStatus;
	}
}
