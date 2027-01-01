package io.openems.edge.battery.fenecon.home.update.j2mod;

public class FC42Response extends FcCodeResponseBase {

	public FC42Response(BatteryUpdateProtocol protocol) {
		this(protocol, STATUS_CODE_NOT_READ_YET);
	}

	public FC42Response(BatteryUpdateProtocol protocol, int statusCode) {
		super(protocol, ModbusConsts.FUNCTION_CODE_42, statusCode);
	}
}
