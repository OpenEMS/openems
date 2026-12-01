package io.openems.common.types;

/**
 * A range of indexes. Both bounds are inclusive, i.e. the range contains all
 * indexes from {@code from} to {@code to}, including both endpoints.
 *
 * @param from the first index of the range (inclusive)
 * @param to   the last index of the range (inclusive)
 */
public record IndexRange(int from, int to) {
}
