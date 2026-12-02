package io.openems.edge.controller.ess.timeofusetariff;

import static io.openems.common.utils.FunctionUtils.doNothing;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.buildEnergyScheduleHandler;
import static io.openems.edge.controller.ess.timeofusetariff.Mode.OFF;
import static io.openems.edge.controller.ess.timeofusetariff.StateMachine.CHARGE_GRID;
import static io.openems.edge.controller.ess.timeofusetariff.StateMachine.DELAY_DISCHARGE;
import static io.openems.edge.controller.ess.timeofusetariff.Utils.MAX_SOC_CHARGE_FROM_GRID;
import static io.openems.edge.controller.ess.timeofusetariff.Utils.calculateApplyMode;
import static io.openems.edge.controller.ess.timeofusetariff.Utils.calculateChargeFromGridPower;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static java.lang.Math.abs;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
import static org.osgi.service.component.annotations.ReferenceCardinality.MULTIPLE;
import static org.osgi.service.component.annotations.ReferenceCardinality.OPTIONAL;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.jsonapi.ComponentJsonApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.controller.ess.gridoptimizedcharge.ControllerEssGridOptimizedCharge;
import io.openems.edge.controller.ess.timeofusetariff.Utils.ApplyMode;
import io.openems.edge.controller.ess.timeofusetariff.jsonrpc.GetScheduleRequest;
import io.openems.edge.controller.ess.timeofusetariff.jsonrpc.GetScheduleResponse;
import io.openems.edge.energy.api.EnergySchedulable;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.ess.api.HybridEss;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.EssRunControl;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;
import io.openems.edge.timedata.api.Timedata;
import io.openems.edge.timedata.api.TimedataProvider;
import io.openems.edge.timedata.api.utils.CalculateActiveTime;
import io.openems.edge.timeofusetariff.api.TariffManager;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Controller.Ess.Time-Of-Use-Tariff", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE)
@GenerateTargetsFromReferences({ "ess", "CtrlGridOptimizedCharge" })
public class TimeOfUseTariffControllerImpl extends AbstractOpenemsComponent implements TimeOfUseTariffController,
		EnergySchedulable, EssController.WithSetPoint<EmptyOptimizationContext, EmptyScheduleContext>, EssRunControl,
		Controller, OpenemsComponent, TimedataProvider, ComponentJsonApi {

	private final CalculateActiveTime calculateDelayedTime = new CalculateActiveTime(this,
			TimeOfUseTariffController.ChannelId.DELAYED_TIME);
	private final CalculateActiveTime calculateChargedTime = new CalculateActiveTime(this,
			TimeOfUseTariffController.ChannelId.CHARGED_TIME);

	@Reference
	private ConfigurationAdmin cm;

	@Reference
	private ComponentManager componentManager;

	@Reference
	private Meta meta;

	@Reference
	private Sum sum;

	@Reference
	private TariffManager tariffManager;

	@Reference(policyOption = GREEDY, cardinality = OPTIONAL)
	private volatile Timedata timedata;

	@Reference(policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, target = "(&(enabled=true)(id=${config.ess_id}))")
	private ManagedSymmetricEss ess;

	private volatile boolean isRunEnabled = true;
	private ApplyMode providedMode;

	private final List<ControllerEssGridOptimizedCharge> ctrlGridOptimizedCharges = new CopyOnWriteArrayList<>();

	@Reference(policy = DYNAMIC, policyOption = GREEDY, cardinality = MULTIPLE, //
			target = "(&(ess.id=${config.ess_id})(enabled=true))")
	private void bindCtrlGridOptimizedCharge(ControllerEssGridOptimizedCharge ctrl) {
		this.ctrlGridOptimizedCharges.add(ctrl);
		this.triggerReschedule("TimeOfUseTariffControllerImpl::bindCtrlGridOptimizedCharge");
	}

	@SuppressWarnings("unused")
	private void updatedCtrlGridOptimizedCharge(ControllerEssGridOptimizedCharge ctrl) {
		this.triggerReschedule("TimeOfUseTariffControllerImpl::updatedCtrlGridOptimizedCharge");
	}

	@SuppressWarnings("unused")
	private void unbindCtrlGridOptimizedCharge(ControllerEssGridOptimizedCharge ctrl) {
		this.ctrlGridOptimizedCharges.remove(ctrl);
		ctrl.setRunEnabledByTimeOfUse(true);
		this.triggerReschedule("TimeOfUseTariffControllerImpl::unbindCtrlGridOptimizedCharge");
	}

	private EshWithDifferentModes<StateMachine, EnergyScheduler.OptimizationContext, Void> energyScheduleHandler;
	private Config config = null;

	public TimeOfUseTariffControllerImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Controller.ChannelId.values(), //
				TimeOfUseTariffController.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.energyScheduleHandler = buildEnergyScheduleHandler(this, //
				() -> this.config.enabled() && this.config.mode() == Mode.AUTOMATIC //
						? this.buildEnergySchedulerConfig() //
						: null);
		this.config = config;

		if (!config.enabled()) {
			this.enableRunOnGridOptimizedChargeControllers();
		}
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.config = config;

		if (!config.enabled()) {
			this.enableRunOnGridOptimizedChargeControllers();
		}

		this.triggerReschedule("TimeOfUseTariffControllerImpl::modified()");
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
		this.enableRunOnGridOptimizedChargeControllers();
	}

	@Override
	public void run() throws OpenemsNamedException {
		if (!this.isRunEnabled) {
			this.updateState(
					this.providedMode != null ? this.providedMode : new ApplyMode(StateMachine.BALANCING, null));
			this.providedMode = null;
			return;
		}

		if (this.config.mode() == OFF) {
			this.enableRunOnGridOptimizedChargeControllers();
		} else {
			this.disableRunOnGridOptimizedChargeControllers();
		}

		final var gridLimit = this.meta.getGridLimit();
		final var clock = this.componentManager.getClock();
		final var currentPeriod = this.energyScheduleHandler.getCurrentPeriod();

		final var am = switch (this.config.mode()) {
		case AUTOMATIC //
			-> calculateApplyMode(this.sum, this.ess, gridLimit, currentPeriod, null, clock);
		case MANUAL //
			-> calculateApplyMode(this.sum, this.ess, gridLimit, currentPeriod, this.config.manualMode(), clock);
		case OFF //
			-> new ApplyMode(StateMachine.BALANCING, null);
		};

		this.updateState(am);

		// Apply ActivePower set-point
		this.ess.setActivePowerEqualsWithFilter(am.setPoint());
	}

	private void updateState(ApplyMode am) {
		this._setStateMachine(am.actualMode());
		this.calculateChargedTime.update(am.actualMode() == CHARGE_GRID);
		this.calculateDelayedTime.update(am.actualMode() == DELAY_DISCHARGE);

		final var gridBuyPrice = this.tariffManager.getGridBuyDayAheadPrices()//
				.getAt(this.componentManager.getClock().instant());
		this._setQuarterlyPrices(gridBuyPrice);
	}

	@Override
	public Set<EssMode> getEssModes() {
		if (!this.isEnabled() || this.config.mode() == Mode.OFF) {
			return Set.of();
		}

		final var modes = EnumSet.of(EssMode.DELAY_DISCHARGE);

		if (this.config.controlMode().modes.contains(CHARGE_GRID) && this.meta.getIsEssChargeFromGridAllowed()) {
			modes.addAll(EnumSet.of(//
					EssMode.CHARGE_FROM_GRID_25, //
					EssMode.CHARGE_FROM_GRID_50, //
					EssMode.CHARGE_FROM_GRID_75, //
					EssMode.CHARGE_FROM_GRID_100));
		}

		return modes;
	}

	@Override
	public SetPointControllerEnergyScheduleHandler<EmptyOptimizationContext, EmptyScheduleContext> buildSetPointControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context) {
		return EnergyScheduler.buildSetPointControllerEnergyScheduleHandler(this.getEssModes());
	}

	@Override
	public Integer getSetPoint(EssMode mode, EmptyOptimizationContext optimizationContext) {
		if (!this.getEssModes().contains(mode)) {
			return null;
		}

		final Integer gridActivePower = this.sum.getGridActivePower().get();
		final Integer essActivePower = this.ess.getActivePower().get();

		if (gridActivePower == null || essActivePower == null) {
			return null;
		}

		final Integer setPoint = switch (mode) {
		case DELAY_DISCHARGE //
			-> resolveDelayDischargeSetPoint(gridActivePower, essActivePower, this.ess);

		case CHARGE_FROM_GRID_25, //
				CHARGE_FROM_GRID_50, //
				CHARGE_FROM_GRID_75, //
				CHARGE_FROM_GRID_100 //
			-> resolveChargeFromGridSetPoint(mode, gridActivePower, essActivePower, this.ess);

		default //
			-> throw new IllegalArgumentException("Unsupported ESS mode: " + mode);
		};

		if (setPoint == null) {
			return null;
		}

		this.providedMode = new ApplyMode(//
				mode == EssMode.DELAY_DISCHARGE //
						? DELAY_DISCHARGE //
						: CHARGE_GRID, //
				setPoint);

		return setPoint;
	}

	private static Integer resolveDelayDischargeSetPoint(//
			int gridActivePower, //
			int essActivePower, //
			ManagedSymmetricEss ess) {

		final int balancingSetPoint = gridActivePower + essActivePower;

		final int delayDischargeSetPoint = switch (ess) {
		case HybridEss e //
			-> max(0, essActivePower - e.getDcDischargePower().orElse(0));

		default //
			-> 0;
		};

		// Allow charging of ESS
		return min(delayDischargeSetPoint, balancingSetPoint);
	}

	private static Integer resolveChargeFromGridSetPoint(//
			EssMode mode, //
			int gridActivePower, //
			int essActivePower, //
			ManagedSymmetricEss ess) {

		final Integer allowedChargePower = ess.getAllowedChargePower().get();

		if (allowedChargePower == null) {
			return null;
		}

		final int balancingSetPoint = gridActivePower + essActivePower;

		final int targetChargePower = calculateChargeFromGridPower(mode, abs(allowedChargePower));

		final int chargeFromGridSetPoint = switch (ess) {
		case HybridEss e //
			-> max(0, essActivePower - e.getDcDischargePower().orElse(0)) - targetChargePower;

		default //
			-> -targetChargePower;
		};

		final Integer soc = ess.getSoc().get();

		if (soc != null && soc >= MAX_SOC_CHARGE_FROM_GRID) {
			return balancingSetPoint;
		}

		return min(balancingSetPoint, chargeFromGridSetPoint);
	}

	@Override
	public Timedata getTimedata() {
		return this.timedata;
	}

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		builder.handleRequest(GetScheduleRequest.METHOD, call -> {
			return GetScheduleResponse.from(call.getRequest().getId(), this.id(), this.componentManager.getClock(),
					this.ess, this.timedata, this.energyScheduleHandler);
		});
	}

	@Override
	public String debugLog() {
		var b = new StringBuilder() //
				.append(this.getStateMachine()); //

		if (this.energyScheduleHandler.getCurrentPeriod() == null) {
			b.append("|No Schedule available");
		}

		return b.toString();
	}

	@Override
	public EshWithDifferentModes<StateMachine, EnergyScheduler.OptimizationContext, Void> getEnergyScheduleHandler() {
		return this.energyScheduleHandler;
	}

	@Override
	public boolean isEnergySchedulingEnabled() {
		return this.isRunEnabled;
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
	public String getEssId() {
		return this.config.ess_id();
	}

	private void setRunEnabled(boolean enabled) {
		if (this.isRunEnabled == enabled) {
			return;
		}
		this.isRunEnabled = enabled;
		this.providedMode = null;
	}

	private void triggerReschedule(String reason) {
		if (this.isRunEnabled && this.energyScheduleHandler != null) {
			this.energyScheduleHandler.triggerReschedule(reason, OPTIMIZE_CURRENT_PERIOD);
		}
	}

	private EnergyScheduler.Config buildEnergySchedulerConfig() {
		final var ctrlGridOptimizedCharge = this.ctrlGridOptimizedCharges.stream()//
				.findFirst()//
				.orElse(null);

		Double targetSocBuffer = null;
		LocalTime manualTargetTime = null;

		if (ctrlGridOptimizedCharge != null) {
			switch (ctrlGridOptimizedCharge.getMode()) {
			case MANUAL -> manualTargetTime = ctrlGridOptimizedCharge.getManualTargetTime();
			case AUTOMATIC -> targetSocBuffer = ctrlGridOptimizedCharge.getRiskLevel().socBuffer;
			case OFF -> doNothing();
			}
		}

		return new EnergyScheduler.Config(this.getActiveModes(), targetSocBuffer, manualTargetTime);
	}

	private void enableRunOnGridOptimizedChargeControllers() {
		this.ctrlGridOptimizedCharges.forEach(ctrl -> ctrl.setRunEnabledByTimeOfUse(true));
	}

	private void disableRunOnGridOptimizedChargeControllers() {
		this.ctrlGridOptimizedCharges.forEach(ctrl -> ctrl.setRunEnabledByTimeOfUse(false));
	}

	private List<StateMachine> getActiveModes() {
		final var activeModes = new ArrayList<>(this.config.controlMode().modes);
		final boolean hasGridOptimizedCharge = this.ctrlGridOptimizedCharges.stream()//
				.anyMatch(ctrl -> ctrl.getMode() != io.openems.edge.controller.ess.gridoptimizedcharge.Mode.OFF);
		if (hasGridOptimizedCharge) {
			activeModes.addAll(List.of(//
					StateMachine.DELAY_CHARGE, //
					StateMachine.LIMIT_CHARGE, //
					StateMachine.DISCHARGE_CONSUMPTION));
		}
		return List.copyOf(activeModes);
	}
}
