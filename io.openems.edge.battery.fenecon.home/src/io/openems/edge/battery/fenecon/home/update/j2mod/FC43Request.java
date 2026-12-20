package io.openems.edge.battery.fenecon.home.update.j2mod;

import static io.openems.edge.battery.fenecon.home.update.j2mod.Utils.updateResponseWithHeader;

import com.ghgande.j2mod.modbus.msg.ModbusResponse;

public class FC43Request extends EmptyRequest {
	public FC43Request(BatteryUpdateProtocol protocol) {
		super(protocol, ModbusConsts.FUNCTION_CODE_43);
	}

	@Override
	public ModbusResponse getResponse() {
		return updateResponseWithHeader(this, new FC43Response(this.protocol));
	}
}
