package io.openems.common.types;

/**
 * A range of indexes. Both bounds are inclusive, i.e. the range contains all
 * indexes from {@code from} to {@code to}, including both endpoints.
 *
 * @param from the first index of the range (inclusive)
 * @param to   the last index of the range (inclusive)
 */
public record IndexRange(int from, int to) {

	/**
	 * Creates a new {@link IndexRange} by incrementing the current range by a
	 * specified amount. The new range will have its starting index increased by
	 * {@code howMuch}, and the ending index will be adjusted to ensure it is not
	 * less than the new starting index.
	 *
	 * @param howMuch the amount to increment
	 * @return a new {@link IndexRange} with the updated range
	 */
	public IndexRange increment(int howMuch) {
		int newFrom = this.from + howMuch;
		int newTo = Math.max(newFrom, this.to);

		return new IndexRange(newFrom, newTo);
	}

}
