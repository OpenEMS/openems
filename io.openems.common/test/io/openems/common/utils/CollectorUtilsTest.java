package io.openems.common.utils;

import static io.openems.common.utils.CollectorUtils.toNavigableMap;
import static io.openems.common.utils.CollectorUtils.toSortedMap;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.NavigableMap;
import java.util.SortedMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Table.Cell;

class CollectorUtilsTest {

	@Test
	void testToDoubleMap() {
		final var map = ImmutableTable.<String, Integer, Double>builder() //
				.put("row", 1, 0.5) //
				.build();

		final var collectedMap = map.cellSet().stream() //
				.collect(CollectorUtils.toDoubleMap(//
						Cell::getRowKey, //
						Cell::getColumnKey, //
						Cell::getValue) //
				);

		assertEquals(0.5, collectedMap.get("row").get(1), 0);
	}

	@Test
	void testToSortedMap() {
		final SortedMap<String, String> sortedMap = Stream.of("abc-def", "hij-klm") //
				.map(t -> t.split("-")) //
				.collect(toSortedMap(t -> t[0], t -> t[1], (t, _) -> t));

		assertEquals("abc", sortedMap.firstKey());
		assertEquals("def", sortedMap.firstEntry().getValue());
		assertEquals("hij", sortedMap.lastKey());
		assertEquals("klm", sortedMap.lastEntry().getValue());
	}

	@Test
	void testToNavigableMap() {
		final NavigableMap<String, String> navigableMap = Stream.of("abc-def", "hij-klm") //
				.map(t -> t.split("-")) //
				.collect(toNavigableMap(t -> t[0], t -> t[1], (t, _) -> t));

		assertEquals("abc", navigableMap.firstKey());
		assertEquals("def", navigableMap.firstEntry().getValue());
		assertEquals("hij", navigableMap.lastKey());
		assertEquals("klm", navigableMap.lastEntry().getValue());
	}

}
