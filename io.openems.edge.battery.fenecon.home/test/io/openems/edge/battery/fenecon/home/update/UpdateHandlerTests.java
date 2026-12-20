package io.openems.edge.battery.fenecon.home.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;

import com.ghgande.j2mod.modbus.ModbusException;
import com.ghgande.j2mod.modbus.io.ModbusSerialTransaction;
import com.ghgande.j2mod.modbus.io.ModbusTransaction;
import com.ghgande.j2mod.modbus.msg.ModbusRequest;
import com.ghgande.j2mod.modbus.msg.ModbusResponse;
import com.ghgande.j2mod.modbus.net.AbstractSerialConnection;
import com.ghgande.j2mod.modbus.util.SerialParameters;
import com.google.common.hash.HashCode;

import io.openems.common.session.Role;
import io.openems.edge.battery.fenecon.home.BatteryFeneconHomeHardwareType;
import io.openems.edge.battery.fenecon.home.TwoPartVersion;
import io.openems.edge.battery.fenecon.home.update.j2mod.BatteryUpdateModbusRtuTransport;
import io.openems.edge.battery.fenecon.home.update.j2mod.BatteryUpdateProtocol;
import io.openems.edge.bridge.modbus.test.ModbusSlaveMock;
import io.openems.edge.bridge.modbus.test.SerialConnectionMock;
import io.openems.edge.common.update.ProgressPublisher;

public class UpdateHandlerTests {
	static final int BATTERY_UNIT_ID = 1;
	static final BatteryFeneconHomeHardwareType BATTERY_TYPE = BatteryFeneconHomeHardwareType.BATTERY_52;

	@Test
	public void testHardwareTypeProtocol() {
		assertEquals(BatteryUpdateProtocol.V1, BatteryFeneconHomeHardwareType.BATTERY_52.updateProtocol);
		assertEquals(BatteryUpdateProtocol.V2, BatteryFeneconHomeHardwareType.BATTERY_71.updateProtocol);
	}

	@ParameterizedTest
	@EnumSource(BatteryUpdateProtocol.class)
	public void testUpdate(BatteryUpdateProtocol protocol) throws Exception {
		this.runUpdate(protocol, -1);
	}

	@Test
	public void testUpdateWithDuplicateFrameV2() throws Exception {
		this.runUpdate(BatteryUpdateProtocol.V2, 3);
	}

	private void runUpdate(BatteryUpdateProtocol protocol, int duplicateFrameIndex) throws Exception {
		var serialParams = new SerialParameters();
		serialParams.setPortName("DUMMY-%s-%d".formatted(protocol, duplicateFrameIndex));
		serialParams.setBaudRate(Integer.MAX_VALUE);

		var ports = SerialConnectionMock.create(serialParams);
		var transport = new BatteryUpdateModbusRtuTransport(protocol);
		var clientConn = ports.createClientConnection();
		ModbusSlaveMock.register(clientConn, serialParams, BATTERY_UNIT_ID,
				() -> new BatterySerialListenerMock(clientConn, protocol, duplicateFrameIndex), transport);

		try (final var serialPortHandler = new SerialPortHandlerMock(ports.getServer(), protocol); //
				final var updateHandler = new UpdateHandler(serialPortHandler)) {
			var updateFileContent = this.getMockUpdateFileContent();
			var progress = new ProgressPublisher();

			var updateParamsProvider = new MockUpdateParamsProvider();
			var updateParams = updateParamsProvider.getParams(BATTERY_TYPE);

			var updateable = new BatteryFeneconHomeUpdateable(null, "battery", BATTERY_UNIT_ID, updateParamsProvider,
					new MockBatteryData(), LoggerFactory.getLogger(BatteryFeneconHomeUpdateable.class)) {
			};

			assertEquals(BatterySerialListenerMock.INITIAL_FIRMWARE_VERSION, updateHandler.readFirmwareVersion());
			updateable.updateBattery(updateHandler, updateFileContent, updateParams, progress);
			assertEquals(BatterySerialListenerMock.AFTER_UPDATE_FIRMWARE_VERSION, updateHandler.readFirmwareVersion());
		} finally {
			// Normally we need to stop, but j2mod is buggy currently.
			// ModbusSlave::closeListener is throwing UnsupportedOperationException because
			// it's using listenerThread.stop() - stopping threads is not supported anymore

			// batterySlave.close();
		}
	}

	private byte[] getMockUpdateFileContent() throws IOException {
		try (var stream = this.getClass().getResourceAsStream("atl.bin")) {
			assertNotNull(stream, "Can't find atl.bin test file");
			return stream.readAllBytes();
		}
	}

	private static class SerialPortHandlerMock extends SerialPortHandler {
		public SerialPortHandlerMock(AbstractSerialConnection connection, BatteryUpdateProtocol protocol)
				throws Exception {
			super(connection, UpdateHandlerTests.BATTERY_UNIT_ID, protocol,
					LoggerFactory.getLogger(SerialPortHandlerMock.class));
		}

		@Override
		public BatteryUpdateModbusRtuTransport createTransport() throws IOException {
			var transport = super.createTransport();
			((SerialConnectionMock) this.connection).setModbusTransport(transport);

			return transport;
		}

		@Override
		protected ModbusTransaction createTransaction() {
			var transaction = super.createTransaction();
			// Set delay to 1 to not wait unnecessary in unit tests
			((ModbusSerialTransaction) transaction).setTransDelayMS(1);

			return transaction;
		}

		@Override
		public ModbusResponse sendRequestAndWaitAndGetResponse(ModbusRequest request, final long waitMillis)
				throws ModbusException {
			// Only wait a maximum of 10 milliseconds in unit tests to not extend test
			// times.
			return super.sendRequestAndWaitAndGetResponse(request, Math.min(waitMillis, 10L));
		}
	}

	private static class MockUpdateParamsProvider implements BatteryFeneconHomeUpdateParams {

		@Override
		public UpdateInfo getMetaInfo() {
			return new UpdateInfo("Fenecon Home Battery", Role.ADMIN);
		}

		@Override
		public String getArmDownloadLocation(UpdateParams updateParams) {
			return "";
		}

		@Override
		public UpdateParams getParams(BatteryFeneconHomeHardwareType hardwareType) {
			return new UpdateParams("MOCK", BatterySerialListenerMock.AFTER_UPDATE_FIRMWARE_VERSION,
					HashCode.fromString("a26f6b58e98d68be1fff5eb74ae1118590b086cb12f5ec9250c4d5e672dfb993"));
		}
	}

	private static class MockBatteryData implements BatteryData {

		@Override
		public TwoPartVersion getVersion() {
			return TwoPartVersion.fromString(BatterySerialListenerMock.INITIAL_FIRMWARE_VERSION.toString());
		}

		@Override
		public BatteryFeneconHomeHardwareType getBatteryType() {
			return BATTERY_TYPE;
		}

		@Override
		public boolean isBatteryRunning() {
			return true;
		}

		@Override
		public boolean isBatteryTypeUnknown() {
			return false;
		}
	}
}
