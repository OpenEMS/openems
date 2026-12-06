package io.openems.edge.evcs.ocpp.server;

import java.util.List;
import java.util.Set;

import eu.chargetime.ocpp.model.Request;
import io.openems.common.types.MeterType;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.evcs.api.Evcs;
import io.openems.edge.evcs.api.EvcsPower;
import io.openems.edge.evcs.api.ManagedEvcs;
import io.openems.edge.evcs.api.MeasuringEvcs;
import io.openems.edge.evcs.ocpp.common.AbstractManagedOcppEvcsComponent;
import io.openems.edge.evcs.ocpp.common.OcppInformations;
import io.openems.edge.evcs.ocpp.common.OcppProfileType;
import io.openems.edge.evcs.ocpp.common.OcppStandardRequests;
import io.openems.edge.meter.api.ElectricityMeter;
import io.openems.edge.meter.api.PhaseRotation;
import io.openems.edge.timedata.api.Timedata;

public class DummyOcppEvcs extends AbstractManagedOcppEvcsComponent {

	private final String ocppId;
	private final Set<OcppInformations> supportedMeasurements;

	public DummyOcppEvcs(String ocppId, Set<OcppInformations> supportedMeasurements) {
		super(new OcppProfileType[] { OcppProfileType.CORE }, //
				OpenemsComponent.ChannelId.values(), //
				ElectricityMeter.ChannelId.values(), //
				Evcs.ChannelId.values(), //
				ManagedEvcs.ChannelId.values(), //
				MeasuringEvcs.ChannelId.values());
		this.ocppId = ocppId;
		this.supportedMeasurements = supportedMeasurements;
		super.activate(null, "evcs0", "", true);
	}

	@Override
	public Set<OcppInformations> getSupportedMeasurements() {
		return this.supportedMeasurements;
	}

	@Override
	public String getConfiguredOcppId() {
		return this.ocppId;
	}

	@Override
	public Integer getConfiguredConnectorId() {
		return 1;
	}

	@Override
	public MeterType getMeterType() {
		return MeterType.MANAGED_CONSUMPTION_METERED;
	}

	@Override
	public PhaseRotation getPhaseRotation() {
		return PhaseRotation.L1_L2_L3;
	}

	@Override
	public OcppStandardRequests getStandardRequests() {
		return null;
	}

	@Override
	public List<Request> getRequiredRequestsAfterConnection() {
		return List.of();
	}

	@Override
	public List<Request> getRequiredRequestsDuringConnection() {
		return List.of();
	}

	@Override
	public EvcsPower getEvcsPower() {
		return null;
	}

	@Override
	public boolean returnsSessionEnergy() {
		return false;
	}

	@Override
	public boolean getConfiguredDebugMode() {
		return false;
	}

	@Override
	public int getConfiguredMinimumHardwarePower() {
		return 4140;
	}

	@Override
	public int getConfiguredMaximumHardwarePower() {
		return 22080;
	}

	@Override
	public int getMinimumTimeTillChargingLimitTaken() {
		return 30;
	}

	@Override
	public Timedata getTimedata() {
		return null;
	}

}
