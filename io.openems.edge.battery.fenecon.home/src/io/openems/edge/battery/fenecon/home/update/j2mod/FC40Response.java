package io.openems.edge.battery.fenecon.home.update.j2mod;

public class FC40Response extends FcCodeResponseBase {
	public FC40Response(BatteryUpdateProtocol protocol) {
		this(protocol, STATUS_CODE_NOT_READ_YET);
	}

	public FC40Response(BatteryUpdateProtocol protocol, int statusCode) {
		super(protocol, ModbusConsts.FUNCTION_CODE_40, statusCode);
	}
}
