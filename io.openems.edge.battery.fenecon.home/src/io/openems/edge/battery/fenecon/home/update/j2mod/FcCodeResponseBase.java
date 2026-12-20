package io.openems.edge.battery.fenecon.home.update.j2mod;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

abstract class FcCodeResponseBase extends CustomResponse {
	private int statusCode;

	public static final int STATUS_CODE_NOT_READ_YET = -1;

	protected FcCodeResponseBase(BatteryUpdateProtocol protocol, int functionCode, int statusCode) {
		super(protocol);
		setFunctionCode(functionCode);
		setDataLength(protocol.dataLength(1));

		this.statusCode = statusCode;
	}

	public boolean isDuplicate() {
		return this.getStatusCode() == ResponseStatusCode.DUPLICATE_FILE_PACKAGE.getStatusCode();
	}

	public int getStatusCode() {
		return this.statusCode;
	}

	public String getStatusCodeName() {
		return ResponseStatusCode.byStatusCode(this.statusCode) //
				.map(ResponseStatusCode::name) //
				.orElse(String.valueOf(this.statusCode));
	}

	public boolean isOK() {
		return this.getStatusCode() == ResponseStatusCode.OK.getStatusCode();
	}

	@Override
	public void writeData(DataOutput output) throws IOException {
		this.protocol.writeLength(output, 1);
		output.writeByte(this.statusCode);
	}

	@Override
	public void readData(DataInput input) throws IOException {
		this.protocol.readExpectedLength(input, 1, "Invalid data length value");
		this.statusCode = input.readUnsignedByte();
	}

	@Override
	public String toString() {
		return this.getClass().getSimpleName() + "{StatusCode=%s}".formatted(this.getStatusCodeName());
	}
}
