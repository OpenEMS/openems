package io.openems.edge.battery.fenecon.home.update.j2mod;

import static io.openems.edge.battery.fenecon.home.update.j2mod.Utils.updateResponseWithHeader;

import com.ghgande.j2mod.modbus.msg.ModbusResponse;

public class FC41Request extends EmptyRequest {
	public FC41Request(BatteryUpdateProtocol protocol) {
		super(protocol, ModbusConsts.FUNCTION_CODE_41);
	}

	@Override
	public ModbusResponse getResponse() {
		return updateResponseWithHeader(this, new FC41Response(this.protocol));
	}
}
