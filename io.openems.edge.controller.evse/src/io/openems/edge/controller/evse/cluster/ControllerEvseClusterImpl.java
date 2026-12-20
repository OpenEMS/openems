package io.openems.edge.controller.evse.cluster;

import static io.openems.edge.controller.evse.scheduler.EvseEnergyScheduler.buildEnergyScheduleHandler;
import static io.openems.edge.energy.api.handler.RescheduleMode.OPTIMIZE_CURRENT_PERIOD;
import static org.osgi.service.component.annotations.ReferenceCardinality.MULTIPLE;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.jsonapi.ComponentJsonApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.common.userevent.schedule.Schedule;
import io.openems.edge.common.userevent.schedule.ScheduleEditor;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.controller.evse.cluster.jsonrpc.GetSchedule;
import io.openems.edge.controller.evse.cluster.powerdistribute.EvsePowerDistributionManager;
import io.openems.edge.controller.evse.cluster.powerdistribute.RunParams;
import io.openems.edge.controller.evse.cluster.powerdistribute.ramp.LimitIncreaseByPercentageRamp;
import io.openems.edge.controller.evse.cluster.powerdistribute.ramp.PowerDistributionRamp;
import io.openems.edge.controller.evse.scheduler.EvseEnergyScheduler;
import io.openems.edge.controller.evse.scheduler.EvseEnergyScheduler.ClusterScheduleContext;
import io.openems.edge.controller.evse.scheduler.EvseEnergyScheduler.OptimizationContext;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.userevent.EvseUserEvent;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;
import io.openems.edge.energy.api.EnergySchedulable;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes.JointMode;
import io.openems.edge.energy.api.handler.DifferentModes.Period;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.handler.EshWithDifferentModes;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = ControllerEvseClusterImpl.COMPONENT_NAME, //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@GenerateTargetsFromReferences("ctrls")
public class ControllerEvseClusterImpl extends AbstractOpenemsComponent
		implements OpenemsComponent, ControllerEvseCluster, Controller, ComponentJsonApi, EnergySchedulable {

	public static final String COMPONENT_NAME = "Evse.Controller.Cluster";

	@Reference
	private ComponentManager componentManager;

	@Reference
	private Sum sum;

	private Config config;
	private EshWithDifferentModes<JointMode<Mode>, OptimizationContext, ClusterScheduleContext> energyScheduleHandler;
	private PowerDistributionRamp powerDistributionRamp;

	private final Consumer<Schedule<EvseUserEvent>> onSingleScheduleUpdate = _ -> {
		Optional.ofNullable(this.energyScheduleHandler).ifPresent(esh -> esh
				.triggerReschedule("ControllerEvseClusterImpl::onSingleScheduleUpdate()", OPTIMIZE_CURRENT_PERIOD));
	};

	// TODO sort by configuration
	private List<ControllerEvseSingle> ctrls = new CopyOnWriteArrayList<>();

	@Reference(name = "ctrls", cardinality = MULTIPLE, policy = DYNAMIC, policyOption = GREEDY, //
			target = "(&(id=${config.ctrl_ids})(enabled=true))")
	private void bindController(ControllerEvseSingle ctrl) {
		this.ctrls.add(ctrl);
		ctrl.getUserEventManager().getOnUpdatedSchedule().subscribe(this.onSingleScheduleUpdate);
		Optional.ofNullable(this.energyScheduleHandler).ifPresent(
				esh -> esh.triggerReschedule("ControllerEvseClusterImpl::bindController()", OPTIMIZE_CURRENT_PERIOD));
	}

	@SuppressWarnings("unused")
	private void unbindController(ControllerEvseSingle ctrl) {
		this.ctrls.remove(ctrl);
		ctrl.getUserEventManager().getOnUpdatedSchedule().unsubscribe(this.onSingleScheduleUpdate);
		Optional.ofNullable(this.energyScheduleHandler).ifPresent(
				esh -> esh.triggerReschedule("ControllerEvseClusterImpl::unbindController()", OPTIMIZE_CURRENT_PERIOD));
	}

	@SuppressWarnings("unused")
	private void updatedController(ControllerEvseSingle ctrl) {
		this.energyScheduleHandler.triggerReschedule("ControllerEvseClusterImpl::modifiedController()",
				OPTIMIZE_CURRENT_PERIOD);
	}

	public ControllerEvseClusterImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				ControllerEvseCluster.ChannelId.values(), //
				Controller.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.powerDistributionRamp = new LimitIncreaseByPercentageRamp(
				EvsePowerDistributionManager.MAX_PERCENTAGE_CHANGE_PER_SECOND, this.componentManager.getClock());

		this.energyScheduleHandler = buildEnergyScheduleHandler(this, //
				() -> ControllerEvseClusterImpl.this.componentManager.getClock(), //
				() -> new EvseEnergyScheduler.ClusterEshConfig(//
						this.config.distributionStrategy(), //
						this.config.logVerbosity(), //
						this.config.surplusEssHasPriority(), //
						this.config.enabled() //
								? this.ctrls.stream() //
										.collect(ImmutableMap.toImmutableMap(//
												OpenemsComponent::id, //
												ControllerEvseSingle::getParams)) //
								: ImmutableMap.of()));
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public void run() {
		final var eshPeriod = this.energyScheduleHandler.getCurrentPeriod();
		final var eshMode = Optional.ofNullable(eshPeriod) //
				.map(Period::mode) //
				.orElse(null);

		var params = ImmutableList.<RunParams>builder();
		for (var ctrl : this.ctrls) {
			var p = ctrl.getParams();
			if (p != null) {
				var chargedWhSinceLastCycle = ctrl.getCommandsForCluster().increaseChargeSessionEnergy();
				var activeEvent = p.userEvents().getActiveEvent();

				params.add(this.runEvent(p, eshMode, activeEvent));

				if (activeEvent != null) {
					activeEvent.trackChargedEnergy(chargedWhSinceLastCycle,
							this.getEventScheduleEditor(activeEvent, p));
				}
			}
		}

		var distributionManager = new EvsePowerDistributionManager(params.build(), this.config.distributionStrategy(),
				this.powerDistributionRamp, this.config.logVerbosity(),
				new EvsePowerDistributionManager.SumExcessPowerSupplier(this.sum, this.config.surplusEssHasPriority()),
				this.componentManager.getClock());
		distributionManager.runAndApply(this.ctrls);
	}

	private RunParams runEvent(Params params, JointMode<Mode> eshModes, EvseUserEvent activeEvent) {
		if (activeEvent == null) {
			return new RunParams(params, params.mode(), RunParams.Options.empty());
		}

		final var eshMode = eshModes != null ? eshModes.getMode(params.ctrlSingleId()) : null;
		var context = new EvseUserEventManager.RunContext(//
				eshMode, //
				params.mode(), //
				params.createApplySetPointForAllPhases(), //
				params.combinedAbilities().chargePointAbilities().isEvConnected() //
		);
		if (activeEvent.isExecutionPossible(context)) {
			activeEvent.run(context, this.getEventScheduleEditor(activeEvent, params));
		}

		final var targetMode = context.getModeToApply() != null //
				? context.getModeToApply()
				: params.mode();
		return new RunParams(params, targetMode, RunParams.Options.empty());
	}

	private ScheduleEditor getEventScheduleEditor(EvseUserEvent userEvent, Params params) {
		return new ScheduleEditor() {
			@Override
			public void markEventAsCompleted() {
				params.userEvents().completeEvent(userEvent);
				params.chargeSession().markUserEventAsCompleted(userEvent.getKey());
			}
		};
	}

	@Override
	public EnergyScheduleHandler getEnergyScheduleHandler() {
		return this.energyScheduleHandler;
	}

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		builder.handleRequest(new GetSchedule(), call -> {
			return GetSchedule.Response.create(call.getRequest(), this.energyScheduleHandler);
		});
	}
}
