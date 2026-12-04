package io.openems.edge.controller.ess.balancing;

import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.controller.ess.balancing.ControllerEssBalancing.ChannelId.RUN_ENABLED;
import static org.osgi.service.component.annotations.ReferenceCardinality.MANDATORY;
import static org.osgi.service.component.annotations.ReferencePolicy.STATIC;
import static org.osgi.service.component.annotations.ReferencePolicyOption.GREEDY;

import java.util.EnumSet;
import java.util.Set;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.channel.AccessMode;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.referencetarget.GenerateTargetsFromReferences;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.modbusslave.ModbusSlave;
import io.openems.edge.common.modbusslave.ModbusSlaveNatureTable;
import io.openems.edge.common.modbusslave.ModbusSlaveTable;
import io.openems.edge.common.modbusslave.ModbusType;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.ess.api.ManagedSymmetricEss;
import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssController.EmptyOptimizationContext;
import io.openems.edge.ess.controller.api.EssControllerEnergyScheduleHandler.EmptyScheduleContext;
import io.openems.edge.ess.controller.api.EssControllerOptimizationContext;
import io.openems.edge.ess.controller.api.EssMode;
import io.openems.edge.ess.controller.api.EssRunControl;
import io.openems.edge.ess.controller.api.SetPointControllerEnergyScheduleHandler;
import io.openems.edge.meter.api.ElectricityMeter;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Controller.Symmetric.Balancing", // This name has to be kept for compatibility reasons
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@GenerateTargetsFromReferences({ "ess", "meter" })
public class ControllerEssBalancingImpl extends AbstractOpenemsComponent
		implements Controller, OpenemsComponent, ModbusSlave, ControllerEssBalancing, EssRunControl,
		EssController.WithSetPoint<EmptyOptimizationContext, EmptyScheduleContext> {

	private final Logger log = LoggerFactory.getLogger(ControllerEssBalancingImpl.class);

	@Reference(//
			policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.ess_id})(enabled=true))")
	private ManagedSymmetricEss ess;

	@Reference(//
			policy = STATIC, policyOption = GREEDY, cardinality = MANDATORY, //
			target = "(&(id=${config.meter_id})(enabled=true))")
	private ElectricityMeter meter;

	private Config config;
	private boolean isRunEnabled = true;

	public ControllerEssBalancingImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				Controller.ChannelId.values(), //
				ControllerEssBalancing.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public void run() throws OpenemsNamedException {
		setValue(this, RUN_ENABLED, this.isRunEnabled);
		if (!this.isRunEnabled) {
			return;
		}

		// Check that we are On-Grid (and warn on undefined Grid-Mode)
		if (!this.ess.isOnGridOrUndefined(m -> this.logWarn(this.log, m))) {
			return;
		}

		int targetGridSetpointValue = this.getSetGridActivePowerNextWriteValue()
				.orElse(this.config.targetGridSetpoint());

		/*
		 * Calculates required charge/discharge power
		 */
		var calculatedPower = calculateRequiredPower(//
				this.ess.getActivePower().getOrError(), //
				this.meter.getActivePower().getOrError(), //
				targetGridSetpointValue);

		/*
		 * set result
		 */
		this.ess.setActivePowerEqualsWithFilter(calculatedPower);
		this.ess.setReactivePowerEqualsWithoutFilter(0);
	}

	/**
	 * Calculates required charge/discharge power.
	 *
	 * @param essPower           the charge/discharge power of the
	 *                           {@link ManagedSymmetricEss}
	 * @param gridPower          the buy-from-grid/sell-to grid power
	 * @param targetGridSetpoint the configured targetGridSetpoint
	 * @return the required power
	 */
	protected static int calculateRequiredPower(int essPower, int gridPower, int targetGridSetpoint) {
		return gridPower + essPower - targetGridSetpoint;
	}

	@Override
	public ModbusSlaveTable getModbusSlaveTable(AccessMode accessMode) {
		return new ModbusSlaveTable(//
				OpenemsComponent.getModbusSlaveNatureTable(accessMode),
				ModbusSlaveNatureTable.of(ControllerEssBalancingImpl.class, AccessMode.WRITE_ONLY, 100) //
						.channel(0, ControllerEssBalancing.ChannelId.SET_GRID_ACTIVE_POWER, ModbusType.FLOAT32) //
						.build());
	}

	@Override
	public void enableRun() {
		this.isRunEnabled = true;
	}

	@Override
	public void disableRun() {
		this.isRunEnabled = false;
	}

	@Override
	public String getEssId() {
		return this.config.ess_id();
	}

	@Override
	public Set<EssMode> getEssModes() {
		return EnumSet.of(EssMode.BALANCING);
	}

	@Override
	public SetPointControllerEnergyScheduleHandler<EmptyOptimizationContext, EmptyScheduleContext> buildSetPointControllerEnergyScheduleHandler(
			EssControllerOptimizationContext context) {
		return EnergyScheduler.buildEssControllerEnergyScheduleHandler();
	}

	@Override
	public Integer getSetPoint(EssMode mode, EmptyOptimizationContext optimizationContext) {
		if (mode != EssMode.BALANCING) {
			return null;
		}

		final Integer gridActivePower = this.meter.getActivePower().get();
		final Integer essActivePower = this.ess.getActivePower().get();

		if (gridActivePower == null || essActivePower == null) {
			return null;
		}

		return gridActivePower + essActivePower;
	}
}
