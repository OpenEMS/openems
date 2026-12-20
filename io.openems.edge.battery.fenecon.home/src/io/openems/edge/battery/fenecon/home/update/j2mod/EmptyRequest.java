package io.openems.edge.battery.fenecon.home.update.j2mod;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

public abstract class EmptyRequest extends CustomRequest {

	protected EmptyRequest(BatteryUpdateProtocol protocol, int functionCode) {
		super(protocol);
		setFunctionCode(functionCode);
		setDataLength(protocol.dataLength(0));
	}

	@Override
	public void writeData(DataOutput dout) throws IOException {
		this.protocol.writeLength(dout, 0);
	}

	@Override
	public void readData(DataInput din) throws IOException {
		this.protocol.readExpectedLength(din, 0, "Length field that should be zero");
	}
}
