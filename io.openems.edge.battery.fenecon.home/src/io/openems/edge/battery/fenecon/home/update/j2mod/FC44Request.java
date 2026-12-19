package io.openems.edge.battery.fenecon.home.update.j2mod;

import static io.openems.edge.battery.fenecon.home.update.j2mod.Utils.updateResponseWithHeader;

import com.ghgande.j2mod.modbus.msg.ModbusResponse;

public class FC44Request extends EmptyRequest {
	public FC44Request(BatteryUpdateProtocol protocol) {
		super(protocol, ModbusConsts.FUNCTION_CODE_44);
	}

	@Override
	public ModbusResponse getResponse() {
		return updateResponseWithHeader(this, new FC44Response(this.protocol));
	}
}
