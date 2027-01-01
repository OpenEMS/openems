package io.openems.edge.battery.fenecon.home.update.j2mod;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

public enum BatteryUpdateProtocol {

	V1(1, false, 1), //
	V2(2, true, 0);

	public final int lengthFieldBytes;
	public final boolean fc40WithFileTypeAndBackup;
	public final int firstFrameIndex;

	private BatteryUpdateProtocol(int lengthFieldBytes, boolean fc40WithFileTypeAndBackup, int firstFrameIndex) {
		this.lengthFieldBytes = lengthFieldBytes;
		this.fc40WithFileTypeAndBackup = fc40WithFileTypeAndBackup;
		this.firstFrameIndex = firstFrameIndex;
	}

	/**
	 * Writes the data length field.
	 *
	 * @param out    the {@link DataOutput}
	 * @param length the number of data bytes following the length field
	 * @throws IOException on error
	 */
	public void writeLength(DataOutput out, int length) throws IOException {
		switch (this.lengthFieldBytes) {
		case 1 -> out.writeByte(length);
		case 2 -> out.writeShort(length);
		default -> throw new IllegalStateException("Unsupported length field size " + this.lengthFieldBytes);
		}
	}

	/**
	 * Reads the data length field.
	 *
	 * @param in the {@link DataInput}
	 * @return the number of data bytes following the length field
	 * @throws IOException on error
	 */
	public int readLength(DataInput in) throws IOException {
		return switch (this.lengthFieldBytes) {
		case 1 -> in.readUnsignedByte();
		case 2 -> in.readUnsignedShort();
		default -> throw new IllegalStateException("Unsupported length field size " + this.lengthFieldBytes);
		};
	}

	/**
	 * Reads the data length field and validates its value.
	 *
	 * @param in       the {@link DataInput}
	 * @param expected the expected length
	 * @param message  error message context
	 * @throws IOException if the length does not match
	 */
	public void readExpectedLength(DataInput in, int expected, String message) throws IOException {
		var length = this.readLength(in);
		if (length != expected) {
			throw new IOException("Expected data length %d, but got %d: %s".formatted(expected, length, message));
		}
	}

	/**
	 * Gets the value for ModbusMessage#setDataLength(): length field + payload.
	 *
	 * @param payloadLength the payload length without length field
	 * @return the data length
	 */
	public int dataLength(int payloadLength) {
		return this.lengthFieldBytes + payloadLength;
	}
}
