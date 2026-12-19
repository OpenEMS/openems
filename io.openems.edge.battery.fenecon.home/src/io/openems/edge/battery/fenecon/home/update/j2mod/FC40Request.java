package io.openems.edge.battery.fenecon.home.update.j2mod;

import static io.openems.edge.battery.fenecon.home.update.j2mod.Utils.updateResponseWithHeader;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

import com.ghgande.j2mod.modbus.msg.ModbusResponse;

public class FC40Request extends CustomRequest {
	public static final int EXTERNAL_REMOTE_UPGRADE_FILE_TYPE = 0x00;
	public static final int EXTERNAL_REMOTE_UPGRADE_BACKUP = 0x00;

	private long fileSize;
	private int fileType = EXTERNAL_REMOTE_UPGRADE_FILE_TYPE;
	private int backup = EXTERNAL_REMOTE_UPGRADE_BACKUP;

	public FC40Request(BatteryUpdateProtocol protocol) {
		this(protocol, 0);
	}

	public FC40Request(BatteryUpdateProtocol protocol, long fileSize) {
		super(protocol);

		setFunctionCode(ModbusConsts.FUNCTION_CODE_40);
		setDataLength(protocol.dataLength(this.payloadLength()));

		this.fileSize = fileSize;
	}

	public long getFileSize() {
		return this.fileSize;
	}

	public int getFileType() {
		return this.fileType;
	}

	public int getBackup() {
		return this.backup;
	}

	private int payloadLength() {
		return this.protocol.fc40WithFileTypeAndBackup ? 6 : 4;
	}

	@Override
	public ModbusResponse getResponse() {
		return updateResponseWithHeader(this, new FC40Response(this.protocol));
	}

	@Override
	public void writeData(DataOutput dout) throws IOException {
		this.protocol.writeLength(dout, this.payloadLength());
		dout.write(Utils.uintTo4Bytes(this.fileSize));
		if (this.protocol.fc40WithFileTypeAndBackup) {
			dout.writeByte(this.fileType);
			dout.writeByte(this.backup);
		}
	}

	@Override
	public void readData(DataInput din) throws IOException {
		this.protocol.readExpectedLength(din, this.payloadLength(), "Invalid data length value");
		byte[] data = new byte[4];
		din.readFully(data);
		this.fileSize = Utils.bytes4ToUint(data);
		if (this.protocol.fc40WithFileTypeAndBackup) {
			this.fileType = din.readUnsignedByte();
			this.backup = din.readUnsignedByte();
		}
	}

	@Override
	public String toString() {
		return "FC40Request{fileSize=%d}".formatted(this.fileSize);
	}
}
