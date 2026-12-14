package io.openems.edge.controller.evse.single;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.common.event.EdgeEventConstants.TOPIC_CYCLE_BEFORE_PROCESS_IMAGE;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.function.BiConsumer;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.event.propertytypes.EventTopics;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableList;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jscalendar.GetOneTasks;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jscalendar.JSCalendar.OneTasks;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.common.session.Role;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.jsonapi.Call;
import io.openems.edge.common.jsonapi.ComponentJsonApi;
import io.openems.edge.common.jsonapi.EdgeGuards;
import io.openems.edge.common.jsonapi.JSCalendarApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.controller.evse.single.Types.History;
import io.openems.edge.controller.evse.single.api.OneTasksEvseApiPayload;
import io.openems.edge.controller.evse.single.statemachine.Context;
import io.openems.edge.controller.evse.single.statemachine.StateMachine;
import io.openems.edge.controller.evse.userevent.EvseUserEvent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.evse.api.chargepoint.EvseChargePoint;
import io.openems.edge.evse.api.chargepoint.Profile.ChargePointActions;
import io.openems.edge.evse.api.electricvehicle.EvseElectricVehicle;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Evse.Controller.Single", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@EventTopics({ //
		TOPIC_CYCLE_BEFORE_PROCESS_IMAGE //
})
@GenerateTargetsFromReferences({ "chargePoint", "electricVehicle" })
public class ControllerEvseSingleImpl extends AbstractOpenemsComponent
		implements Controller, ControllerEvseSingle, OpenemsComponent, EventHandler, ComponentJsonApi {

	private final Logger log = LoggerFactory.getLogger(ControllerEvseSingleImpl.class);
	private final StateMachine stateMachine = new StateMachine(EvseSingleState.UNDEFINED);
	private final History history = new History();
	private final ClusterCommands clusterCommands = new ClusterCommandsImpl();

	@Reference
	private ComponentManager componentManager;

	@Reference(target = "(&(id=${config.chargePoint_id})(enabled=true))")
	private EvseChargePoint chargePoint;

	// TODO Optional Reference
	@Reference(target = "(&(id=${config.electricVehicle_id})(enabled=true))")
	private EvseElectricVehicle electricVehicle;

	private Config config;
	private JSCalendar.Tasks<StoredUserEvent.GenericPayload> tasks;
	private ChargeSessionManager chargeSessionManager;
	private EvseUserEventManager userEventManager;
	private BiConsumer<Value<Boolean>, Value<Boolean>> onChargePointIsReadyForChargingChange = null;

	public ControllerEvseSingleImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Controller.ChannelId.values(), //
				ControllerEvseSingle.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.chargeSessionManager = new ChargeSessionManager(this.componentManager.getClock());
		this.userEventManager = new EvseUserEventManager(this.componentManager.getClock(), this.buildEventState());
		this.applyConfig(config);
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.applyConfig(config);
	}

	private synchronized void applyConfig(Config config) {
		this.config = config;
		this.tasks = JSCalendar.Tasks.fromStringOrEmpty(this.componentManager.getClock(), config.jsCalendar(),
				StoredUserEvent.GenericPayload.serializer());

		this.userEventManager.setStoredEventsByJsCalendar(this.tasks.tasks);

		if (!config.enabled()) {
			return;
		}

		// Listen on changes to 'isReadyForCharging'
		this.chargePoint.getIsReadyForChargingChannel().onChange(this::onChargePointIsReadyForChargingChange);
	}

	@Override
	@Deactivate
	protected void deactivate() {
		this.chargePoint.getIsReadyForChargingChannel()
				.removeOnChangeCallback(this.onChargePointIsReadyForChargingChange);

		if (this.userEventManager != null) {
			this.userEventManager.dispose();
		}

		super.deactivate();
	}

	private EvseUserEventManager.EvseState buildEventState() {
		if (this.chargePoint == null || this.chargePoint.getChargePointAbilities() == null) {
			return null;
		}

		return new EvseUserEventManager.EvseState(//
				this.chargePoint.getChargePointAbilities().isEvConnected(), //
				this.chargeSessionManager.getCurrentSession() //
		);
	}

	private synchronized void onChargePointIsReadyForChargingChange(Value<Boolean> before, Value<Boolean> after) {
		// TODO announce Cluster
		// this.eshEvseSingle.onChargePointIsReadyForChargingChange(before, after);

		// Set AppearsToBeFullyCharged false
		this.history.unsetAppearsToBeFullyCharged();
	}

	@Override
	public Params getParams() {
		final boolean isSessionLimitReached = this.stateMachine
				.getCurrentState() == EvseSingleState.FINISHED_ENERGY_SESSION_LIMIT;
		final var chargePointAbilities = this.chargePoint.getChargePointAbilities();
		final var activePower = this.chargePoint.getActivePower().get();

		final var sessionEnergyLimit = this.config.manualEnergySessionLimit() < 1 //
				? null // No Session Energy Limit configured
				: this.config.manualEnergySessionLimit();

		final var electricVehicleAbilities = this.electricVehicle.getElectricVehicleAbilities();
		final var combinedAbilities = CombinedAbilities.createFrom(chargePointAbilities, electricVehicleAbilities) //
				.setIsReadyForCharging(!isSessionLimitReached) //
				.build();

		return new Params(this.id(), this.config.chargePoint_id(), this.config.mode(), activePower, //
				this.chargeSessionManager.getCurrentSession(), sessionEnergyLimit, //
				this.history, this.stateMachine.getCurrentState(), this.config.phaseSwitching(), combinedAbilities,
				new Params.ExternalLimits(//
						this.getExternalMinChargePowerChannel().getNextValue().get(), //
						this.getExternalMaxChargePowerChannel().getNextValue().get(), //
						this.getExternalStaticChargePowerChannel().getNextValue().get()), //
				this.userEventManager.createSnapshot());
	}

	@Override
	public void run() throws OpenemsNamedException {
		final var externalMinChargePower = this.getExternalMinChargePowerChannel().getNextWriteValue().orElse(null);
		final var externalMaxChargePower = this.getExternalMaxChargePowerChannel().getNextWriteValue().orElse(null);
		final var externalStaticChargePower = this.getExternalStaticChargePowerChannel().getNextWriteValue()
				.orElse(null);
		setValue(this, ControllerEvseSingle.ChannelId.EXTERNAL_MIN_CHARGE_POWER, externalMinChargePower);
		setValue(this, ControllerEvseSingle.ChannelId.EXTERNAL_MAX_CHARGE_POWER, externalMaxChargePower);
		setValue(this, ControllerEvseSingle.ChannelId.EXTERNAL_STATIC_CHARGE_POWER, externalStaticChargePower);
		// Actual logic is carried out in the EVSE Cluster
	}

	@Override
	public void apply(Mode mode, ChargePointActions input) {
		// Set ACTUAL_MODE Channel. Always ZERO if there is no ActivePower
		final var activePower = this.chargePoint.getActivePower().get();
		setValue(this, ControllerEvseSingle.ChannelId.ACTUAL_MODE, //
				activePower != null && activePower == 0 //
						? Mode.ZERO //
						: mode);

		final var state = this.stateMachine.getCurrentState();
		setValue(this, ControllerEvseSingle.ChannelId.STATE_MACHINE, state);

		if (mode != Mode.SURPLUS) {
			this.history.setLastChargeStateChangeTriggeredBySurplus(null);
		}

		try {
			var context = new Context(this, this.componentManager.getClock(), mode, input, this.chargePoint,
					this.history, this.config.phaseSwitching(), this.isSessionLimitReached(), this.chargeSessionManager,
					actions -> {
						if (this.chargePoint.isReadOnly()) {
							return;
						}

						// Callback: forward actions
						this.chargePoint.apply(actions);
						this.addHistoryEntry(actions);
					}, //
					b -> setValue(this, ControllerEvseSingle.ChannelId.PHASE_SWITCH_FAILED, b));

			this.stateMachine.run(context);
			this._setRunFailed(false);

		} catch (OpenemsNamedException e) {
			this._setRunFailed(true);
			this.logError(this.log, "StateMachine failed: " + e.getMessage());
		}
	}

	void addHistoryEntry(ChargePointActions actions) {
		final var setPointInWatt = actions.abilities().applySetPoint().toPower(actions.applySetPoint().value());
		final var idealSetPoint = actions.idealSetPointInWatt() == null ? setPointInWatt
				: actions.idealSetPointInWatt();
		this.history.addEntry(Instant.now(this.componentManager.getClock()), this.chargePoint.getActivePower().get(),
				setPointInWatt, idealSetPoint, actions.abilities().isReadyForCharging());
	}

	private boolean isSessionLimitReached() {
		final var energy = this.getSessionEnergy().get();
		final var limit = this.config.manualEnergySessionLimit();

		return energy != null && limit > 0 && energy >= limit;
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled()) {
			return;
		}
		switch (event.getTopic()) {
		case TOPIC_CYCLE_BEFORE_PROCESS_IMAGE -> {
			this._setSessionEnergy(this.chargeSessionManager.getCurrentSession().getChargedWh());
			this.userEventManager.setEvseState(this.buildEventState());
		}
		}
	}

	@Override
	public String debugLog() {
		return switch (this.config.logVerbosity()) {
		case NONE -> null;
		case DEBUG_LOG -> new StringBuilder() //
				.append("Mode:")
				.append(this.channel(ControllerEvseSingle.ChannelId.ACTUAL_MODE).value().asOptionString()) //
				.append("|").append(this.stateMachine.debugLog()) //
				.toString();
		};
	}

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		JSCalendarApi.buildJsonApiRoutes(builder, StoredUserEvent.GenericPayload.serializer(), //
				() -> this.tasks, //
				new JSCalendarApi.EventManagerStoreHandler(this.userEventManager, this.componentManager, this.id(),
						"jsCalendar"),
				false);

		builder.handleRequest(new GetOneTasks<>(OneTasksEvseApiPayload.serializer()), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.GUEST));
		}, this::handleGetOneTasksRequest);
	}

	private GetOneTasks.Response<OneTasksEvseApiPayload> handleGetOneTasksRequest(
			Call<GetOneTasks.Request, GetOneTasks.Response<OneTasksEvseApiPayload>> call) throws Exception {
		final var schedule = this.userEventManager.getActiveSchedule();
		if (schedule == null) {
			return new GetOneTasks.Response<>(OneTasks.empty());
		}
		final var eventsByTimeRange = schedule.getEventsByTimeRange();

		var oneTasks = new ArrayList<JSCalendar.Tasks.OneTask<OneTasksEvseApiPayload>>(eventsByTimeRange.size());
		final var taskMapping = new HashMap<ScheduledUserEvent<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext>, JSCalendar.Task<OneTasksEvseApiPayload>>();

		for (var eventTimeRange : eventsByTimeRange) {
			final var mockedTask = taskMapping.computeIfAbsent(eventTimeRange.event(), event -> {
				final var payload = ((EvseUserEvent) event).createOneTasksEvseApiPayload();

				return new JSCalendar.Task<>(//
						event.getKey().storedEventId(), //
						null, //
						eventTimeRange.startDate().toLocalDateTime(), //
						// The end date and duration is not sent to client
						Duration.between(eventTimeRange.startDate(), eventTimeRange.endDate()), //
						ImmutableList.of(), //
						payload);
			});

			oneTasks.add(new JSCalendar.Tasks.OneTask<>(//
					mockedTask, //
					eventTimeRange.startDate(), //
					Duration.between(eventTimeRange.startDate(), eventTimeRange.endDate()), //
					eventTimeRange.endDate()));
		}

		return new GetOneTasks.Response<>(OneTasks.from(oneTasks));
	}

	@Override
	public EvseUserEventManager getUserEventManager() {
		return this.userEventManager;
	}

	@Override
	public ChargeSessionManager getChargeSessionManager() {
		return this.chargeSessionManager;
	}

	@Override
	public ClusterCommands getCommandsForCluster() {
		return this.clusterCommands;
	}

	public class ClusterCommandsImpl implements ClusterCommands {

		@Override
		public int increaseChargeSessionEnergy() {
			var chargePoint = ControllerEvseSingleImpl.this.chargePoint;
			if (chargePoint == null) {
				return 0;
			}

			return ControllerEvseSingleImpl.this.chargeSessionManager.increaseChargedWh(
					chargePoint.getIsReadyForCharging(), chargePoint.getActiveProductionEnergy().orElse(null));
		}
	}
}
