package io.openems.common.types;

import java.util.Arrays;

public class IntArrayBuilder {
	private final int[] buffer;
	private int index;

	public IntArrayBuilder(int maxCapacity) {
		this.buffer = new int[maxCapacity];
	}

	/**
	 * Appends a value to this builder.
	 *
	 * @param value the value to append
	 * @throws IllegalStateException if the builder has reached its maximum capacity
	 */
	public void add(int value) {
		this.ensureNotFull();
		this.buffer[this.index++] = value;
	}

	/**
	 * Removes all values from this builder so its capacity can be reused.
	 */
	public void clear() {
		this.index = 0;
	}

	/**
	 * Returns true if this builder has no values.
	 * 
	 * @return true if this builder has no values, false otherwise
	 */
	public boolean isEmpty() {
		return this.index == 0;
	}

	/**
	 * Returns the number of values added to this builder.
	 *
	 * @return the number of values added
	 */
	public int size() {
		return this.index;
	}

	/**
	 * Returns a new array containing the added values in insertion order.
	 *
	 * @return a copy of the added values
	 */
	public int[] toArray() {
		return Arrays.copyOf(this.buffer, this.index);
	}

	private void ensureNotFull() {
		if (this.index >= this.buffer.length) {
			throw new IllegalStateException("IntArrayBuilder is full. Max capacity: " + this.buffer.length);
		}
	}
}
