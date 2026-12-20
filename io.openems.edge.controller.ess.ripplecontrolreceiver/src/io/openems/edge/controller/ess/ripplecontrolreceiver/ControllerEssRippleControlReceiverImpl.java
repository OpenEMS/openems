package io.openems.edge.controller.ess.ripplecontrolreceiver;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.ESS_ACTIVE_POWER_LIMIT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.GRID_FEED_IN_LIMIT;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.ControllerEssRippleControlReceiver.ChannelId.RESTRICTION_MODE;
import static io.openems.edge.controller.ess.ripplecontrolreceiver.EssRestrictionLevel.NO_RESTRICTION;
import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.OptionalInt;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.component.annotations.ReferencePolicyOption;
import org.osgi.service.metatype.annotations.Designate;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.channel.BooleanReadChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.meta.GridFeedInLimitationType;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.sum.GridMode;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.meter.api.ElectricityMeter;
import io.openems.edge.timedata.api.Timedata;
import io.openems.edge.timedata.api.TimedataProvider;
import io.openems.edge.timedata.api.utils.CalculateActiveTime;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Controller.Ess.RippleControlReceiver", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@GenerateTargetsFromReferences({ "ess", "meter" })
public class ControllerEssRippleControlReceiverImpl extends AbstractOpenemsComponent implements //
		ControllerEssRippleControlReceiver, Controller, OpenemsComponent, TimedataProvider {

	/** Maximum relaxation of the Ess limit per Cycle in % of MaxApparentPower. */
	private static final int RAMP_PERCENT_PER_CYCLE = 2;

	@Reference
	private Sum sum;

	@Reference
	private Meta meta;

	@Reference(policy = ReferencePolicy.DYNAMIC, policyOption = ReferencePolicyOption.GREEDY, cardinality = ReferenceCardinality.OPTIONAL)
	private volatile Timedata timedata = null;

	@Reference
	private ComponentManager componentManager;

	@Reference(policy = STATIC, policyOption = GREEDY, cardinality = OPTIONAL, target = "(&(id=${config.ess_id})(enabled=true))")
	private ManagedSymmetricEss ess;

	@Reference(policy = STATIC, policyOption = GREEDY, cardinality = OPTIONAL, target = "(&(id=${config.meter_id})(enabled=true))")
	private ElectricityMeter meter;

	private EssRestrictionLevel currentRestriction = NO_RESTRICTION;
	private ChannelAddress zeroPercentChannelAddress;
	private ChannelAddress thirtyPercentChannelAddress;
	private ChannelAddress sixtyPercentChannelAddress;
	private Integer lastEssActivePowerLimit;

	private final CalculateActiveTime cumulatedRestrictionTime = new CalculateActiveTime(this,
			ControllerEssRippleControlReceiver.ChannelId.CUMULATED_RESTRICTION_TIME);

	public ControllerEssRippleControlReceiverImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Controller.ChannelId.values(), //
				ControllerEssRippleControlReceiver.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) throws OpenemsNamedException {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.applyConfig(config);
	}

	@Modified
	protected void modified(ComponentContext context, Config config) throws OpenemsNamedException {
		super.modified(context, config.id(), config.alias(), config.enabled()); //
		this.applyConfig(config);
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public void run() throws OpenemsNamedException {
		var restriction = NO_RESTRICTION;
		// Keep the restriction unless the system is known to be off-grid, e.g. while
		// the GridMode is still UNDEFINED after a restart
		if (this.sum.getGridMode() != GridMode.OFF_GRID) {
			restriction = EssRestrictionLevel.getRestrictionLevelByPriority(//
					this.isRestrictionActive(this.zeroPercentChannelAddress), //
					this.isRestrictionActive(this.thirtyPercentChannelAddress), //
					this.isRestrictionActive(this.sixtyPercentChannelAddress));
		}

		// This may split into different cumulated times for each restriction level
		this.cumulatedRestrictionTime.update(restriction != NO_RESTRICTION);
		this.currentRestriction = restriction;
		setValue(this, RESTRICTION_MODE, restriction);

		final var gridFeedInLimit = calculateGridFeedInLimit(restriction, //
				this.meta.getInstalledPvPeakPower(), //
				this.ess == null ? null : this.ess.getMaxApparentPower().get());
		setValue(this, GRID_FEED_IN_LIMIT, gridFeedInLimit);

		this.applyEssLimit(gridFeedInLimit);
	}

	/**
	 * Applies the allowed grid feed-in as AC active power limit to the configured
	 * Ess.
	 *
	 * <p>
	 * Used if the ripple control signals are not wired to the battery inverter
	 * itself, e.g. on a cluster master: the limit on the cluster Ess is distributed
	 * to the slaves (via Edge2Edge), which curtail their PV accordingly.
	 *
	 * @param gridFeedInLimit the allowed grid feed-in in [W]; null for no limit
	 * @throws OpenemsNamedException on error
	 */
	private void applyEssLimit(Integer gridFeedInLimit) throws OpenemsNamedException {
		if (this.ess == null || gridFeedInLimit == null) {
			this.lastEssActivePowerLimit = null;
			setValue(this, ESS_ACTIVE_POWER_LIMIT, null);
			return;
		}

		final var limit = calculateEssLimit(new EssLimitInput(//
				gridFeedInLimit, //
				this.ess.getMaxApparentPower().orElse(0), //
				this.ess.getActivePower().get(), //
				this.meter == null ? null : this.meter.getActivePower().get(), //
				this.lastEssActivePowerLimit));
		this.ess.setActivePowerLessOrEquals(limit);
		this.lastEssActivePowerLimit = limit;
		setValue(this, ESS_ACTIVE_POWER_LIMIT, limit);
	}

	/**
	 * Calculates the allowed grid feed-in for a restriction.
	 *
	 * @param restriction      the {@link EssRestrictionLevel}
	 * @param pvPeakPower      the installed PV peak power in [Wp]; null if unknown
	 * @param maxApparentPower the MaxApparentPower of the Ess in [VA] as fallback
	 *                         reference; null if unknown
	 * @return the allowed grid feed-in in [W]; null if there is no restriction or
	 *         no reference power
	 */
	protected static Integer calculateGridFeedInLimit(EssRestrictionLevel restriction, Integer pvPeakPower,
			Integer maxApparentPower) {
		if (restriction == NO_RESTRICTION) {
			return null;
		}
		final Integer referencePower = pvPeakPower != null && pvPeakPower > 0 //
				? pvPeakPower //
				: maxApparentPower;
		if (referencePower == null) {
			return null;
		}
		return (int) (referencePower * restriction.getLimitationFactor());
	}

	protected record EssLimitInput(//
			int gridFeedInLimit, //
			int maxApparentPower, //
			Integer essActivePower, //
			Integer gridActivePower, //
			Integer previousEssActivePowerLimit //
	) {
	}

	/**
	 * Calculates the AC active power limit of the Ess for an allowed grid feed-in.
	 *
	 * <p>
	 * With a grid meter the limit is referenced to the grid connection point, so
	 * own consumption can still be covered: limit = grid + ess + allowed feed-in.
	 * The limit is never negative, i.e. it never commands charging from grid. A
	 * stricter limit applies immediately, a weaker one is relaxed by at most
	 * {@value #RAMP_PERCENT_PER_CYCLE} % of MaxApparentPower per Cycle.
	 *
	 * @param input the values of the current Cycle
	 * @return the AC active power limit in [W]
	 */
	protected static int calculateEssLimit(EssLimitInput input) {
		final var target = input.essActivePower() == null || input.gridActivePower() == null //
				// Without a valid grid-point calculation, restrict the Ess output itself
				? input.gridFeedInLimit() //
				: input.gridActivePower() + input.essActivePower() + input.gridFeedInLimit();
		final var maxStep = (int) ((long) input.maxApparentPower() * RAMP_PERCENT_PER_CYCLE / 100);
		return applyRamp(Math.max(0, target), input.previousEssActivePowerLimit(), maxStep);
	}

	protected static int applyRamp(int target, Integer previous, int maxStep) {
		if (previous == null || target <= previous) {
			return target;
		}
		return Math.min(target, previous + maxStep);
	}

	protected boolean isRestrictionActive(ChannelAddress inputChannelAddress) throws OpenemsNamedException {
		BooleanReadChannel inputChannel = this.componentManager.getChannel(inputChannelAddress);
		// 0/1 is reversed on relays board
		return !inputChannel.value().orElse(true);
	}

	@Override
	public EssRestrictionLevel essRestrictionLevel() {
		return this.currentRestriction;
	}

	@Override
	public Timedata getTimedata() {
		return this.timedata;
	}

	private void applyConfig(Config config) throws OpenemsNamedException {
		this.zeroPercentChannelAddress = ChannelAddress.fromString(config.inputChannelAddress1());
		this.thirtyPercentChannelAddress = ChannelAddress.fromString(config.inputChannelAddress2());
		this.sixtyPercentChannelAddress = ChannelAddress.fromString(config.inputChannelAddress3());
		this.lastEssActivePowerLimit = null;
	}

	@Override
	public String debugLog() {
		final var gridFeedInLimit = this.getGridFeedInLimit();
		final var essLimit = this.getEssActivePowerLimitChannel().value();
		return "Current limitation: " + this.getRestrictionMode().getName() //
				+ (gridFeedInLimit.isDefined() ? "|Grid limit: " + gridFeedInLimit.get() + " W" : "") //
				+ (essLimit.isDefined() ? "|Ess limit: " + essLimit.get() + " W" : "");
	}

	/**
	 * Calculates the feed-in limit from the meta component's grid feed-in
	 * limitation.
	 * 
	 * @param type  the type of grid feed-in limitation
	 * @param limit the limit value (in W) if type is DYNAMIC_LIMITATION
	 * @return the dynamic feed-in limit as OptionalInt
	 */
	public static OptionalInt feedInLimitFromMetaLimits(GridFeedInLimitationType type, Value<Integer> limit) {
		return switch (type) {
		case DYNAMIC_LIMITATION -> {
			if (limit.isDefined()) {
				yield OptionalInt.of(limit.get());
			}
			yield OptionalInt.empty();
		}
		case NO_LIMITATION -> OptionalInt.empty();
		case UNDEFINED -> OptionalInt.empty();
		};
	}
}