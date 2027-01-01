package io.openems.edge.battery.fenecon.home.update.j2mod;

public class FC41Response extends FcCodeResponseBase {
	public FC41Response(BatteryUpdateProtocol protocol) {
		this(protocol, STATUS_CODE_NOT_READ_YET);
	}

	public FC41Response(BatteryUpdateProtocol protocol, int statusCode) {
		super(protocol, ModbusConsts.FUNCTION_CODE_41, statusCode);
	}
}
