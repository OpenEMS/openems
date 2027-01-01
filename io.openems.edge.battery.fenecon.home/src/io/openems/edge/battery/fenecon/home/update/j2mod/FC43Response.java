package io.openems.edge.battery.fenecon.home.update.j2mod;

public class FC43Response extends FcCodeResponseBase {
	public FC43Response(BatteryUpdateProtocol protocol) {
		this(protocol, STATUS_CODE_NOT_READ_YET);
	}

	public FC43Response(BatteryUpdateProtocol protocol, int statusCode) {
		super(protocol, ModbusConsts.FUNCTION_CODE_43, statusCode);
	}
}
