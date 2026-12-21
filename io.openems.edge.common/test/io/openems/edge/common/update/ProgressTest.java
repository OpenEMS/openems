package io.openems.edge.common.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ProgressTest {

	@Test
	void assertPercentage() {
		assertThrows(IllegalArgumentException.class, () -> {
			new Progress(-1);
		});
		new Progress(0);
		new Progress(1);
		new Progress(99);
		new Progress(100);
		assertThrows(IllegalArgumentException.class, () -> {
			new Progress(101);
		});
	}

	@Test
	void testToStringWithTitle() {
		assertEquals("  5% some random title", new Progress(5, "some random title").toString());
		assertEquals(" 13% some random title", new Progress(13, "some random title").toString());
		assertEquals("100% some random title", new Progress(100, "some random title").toString());
	}

	@Test
	void testToStringWithoutTitle() {
		assertEquals("  5%", new Progress(5).toString());
		assertEquals(" 13%", new Progress(13).toString());
		assertEquals("100%", new Progress(100).toString());
	}
}