package io.openems.edge.evcs.ocpp.server;

import static io.openems.edge.evcs.api.MeasuringEvcs.ChannelId.CURRENT_TO_EV;
import static io.openems.edge.evcs.ocpp.common.OcppInformations.CORE_METER_VALUES_CURRENT_IMPORT;
import static io.openems.edge.evcs.ocpp.common.OcppInformations.CORE_METER_VALUES_ENERGY_ACTIVE_IMPORT_REGISTER;
import static io.openems.edge.evcs.ocpp.common.OcppInformations.CORE_METER_VALUES_FREQUENCY;
import static io.openems.edge.evcs.ocpp.common.OcppInformations.CORE_METER_VALUES_POWER_ACTIVE_IMPORT;
import static io.openems.edge.evcs.ocpp.common.OcppInformations.CORE_METER_VALUES_VOLTAGE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import eu.chargetime.ocpp.model.core.AuthorizationStatus;
import eu.chargetime.ocpp.model.core.MeterValue;
import eu.chargetime.ocpp.model.core.MeterValuesRequest;
import eu.chargetime.ocpp.model.core.SampledValue;
import eu.chargetime.ocpp.model.core.StopTransactionRequest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.evcs.ocpp.common.OcppInformations;

public class CoreEventHandlerImplTest {

	private static final ZonedDateTime NOW = ZonedDateTime.parse("2026-01-01T12:00:00Z");

	private record Setup(CoreEventHandlerImpl handler, DummyOcppEvcs evcs, UUID session) {
	}

	private static Setup setup(Set<OcppInformations> supportedMeasurements) {
		// Not activated via ComponentTest, because activate() would open the OCPP
		// server socket
		var server = new EvcsOcppServer();
		server.componentManager = new DummyComponentManager();
		server.config = MyConfig.create() //
				.setId("ocppServer0") //
				.build();
		var evcs = new DummyOcppEvcs("cp0", supportedMeasurements);
		var session = UUID.randomUUID();
		server.activeEvcsSessions.put(session, List.of(evcs));
		return new Setup(new CoreEventHandlerImpl(server), evcs, session);
	}

	private static SampledValue sampledValue(String value, String measurand, String unit) {
		var sampledValue = new SampledValue(value);
		sampledValue.setMeasurand(measurand);
		if (unit != null) {
			sampledValue.setUnit(unit);
		}
		return sampledValue;
	}

	private static MeterValuesRequest meterValues(ZonedDateTime timestamp, SampledValue... sampledValues) {
		var request = new MeterValuesRequest(1);
		request.setMeterValue(new MeterValue[] { new MeterValue(timestamp, sampledValues) });
		return request;
	}

	@Test
	public void testVoltageIsSetInMillivolt() {
		var sut = setup(Set.of(CORE_METER_VALUES_VOLTAGE));

		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW, //
				sampledValue("230.4", "Voltage", "V")));

		assertEquals(230400, sut.evcs.getVoltageChannel().getNextValue().get());
	}

	@Test
	public void testFrequencyIsSetInMillihertz() {
		var sut = setup(Set.of(CORE_METER_VALUES_FREQUENCY));

		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW, //
				sampledValue("50.02", "Frequency", null)));

		assertEquals(50020, sut.evcs.getFrequencyChannel().getNextValue().get());
	}

	@Test
	public void testSampledValuesWithoutUnit() {
		var sut = setup(Set.of(CORE_METER_VALUES_CURRENT_IMPORT, CORE_METER_VALUES_POWER_ACTIVE_IMPORT));

		// OCPP 1.6: "unit" is optional
		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW, //
				sampledValue("16", "Current.Import", null), //
				sampledValue("11000", "Power.Active.Import", null)));

		assertEquals(16000, sut.evcs.channel(CURRENT_TO_EV).getNextValue().get());
		assertEquals(11000, sut.evcs.getActivePowerChannel().getNextValue().get());
	}

	@Test
	public void testActivePowerIsCalculatedFromEnergy() {
		var sut = setup(Set.of(CORE_METER_VALUES_ENERGY_ACTIVE_IMPORT_REGISTER));

		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW, //
				sampledValue("10000", "Energy.Active.Import.Register", "Wh")));
		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW.plusSeconds(60), //
				sampledValue("10100", "Energy.Active.Import.Register", "Wh")));

		// 100 Wh in 60 seconds
		assertEquals(6000, sut.evcs.getActivePowerChannel().getNextValue().get());

		// Same timestamp again: no division by zero
		sut.handler.handleMeterValuesRequest(sut.session, meterValues(NOW.plusSeconds(60), //
				sampledValue("10100", "Energy.Active.Import.Register", "Wh")));

		assertEquals(6000, sut.evcs.getActivePowerChannel().getNextValue().get());
	}

	@Test
	public void testStopTransactionForUnknownSession() {
		var sut = setup(Set.of());

		var response = assertDoesNotThrow(() -> sut.handler.handleStopTransactionRequest(UUID.randomUUID(),
				new StopTransactionRequest(10000, NOW, 1)));

		assertEquals(AuthorizationStatus.Accepted, response.getIdTagInfo().getStatus());
	}

}
