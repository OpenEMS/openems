package io.openems.common.types;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IntArrayBuilderTest {

	@Test
	void testInitiallyEmpty() {
		var builder = new IntArrayBuilder(3);

		assertTrue(builder.isEmpty());
		assertEquals(0, builder.size());
		assertArrayEquals(new int[0], builder.toArray());
	}

	@Test
	void testAddPreservesInsertionOrder() {
		var builder = new IntArrayBuilder(4);
		builder.add(5);
		builder.add(-2);
		builder.add(0);

		assertFalse(builder.isEmpty());
		assertEquals(3, builder.size());
		assertArrayEquals(new int[] { 5, -2, 0 }, builder.toArray());
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 3 })
	void testAddBeyondCapacity(int capacity) {
		var builder = new IntArrayBuilder(capacity);
		var expected = new int[capacity];
		for (var i = 0; i < capacity; i++) {
			builder.add(i);
			expected[i] = i;
		}

		assertThrows(IllegalStateException.class, () -> builder.add(42));
		assertEquals(capacity, builder.size());
		assertArrayEquals(expected, builder.toArray());
	}

	@Test
	void testClearAllowsReusingFullCapacity() {
		var builder = new IntArrayBuilder(2);
		builder.add(1);
		builder.add(2);

		builder.clear();

		assertTrue(builder.isEmpty());
		assertEquals(0, builder.size());
		assertArrayEquals(new int[0], builder.toArray());

		builder.add(3);
		builder.add(4);

		assertFalse(builder.isEmpty());
		assertEquals(2, builder.size());
		assertArrayEquals(new int[] { 3, 4 }, builder.toArray());
	}

	@Test
	void testToArrayReturnsIndependentCopies() {
		var builder = new IntArrayBuilder(2);
		builder.add(1);
		builder.add(2);
		var snapshot = builder.toArray();
		var modified = builder.toArray();

		modified[0] = 99;

		assertArrayEquals(new int[] { 1, 2 }, builder.toArray());
		assertArrayEquals(new int[] { 1, 2 }, snapshot);

		builder.clear();
		builder.add(3);

		assertArrayEquals(new int[] { 1, 2 }, snapshot);
		assertArrayEquals(new int[] { 3 }, builder.toArray());
	}
}
