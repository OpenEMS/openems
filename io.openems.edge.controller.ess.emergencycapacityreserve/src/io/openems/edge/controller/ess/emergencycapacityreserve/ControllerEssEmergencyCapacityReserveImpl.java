package io.openems.edge.controller.ess.emergencycapacityreserve;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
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
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.annotations.VisibleForTesting;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.channel.IntegerReadChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.filter.RampFilter;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.controller.ess.emergencycapacityreserve.statemachine.Context;
import io.openems.edge.controller.ess.emergencycapacityreserve.statemachine.StateMachine;
import io.openems.edge.controller.ess.emergencycapacityreserve.statemachine.StateMachine.State;
import io.openems.edge.energy.api.EnergySchedulable;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.EssRunControl;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Controller.Ess.EmergencyCapacityReserve", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@GenerateTargetsFromReferences("ess")
public class ControllerEssEmergencyCapacityReserveImpl extends AbstractOpenemsComponent
		implements ControllerEssEmergencyCapacityReserve, Controller, OpenemsComponent, EssRunControl,
		EnergySchedulable, EssController.WithLimit<EnergyScheduler.OptimizationContext, EmptyScheduleContext> {

	/** Minimum reserve SoC value in [%]. */
	private static final int reservSocMinValue = 5;
	/** Maximum reserve SoC value in [%]. */
	private static final int reservSocMaxValue = 100;

	private final Logger log = LoggerFactory.getLogger(ControllerEssEmergencyCapacityReserveImpl.class);
	private final StateMachine stateMachine = new StateMachine(State.UNDEFINED);
	private final RampFilter rampFilter = new RampFilter();

	@Reference
	private ComponentManager componentManager;

	@Reference
	private Sum sum;

	@Reference(updated = "updatedMeta")
	private Meta meta;

	@SuppressWarnings("unused")
	private void updatedMeta(Meta meta) {
		this.triggerReschedule("ControllerEssEmergencyCapacityReserveImpl::updatedMeta()");
	}

	@Reference(policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.ess_id})(enabled=true))")
	private ManagedSymmetricEss ess;

	private Config config;
	private volatile boolean isRunEnabled = true;
	private EnergyScheduleHandler.WithOnlyOneMode energyScheduleHandler;

	public ControllerEssEmergencyCapacityReserveImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Controller.ChannelId.values(), //
				ControllerEssEmergencyCapacityReserve.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.updateConfig(config);
		this.energyScheduleHandler = EnergyScheduler.buildEnergyScheduleHandler(this,
				() -> this.config.enabled() && this.config.isReserveSocEnabled() ? new EnergyScheduler.Config(
						this.config.reserveSoc(), this.meta.getIsEssChargeFromGridAllowed()) : null);
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.updateConfig(config);
		this.triggerReschedule("ControllerEssEmergencyCapacityReserveImpl::modified()");
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public void run() throws OpenemsNamedException {
		setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.RUN_ENABLED, this.isRunEnabled);
		if (!this.isRunEnabled) {
			return;
		}

		final var context = this.handleStateMachine();
		Integer actualReserveSoc = null;

		if (this.config.isReserveSocEnabled()) {
			actualReserveSoc = this.config.reserveSoc();
			final var activePowerConstraint = this.calculateActivePowerConstraint(context);

			this.ess.setActivePowerLessOrEquals(activePowerConstraint);
			this._setDebugSetActivePowerLessOrEquals(activePowerConstraint);
			this._setDebugTargetPower(context.getTargetPower());
			this._setDebugRampPower(context.getRampPower());
		}

		this._setActualReserveSoc(actualReserveSoc);
	}

	/**
	 * Update {@link Config} for the controller.
	 *
	 * @param config to update
	 */
	private void updateConfig(Config config) {
		this.config = config;

		var enableWarning = false;
		if (this.config.reserveSoc() < reservSocMinValue || this.config.reserveSoc() > reservSocMaxValue) {
			enableWarning = true;
		}

		this._setRangeOfReserveSocOutsideAllowedValue(enableWarning);
	}

	/**
	 * Handle different {@link State} of the {@link StateMachine}.
	 *
	 * @return created {@link Context}
	 */
	private Context handleStateMachine() {
		this._setStateMachine(this.stateMachine.getCurrentState());

		var soc = this.ess.getSoc();
		var maxApparentPower = this.ess.getMaxApparentPower();

		Integer socToUse = null;
		if (!soc.isDefined()) {
			// use last valid soc value
			var lastSocValue = this.getLastValidSoc(this.ess.getSocChannel());
			if (lastSocValue.isPresent()) {
				socToUse = lastSocValue.getAsInt();
			}
		} else {
			// use current soc value
			socToUse = soc.get();
		}

		if (socToUse == null || !maxApparentPower.isDefined()) {
			this.stateMachine.forceNextState(State.NO_LIMIT);
		}
		var context = new Context(this, this.sum, maxApparentPower.get(), socToUse, this.config.reserveSoc(),
				this.meta.getIsEssChargeFromGridAllowed());
		try {
			this.stateMachine.run(context);

			this.channel(Controller.ChannelId.RUN_FAILED).setNextValue(false);

		} catch (OpenemsNamedException e) {
			this.channel(Controller.ChannelId.RUN_FAILED).setNextValue(true);
			this.logError(this.log, "StateMachine failed: " + e.getMessage());
		}

		return context;
	}

	/**
	 * Get last defined value of an {@link IntegerReadChannel} as an
	 * {@link OptionalInt}.
	 *
	 * @param channel {@link IntegerReadChannel} to get values
	 * @return Last defined value from given {@link IntegerReadChannel}
	 */
	private OptionalInt getLastValidSoc(IntegerReadChannel channel) {
		// get first defined value
		return channel.getPastValues().values() //
				.stream() //
				.filter(Value::isDefined) //
				.mapToInt(Value::get) //
				.findFirst();
	}

	/**
	 * Calculates the ESS active power constraint for the given {@link Context}.
	 *
	 * @param context the {@link Context} from {@link #handleStateMachine()}
	 * @return the constraint in [W], or {@code null}
	 */
	@VisibleForTesting
	Integer calculateActivePowerConstraint(Context context) {
		final var activePowerConstraint = this.rampFilter.getFilteredValueAsInteger(//
				context.getTargetPower(), context.getRampPower());

		if (activePowerConstraint != null && context.maxApparentPower > activePowerConstraint) {
			return activePowerConstraint;
		}
		return null;
	}

	@Override
	public void enableRun() {
		this.setRunEnabled(true);
	}

	@Override
	public void disableRun() {
		this.setRunEnabled(false);
	}

	@Override
	public EnergyScheduleHandler.WithOnlyOneMode getEnergyScheduleHandler() {
		return this.energyScheduleHandler;
	}

	@Override
	public boolean isEnergySchedulingEnabled() {
		return this.isRunEnabled;
	}

	private void setRunEnabled(boolean enabled) {
		if (this.isRunEnabled == enabled) {
			return;
		}
		this.isRunEnabled = enabled;
	}

	private void triggerReschedule(String reason) {
		if (this.isRunEnabled && this.energyScheduleHandler != null) {
			this.energyScheduleHandler.triggerReschedule(reason, OPTIMIZE_CURRENT_PERIOD);
		}
	}

	@Override
	public String getEssId() {
		return this.config.ess_id();
	}

	@Override
	public EssMode getEssMode() {
		return EssMode.EMERGENCY_CAPACITY_RESERVE;
	}

	@Override
	public LimitControllerEnergyScheduleHandler<EnergyScheduler.OptimizationContext, EmptyScheduleContext> buildLimitControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context) {
		final var minSoc = this.config.isReserveSocEnabled() ? this.config.reserveSoc() : null;
		return EnergyScheduler.buildEssControllerEnergyScheduleHandler(context.goc(),
				new EnergyScheduler.Config(minSoc, this.meta.getIsEssChargeFromGridAllowed()));
	}

	@Override
	public Limit getLimit() {
		if (!this.config.isReserveSocEnabled()) {
			setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.ACTUAL_RESERVE_SOC, null);
			return null;
		}

		final var context = this.handleStateMachine();
		final int actualReserveSoc = this.config.reserveSoc();
		final Integer activePowerConstraint = this.calculateActivePowerConstraint(context);

		setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_TARGET_POWER, context.getTargetPower());
		setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_RAMP_POWER, context.getRampPower());
		setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.ACTUAL_RESERVE_SOC, actualReserveSoc);
		setValue(this, ControllerEssEmergencyCapacityReserve.ChannelId.DEBUG_SET_ACTIVE_POWER_LESS_OR_EQUALS,
				activePowerConstraint);

		if (activePowerConstraint == null) {
			return null;
		}
		return new Limit.LessOrEquals(activePowerConstraint);
	}
}
