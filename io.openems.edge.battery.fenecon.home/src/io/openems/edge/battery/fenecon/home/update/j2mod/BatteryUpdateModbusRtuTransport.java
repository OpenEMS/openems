package io.openems.edge.battery.fenecon.home.update.j2mod;

import java.io.IOException;

import com.ghgande.j2mod.modbus.io.BytesOutputStream;
import com.ghgande.j2mod.modbus.io.ModbusRTUTransport;
import com.ghgande.j2mod.modbus.msg.ModbusRequest;
import com.ghgande.j2mod.modbus.msg.ModbusResponse;

public class BatteryUpdateModbusRtuTransport extends ModbusRTUTransport {

	private final BatteryUpdateProtocol protocol;

	public BatteryUpdateModbusRtuTransport(BatteryUpdateProtocol protocol) {
		this.protocol = protocol;
	}

	public BatteryUpdateProtocol getProtocol() {
		return this.protocol;
	}

	@Override
	protected ModbusRequest createModbusRequest(int functionCode) {
		return switch (functionCode) {
		case ModbusConsts.FUNCTION_CODE_40 -> new FC40Request(this.protocol);
		case ModbusConsts.FUNCTION_CODE_41 -> new FC41Request(this.protocol);
		case ModbusConsts.FUNCTION_CODE_42 -> new FC42Request(this.protocol);
		case ModbusConsts.FUNCTION_CODE_43 -> new FC43Request(this.protocol);
		case ModbusConsts.FUNCTION_CODE_44 -> new FC44Request(this.protocol);
		default -> super.createModbusRequest(functionCode);
		};
	}

	@Override
	protected ModbusResponse createModbusResponse(int functionCode) {
		return switch (functionCode) {
		case ModbusConsts.FUNCTION_CODE_40 -> new FC40Response(this.protocol);
		case ModbusConsts.FUNCTION_CODE_41 -> new FC41Response(this.protocol);
		case ModbusConsts.FUNCTION_CODE_42 -> new FC42Response(this.protocol);
		case ModbusConsts.FUNCTION_CODE_43 -> new FC43Response(this.protocol);
		case ModbusConsts.FUNCTION_CODE_44 -> new FC44Response(this.protocol);
		default -> super.createModbusResponse(functionCode);
		};
	}

	@Override
	protected void getRequest(int function, BytesOutputStream out) throws IOException {
		if (isUpdateFunctionCode(function)) {
			this.readLengthPrefixedData(out);
			return;
		}
		super.getRequest(function, out);
	}

	@Override
	protected void getResponse(int function, BytesOutputStream out) throws IOException {
		if (isUpdateFunctionCode(function)) {
			this.readLengthPrefixedData(out);
			return;
		}
		super.getResponse(function, out);
	}

	@Override
	protected int readUid() throws IOException {
		var uid = readByte();
		if (uid == 0) {
			// Somehow the battery sends 0x00 byte at the beginning of F42 responses - we
			// need to skip that byte
			uid = readByte();
		}

		return uid;
	}

	private void readLengthPrefixedData(BytesOutputStream out) throws IOException {
		int length = 0;
		for (int i = 0; i < this.protocol.lengthFieldBytes; i++) {
			int b = this.readByte();
			out.writeByte(b);
			length = (length << 8) | b;
		}
		this.readRequestData(length, out);
	}

	private static boolean isUpdateFunctionCode(int function) {
		return switch (function) {
		case ModbusConsts.FUNCTION_CODE_40, //
				ModbusConsts.FUNCTION_CODE_41, //
				ModbusConsts.FUNCTION_CODE_42, //
				ModbusConsts.FUNCTION_CODE_43, //
				ModbusConsts.FUNCTION_CODE_44 //
			-> true;
		default -> false;
		};
	}
}
