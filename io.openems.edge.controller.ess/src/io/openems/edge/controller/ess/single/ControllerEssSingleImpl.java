package io.openems.edge.controller.ess.single;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_BEFORE_CONTROLLERS;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static org.osgi.service.component.annotations.ConfigurationPolicy.REQUIRE;
import static org.osgi.service.component.annotations.ReferenceCardinality.MULTIPLE;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.event.propertytypes.EventTopics;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.jsonapi.ComponentJsonApi;
import io.openems.edge.common.jsonapi.JSCalendarApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.common.user.User;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.manager.UserEventsEsh;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.controller.ess.single.userevent.EssUserEvent;
import io.openems.edge.controller.ess.single.userevent.EssUserEventManager;
import io.openems.edge.controller.ess.single.userevent.EssUserEventRunContext;
import io.openems.edge.energy.api.EnergySchedulable;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssController.Limit;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.EssRunControl;
import io.openems.edge.ess.controller.api.LimitControllerEnergyScheduleHandler;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Ess.Controller.Single", //
		immediate = true, //
		configurationPolicy = REQUIRE//
)
@EventTopics({ //
		TOPIC_CYCLE_AFTER_PROCESS_IMAGE, //
		TOPIC_CYCLE_BEFORE_CONTROLLERS, //
})
@GenerateTargetsFromReferences({ "ess", "LimitController", "SetPointController", "RunController" })
public class ControllerEssSingleImpl extends AbstractOpenemsComponent implements OpenemsComponent, Controller,
		EventHandler, ControllerEssSingle, EnergySchedulable, ComponentJsonApi {

	private final Logger log = LoggerFactory.getLogger(ControllerEssSingleImpl.class);

	private Config config;
	private volatile boolean isBetaEnabled = false;
	private volatile boolean isActive = false;
	private final List<EssRunControl> runControllers = new CopyOnWriteArrayList<>();
	private volatile EssControllers<EssController.WithLimit<?, ?>> limitControllers = new EssControllers<>();
	private volatile EssControllers<EssController.WithSetPoint<?, ?>> setPointControllers = new EssControllers<>();
	private EshWithDifferentModes<EssMode, EnergyScheduler.OptimizationContext, EnergyScheduler.ScheduleContext> energyScheduleHandler;
	private PowerFlow powerFlow = null;
	private JSCalendar.Tasks<StoredUserEvent.GenericPayload> jsCalendarTasks = JSCalendar.Tasks.empty();
	private EssUserEventManager userEventManager;
	private JSCalendarApi.EventManagerStoreHandler eventStoreHandler;

	@Reference
	private Sum sum;

	@Reference
	private ComponentManager componentManager;

	@Reference(target = "(&(id=${config.ess_id})(enabled=true))")
	private ManagedSymmetricEss ess;

	private Meta meta;
	private final BiConsumer<Value<Boolean>, Value<Boolean>> onMetaPermissionChanged = (_, _) -> {
		this.triggerReschedule("ControllerEssSingleImpl::onMetaPermissionChanged()");
	};

	@Reference(policy = ReferencePolicy.DYNAMIC)
	@SuppressWarnings("unused")
	private synchronized void bindMeta(Meta meta) {
		if (this.meta != null) {
			this.removeMetaPermissionCallbacks(this.meta);
		}
		this.meta = meta;
		this.addMetaPermissionCallbacks(meta);
		this.updateBetaState(meta.getEnvironment() == Environment.BETA);
	}

	@SuppressWarnings("unused")
	private synchronized void updatedMeta(Meta meta) {
		final var wasActive = this.isActive;
		this.meta = meta;
		this.updateBetaState(meta.getEnvironment() == Environment.BETA);
		if (wasActive && this.isActive) {
			this.triggerReschedule("ControllerEssSingleImpl::updatedMeta()");
		}
	}

	@SuppressWarnings("unused")
	private synchronized void unbindMeta(Meta meta) {
		if (this.meta == meta) {
			this.removeMetaPermissionCallbacks(meta);
			this.meta = null;
			this.updateBetaState(false);
		}
	}

	private void addMetaPermissionCallbacks(Meta meta) {
		meta.getIsEssChargeFromGridAllowedChannel().onChange(this.onMetaPermissionChanged);
		meta.getIsEssDischargeToGridAllowedChannel().onChange(this.onMetaPermissionChanged);
	}

	private void removeMetaPermissionCallbacks(Meta meta) {
		meta.getIsEssChargeFromGridAllowedChannel().removeOnChangeCallback(this.onMetaPermissionChanged);
		meta.getIsEssDischargeToGridAllowedChannel().removeOnChangeCallback(this.onMetaPermissionChanged);
	}

	@Reference(//
			cardinality = MULTIPLE, policy = DYNAMIC, policyOption = GREEDY, //
			target = "(&(ess.id=${config.ess_id})(enabled=true))"//
	)
	@SuppressWarnings("unused")
	private synchronized void bindLimitController(EssController.WithLimit<?, ?> controller) {
		this.limitControllers = this.limitControllers.withController(controller);
		this.triggerReschedule("ControllerEssSingleImpl::bindLimitController()");
	}

	@SuppressWarnings("unused")
	private void updatedLimitController(EssController.WithLimit<?, ?> controller) {
		this.triggerReschedule("ControllerEssSingleImpl::updatedLimitController()");
	}

	@SuppressWarnings("unused")
	private synchronized void unbindLimitController(EssController.WithLimit<?, ?> controller) {
		this.limitControllers = this.limitControllers.withoutController(controller);
		this.triggerReschedule("ControllerEssSingleImpl::unbindLimitController()");
	}

	@Reference(//
			cardinality = MULTIPLE, policy = DYNAMIC, policyOption = GREEDY, //
			target = "(&(ess.id=${config.ess_id})(enabled=true))"//
	)
	@SuppressWarnings("unused")
	private synchronized void bindSetPointController(EssController.WithSetPoint<?, ?> controller) {
		this.setPointControllers = this.setPointControllers.withController(controller);
		this.triggerReschedule("ControllerEssSingleImpl::bindSetPointController()");
	}

	@SuppressWarnings("unused")
	private synchronized void updatedSetPointController(EssController.WithSetPoint<?, ?> controller) {
		this.triggerReschedule("ControllerEssSingleImpl::updatedSetPointController()");
	}

	@SuppressWarnings("unused")
	private synchronized void unbindSetPointController(EssController.WithSetPoint<?, ?> controller) {
		this.setPointControllers = this.setPointControllers.withoutController(controller);
		this.triggerReschedule("ControllerEssSingleImpl::unbindSetPointController()");
	}

	@Reference(cardinality = MULTIPLE, policy = DYNAMIC, policyOption = GREEDY, //
			target = "(&(ess.id=${config.ess_id})(enabled=true))")
	@SuppressWarnings("unused")
	private synchronized void bindRunController(EssRunControl controller) {
		this.runControllers.add(controller);
		if (this.isActive) {
			controller.disableRun();
		}
	}

	@SuppressWarnings("unused")
	private synchronized void unbindRunController(EssRunControl controller) {
		this.runControllers.remove(controller);
		if (this.isActive) {
			controller.enableRun();
		}
	}

	public ControllerEssSingleImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				ControllerEssSingle.ChannelId.values(), //
				Controller.ChannelId.values()//
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		final var clock = this.componentManager.getClock();
		this.userEventManager = new EssUserEventManager(clock);
		this.eventStoreHandler = new JSCalendarApi.EventManagerStoreHandler(this.userEventManager,
				this.componentManager, this.id(), "jsCalendar");
		this.updateUserEventsFromConfig(config.jsCalendar());
		this.energyScheduleHandler = EnergyScheduler.buildEnergyScheduleHandler(this, this::buildEnergySchedulerConfig);
		this.updateControlState();
		this.logTrace(() -> String.format(
				"Activated with modeSelectionStrategy=%s, manualMode=%s, defaultMode=%s and essId=%s",
				config.modeSelectionStrategy(), config.manualMode(), config.defaultMode(), config.ess_id()));
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		final var wasActive = this.isActive;
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.updateUserEventsFromConfig(config.jsCalendar());
		this.updateControlState();
		if (wasActive && this.isActive) {
			this.triggerReschedule("ControllerEssSingleImpl::modified()");
		}
	}

	@Override
	@Deactivate
	protected void deactivate() {
		this.config = null;
		this.updateControlState();
		this.userEventManager.dispose();
		super.deactivate();
	}

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		JSCalendarApi.buildJsonApiRoutes(builder, StoredUserEvent.GenericPayload.serializer(),
				() -> this.jsCalendarTasks,
				(payloadSerializer, user, tasks) -> this.persistUserEvents(payloadSerializer, user, tasks,
						"ControllerEssSingleImpl::jsCalendarUpdated()"));
	}

	private void updateUserEventsFromConfig(String jsCalendarConfig) {
		final var tasks = JSCalendar.Tasks.fromStringOrEmpty(this.componentManager.getClock(), jsCalendarConfig,
				StoredUserEvent.GenericPayload.serializer());
		this.jsCalendarTasks = tasks;
		this.userEventManager.setStoredEventsByJsCalendar(tasks.tasks);
	}

	private void onUserEventCompleted(UUID taskUid) {
		this.onUserEventsCompleted(Set.of(taskUid));
	}

	private void onUserEventsCompleted(Set<UUID> taskUids) {
		if (taskUids.isEmpty()) {
			return;
		}
		var updatedTasks = this.jsCalendarTasks;
		var removedAny = false;
		for (var uid : taskUids) {
			if (updatedTasks.tasks.stream().anyMatch(t -> t.uid().equals(uid))) {
				updatedTasks = updatedTasks.withRemovedTask(uid);
				removedAny = true;
			}
		}
		if (!removedAny) {
			return;
		}

		try {
			this.persistUserEvents(StoredUserEvent.GenericPayload.serializer(), User.INTERNAL, updatedTasks,
					"ControllerEssSingleImpl::onUserEventCompleted()");
		} catch (OpenemsNamedException e) {
			this.logWarn(this.log,
					"Failed to remove completed user events [" + taskUids + "] from configuration: " + e.getMessage());
		}
	}

	private synchronized void persistUserEvents(JsonSerializer<StoredUserEvent.GenericPayload> payloadSerializer,
			User user, JSCalendar.Tasks<StoredUserEvent.GenericPayload> tasks, String rescheduleReason)
			throws OpenemsNamedException {
		this.eventStoreHandler.storeEvents(payloadSerializer, user, tasks);
		this.jsCalendarTasks = tasks;
		this.triggerReschedule(rescheduleReason);
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isActive || !this.ess.isOnGridOrUndefined(m -> this.logWarn(this.log, m))) {
			this.powerFlow = null;
			return;
		}

		switch (event.getTopic()) {
		case TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
		-> {
			this.logTrace(() -> "Received cycle-after-process-image event; initializing power flow");
			this.initializePowerFlow();
		}
		case TOPIC_CYCLE_BEFORE_CONTROLLERS //
		-> {
			this.logTrace(() -> "Received cycle-before-controllers event; running limit controllers");
			this.runBefore();
		}
		}
	}

	private void initializePowerFlow() {
		final Integer essActivePower = this.ess.getActivePower().get();
		final Integer gridActivePower = this.sum.getGridActivePower().get();

		if (essActivePower == null || gridActivePower == null) {
			this.logWarn(this.log, "Cannot initialize power flow: essActivePower or gridActivePower not available");
			this.powerFlow = new PowerFlow();
			return;
		}

		this.powerFlow = new PowerFlow();

		final var activeGridBuyLimit = this.meta.getGridLimit().activeGridBuyLimit(//
				gridActivePower, //
				this.sum.getGridActivePowerL1().get(), //
				this.sum.getGridActivePowerL2().get(), //
				this.sum.getGridActivePowerL3().get());
		final var gridBuyLimitMode = switch (activeGridBuyLimit.reason()) {
		case FUSE_PROTECTION -> EssMode.FUSE_PROTECTION;
		case SOFT_LIMIT -> EssMode.GRID_BUY_LIMIT;
		};
		final var gridBuyLimit = calculateGridBuyLimit(essActivePower, gridActivePower, activeGridBuyLimit.power());
		final var gridSellLimit = this.calculateGridSellLimit(essActivePower, gridActivePower);

		// Grid-sell limit takes priority over grid-buy limit: never force discharging
		// beyond gridSellLimit (e.g. when a negative phase-aware fuse limit conflicts
		// with a strict grid-sell limit).
		final var effectiveGridBuyLimit = new Limit.GreaterOrEquals(//
				Math.min(gridBuyLimit.value(), gridSellLimit.value()));
		this.logTrace(() -> "Applying grid-buy limit (" + gridBuyLimitMode + ", active=" + activeGridBuyLimit.power()
				+ " W): " + effectiveGridBuyLimit);
		this.powerFlow = this.powerFlow.withLimit(gridBuyLimitMode, effectiveGridBuyLimit);

		this.logTrace(() -> "Applying grid-sell limit (" + EssMode.GRID_SELL_LIMIT + "): " + gridSellLimit);
		this.powerFlow = this.powerFlow.withLimit(EssMode.GRID_SELL_LIMIT, gridSellLimit);
	}

	private void runBefore() {
		if (this.powerFlow == null) {
			this.logWarn(this.log, "Skip runBefore(): powerFlow not initialized");
			return;
		}

		for (var mode : EssMode.values()) {
			final var controller = this.limitControllers.getActiveController(mode);
			if (controller == null) {
				continue;
			}

			final var limit = controller.getLimit();
			if (limit == null) {
				this.logTrace(() -> String.format("No limit provided by controller [%s] for mode [%s]", controller.id(),
						mode));
				continue;
			}

			this.logTrace(() -> String.format("Applying limit %s for mode %s to power flow", limit, mode));
			this.powerFlow = this.powerFlow.withLimit(mode, limit);

			// Update Limits for non-ESS Controllers
			try {
				switch (limit) {
				case EssController.Limit.GreaterOrEquals(int value) -> this.ess.setActivePowerGreaterOrEquals(value);
				case EssController.Limit.LessOrEquals(int value) -> this.ess.setActivePowerLessOrEquals(value);
				}
			} catch (OpenemsNamedException e) {
				this.logTrace(() -> String.format("Error applying limit %s for mode %s to ESS: %s", limit, mode,
						e.getMessage()));
			}
		}
	}

	@Override
	public void run() throws OpenemsNamedException {
		if (this.powerFlow == null || !this.isActive || !this.ess.isOnGridOrUndefined(m -> this.logWarn(this.log, m))) {
			return;
		}

		final var currentPeriod = this.energyScheduleHandler.getCurrentPeriod();
		final var scheduledMode = currentPeriod != null ? currentPeriod.mode() : null;
		setValue(this, ControllerEssSingle.ChannelId.SCHEDULED_MODE, scheduledMode);

		this.logTrace(() -> String.format(//
				"Running controller with currentPeriodMode=%s, modeSelectionStrategy=%s", //
				scheduledMode, this.config.modeSelectionStrategy()));

		final var activeEventResult = this.evaluateActiveUserEvent();
		final var preferredMode = activeEventResult != null && activeEventResult.getMode() != null //
				? activeEventResult.getMode() //
				: this.getPreferredMode(scheduledMode);
		final var eventPower = activeEventResult != null && activeEventResult.getMode() != null //
				? activeEventResult.getPowerW() //
				: null;
		final var fallbackMode = this.config.defaultMode().essMode;

		final var setPoint = this.resolveSetPoint(preferredMode, eventPower, fallbackMode,
				currentPeriod != null ? currentPeriod.coc() : null);

		this.logTrace(() -> String.format(//
				"Resolved ESS setpoint using preferredMode=%s, fallbackMode=%s -> setPoint=%s", //
				preferredMode, fallbackMode, setPoint));

		if (setPoint == null) {
			setValue(this, ControllerEssSingle.ChannelId.ACTUAL_MODE, EssMode.UNDEFINED);
			return;
		}

		this.ess.setActivePowerEqualsWithFilter(setPoint.value());
		setValue(this, ControllerEssSingle.ChannelId.ACTUAL_MODE, setPoint.essMode());
		setValue(this, ControllerEssSingle.ChannelId.ACTUAL_SETPOINT, setPoint.value());
	}

	@Override
	public EnergyScheduleHandler getEnergyScheduleHandler() {
		return this.energyScheduleHandler;
	}

	@Override
	public boolean isEnergySchedulingEnabled() {
		return this.isActive;
	}

	private void updateBetaState(boolean isBetaEnabled) {
		this.isBetaEnabled = isBetaEnabled;
		this.updateControlState();
	}

	private synchronized void updateControlState() {
		final boolean active = this.config != null && this.isEnabled() && this.isBetaEnabled;
		if (this.isActive == active) {
			return;
		}
		this.isActive = active;
		this.powerFlow = null;

		for (var ctrl : this.runControllers) {
			if (active) {
				ctrl.disableRun();
			} else {
				ctrl.enableRun();
			}
		}
		this.triggerRescheduleInternal("ControllerEssSingleImpl::updateControlState()");
	}

	private void triggerReschedule(String reason) {
		if (!this.isActive) {
			return;
		}
		this.triggerRescheduleInternal(reason);
	}

	private void triggerRescheduleInternal(String reason) {
		if (this.energyScheduleHandler != null) {
			this.logTrace(() -> "Triggering reschedule: " + reason);
			this.energyScheduleHandler.triggerReschedule(reason, OPTIMIZE_CURRENT_PERIOD);
		}
	}

	private static Limit.GreaterOrEquals calculateGridBuyLimit(int essActivePower, int gridActivePower,
			int gridBuyLimit) {
		final int realGridPower = gridActivePower + essActivePower; // 'real', without current ESS charge/discharge
		final int gridBuyLimitSetPoint = realGridPower - gridBuyLimit;
		return new Limit.GreaterOrEquals(gridBuyLimitSetPoint);
	}

	private Limit.LessOrEquals calculateGridSellLimit(int essActivePower, int gridActivePower) {
		final int gridSellLimit = this.meta.getGridLimit().gridSellHardLimitWithBuffer();
		final int realGridPower = gridActivePower + essActivePower; // 'real', without current ESS charge/discharge
		final int gridSellLimitSetPoint = realGridPower + gridSellLimit;
		return new Limit.LessOrEquals(gridSellLimitSetPoint);
	}

	private EssMode getPreferredMode(EssMode scheduledMode) {
		if (this.config.modeSelectionStrategy() == ModeSelectionStrategy.MANUAL) {
			return this.config.manualMode().essMode;
		}

		// Force modes are only active while driven by a live user event
		if (scheduledMode != null && !ForceEssModes.isMode(scheduledMode)) {
			return scheduledMode;
		}

		return this.config.defaultMode().essMode;
	}

	private EssUserEventRunContext evaluateActiveUserEvent() {
		this.removeExpiredOneShotTasks();
		final var meta = this.meta;
		if (meta == null) {
			return null;
		}
		final var activeEvent = this.userEventManager.getActiveEvent();
		if (activeEvent == null) {
			return null;
		}
		final var runContext = new EssUserEventRunContext(//
				this.ess.getSoc().get(), //
				meta.getIsEssChargeFromGridAllowed(), //
				meta.getIsEssDischargeToGridAllowed());
		if (!activeEvent.isExecutionPossible(runContext)) {
			return null;
		}
		activeEvent.run(runContext, () -> this.completeUserEvent(activeEvent));
		return runContext;
	}

	private void completeUserEvent(EssUserEvent event) {
		this.userEventManager.completeEvent(event);
		this.onUserEventCompleted(event.getKey().storedEventId());
	}

	private void removeExpiredOneShotTasks() {
		final var currentTasks = this.jsCalendarTasks;
		if (currentTasks.tasks.isEmpty()) {
			return;
		}
		final var now = LocalDateTime.now(this.componentManager.getClock());
		final var expiredUids = currentTasks.tasks.stream()//
				.filter(task -> task.recurrenceRules().isEmpty())//
				.filter(task -> task.start() != null && task.duration() != null && task.duration().isPositive())//
				.filter(task -> !now.isBefore(task.start().plus(task.duration())))//
				.map(JSCalendar.Task::uid)//
				.collect(Collectors.toSet());
		this.onUserEventsCompleted(expiredUids);
	}

	private PowerFlow.SetPoint resolveSetPoint(//
			EssMode preferredMode, //
			Integer eventPower, //
			EssMode fallbackMode, //
			EnergyScheduler.OptimizationContext optimizationContext) {
		final var setPoint = this.resolveSetPointForMode(preferredMode, eventPower, optimizationContext);

		if (setPoint != null || preferredMode == fallbackMode) {
			return setPoint;
		}

		this.logTrace(() -> String.format(//
				"No valid setpoint for preferredMode=%s; trying fallbackMode=%s", //
				preferredMode, fallbackMode));

		return this.resolveSetPointForMode(fallbackMode, null, optimizationContext);
	}

	private PowerFlow.SetPoint resolveSetPointForMode(//
			EssMode mode, //
			Integer eventPower, //
			EnergyScheduler.OptimizationContext singleOptimizationContext) {
		if (mode == null) {
			return null;
		}

		if (mode == EssMode.DISCHARGE_TO_GRID && !this.isDischargeToGridEnabled()) {
			this.logTrace(() -> "Grid mode [" + mode + "] is not enabled by both Meta and SingleController");
			return null;
		}

		if (ForceEssModes.isMode(mode)) {
			return ForceEssModes.resolveSetPoint(//
					mode, //
					eventPower, //
					this.ess, //
					this.powerFlow);
		}

		final var singleControllerModeSetPoint = this.resolveInternalModeSetPoint(mode);
		if (singleControllerModeSetPoint != null) {
			return singleControllerModeSetPoint;
		}

		final var controller = this.setPointControllers.getActiveController(mode);
		if (controller == null) {
			this.logWarn(this.log, "No active setpoint controller for mode [" + mode + "]");
			return null;
		}

		final var setPointControllerEsh = singleOptimizationContext == null ? null
				: singleOptimizationContext.setPointControllerEshs().byControllerId().get(controller.id());
		final var optimizationContext = setPointControllerEsh == null //
				? null //
				: setPointControllerEsh.getOptimizationContext();

		final var setPoint = this.fetchControllerSetPoint(controller, mode, optimizationContext);
		this.logTrace(() -> String.format("External setpoint: controller=%s, mode=%s, setPoint=%s", controller.id(),
				mode, setPoint));
		if (setPoint == null) {
			return null;
		}

		return this.powerFlow.applyLimits(mode, setPoint);
	}

	private PowerFlow.SetPoint resolveInternalModeSetPoint(EssMode mode) {

		if (StandardEssModes.isMode(mode)) {
			return StandardEssModes.resolveSetPoint(//
					mode, //
					this.ess, //
					this.sum, //
					this.powerFlow);
		}

		if (GridSellEssModes.isMode(mode)) {
			return GridSellEssModes.resolveSetPoint(//
					mode, //
					this.ess, //
					this.sum, //
					this.powerFlow, //
					this.isDischargeToGridEnabled());
		}

		return null;
	}

	@SuppressWarnings("unchecked")
	private Integer fetchControllerSetPoint(//
			EssController.WithSetPoint<?, ?> controller, //
			EssMode mode, //
			EssController.OptimizationContext optimizationContext) {
		try {
			return ((EssController.WithSetPoint<EssController.OptimizationContext, ?>) controller).getSetPoint(mode,
					optimizationContext);
		} catch (ClassCastException e) {
			this.logWarn(this.log, String.format("OptimizationContext type mismatch for controller [%s] and mode [%s]",
					controller.id(), mode));
			this.log.warn("Exception stacktrace", e);
			return controller.getSetPoint(mode, null);
		} catch (Exception e) {
			this.logWarn(this.log,
					String.format("Failed to resolve ESS active power setpoint for controller [%s] in mode [%s]: %s",
							controller.id(), mode, e.getMessage()));
			this.log.warn("Exception stacktrace", e);
			return null;
		}
	}

	private void logTrace(Supplier<String> messageSupplier) {
		if (this.config != null && this.config.logVerbosity() == LogVerbosity.TRACE) {
			this.logInfo(this.log, messageSupplier.get());
		}
	}

	@VisibleForTesting
	EnergyScheduler.Config buildEnergySchedulerConfig(EssControllerOptimizationContext context) {
		final var limitControllerEshsByControllerIdBuilder = ImmutableMap
				.<String, LimitControllerEnergyScheduleHandler<?, ?>>builder();
		this.limitControllers.getActiveControllersByMode().values().stream()//
				.distinct()//
				.forEach(ctrl -> limitControllerEshsByControllerIdBuilder.put(ctrl.id(),
						ctrl.buildLimitControllerEnergyScheduleHandler(context)));
		final var limitControllerEshsByControllerId = limitControllerEshsByControllerIdBuilder.build();

		final var setPointControllerEshsByControllerIdBuilder = ImmutableMap
				.<String, SetPointControllerEnergyScheduleHandler<?, ?>>builder();
		this.setPointControllers.getActiveControllersByMode().values().stream()//
				.distinct()//
				.forEach(ctrl -> setPointControllerEshsByControllerIdBuilder.put(ctrl.id(),
						ctrl.buildSetPointControllerEnergyScheduleHandler(context)));
		final var setPointControllerEshsByControllerId = setPointControllerEshsByControllerIdBuilder.build();

		final var hasUserEvents = !this.jsCalendarTasks.tasks.isEmpty() && !context.goc().periods().isEmpty();
		final var userEventsEsh = hasUserEvents //
				? this.userEventManager.createEshSnapshot(context.goc().periods().toUserEventPeriodInfos()) //
				: UserEventsEsh.<EssUserEvent>empty();

		return new EnergyScheduler.Config(//
				limitControllerEshsByControllerId, //
				setPointControllerEshsByControllerId, //
				ImmutableSet.copyOf(this.getInternalModesForOptimization()), //
				this.config.surplusChargeObjectiveEnabled(), //
				userEventsEsh, //
				this.meta != null && this.meta.getIsEssChargeFromGridAllowed(), //
				this.meta != null && this.meta.getIsEssDischargeToGridAllowed());
	}

	private Set<EssMode> getInternalModesForOptimization() {
		if (!this.config.gridSellOptimization()) {
			return EnumSet.noneOf(EssMode.class);
		}

		final var modes = EnumSet.of(//
				EssMode.DELAY_CHARGE, //
				EssMode.DISCHARGE_CONSUMPTION);

		if (this.isDischargeToGridEnabled()) {
			modes.add(EssMode.DISCHARGE_TO_GRID);
		}

		return modes;
	}

	private boolean isDischargeToGridEnabled() {
		return this.config.dischargeToGridEnabled() && this.meta.getIsEssDischargeToGridAllowed();
	}

	@VisibleForTesting
	void setEnergyScheduleHandlerForTest(
			EshWithDifferentModes<EssMode, EnergyScheduler.OptimizationContext, EnergyScheduler.ScheduleContext> esh) {
		this.energyScheduleHandler = esh;
	}
}
