package io.openems.common.types;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.openems.common.utils.JsonUtils;

class EdgeConfigDiffTest {

	@Test
	void testNotDifferent() {
		var config1 = EdgeConfig.empty();
		var config2 = EdgeConfig.empty();
		var diff = EdgeConfigDiff.diff(config1, config2);
		assertFalse(diff.isDifferent());
	}

	@Test
	void testDifferent() {
		var config1 = new EdgeConfig.ActualEdgeConfig.Builder() //
				.addComponent("foo0", new EdgeConfig.Component("foo0", "", "Component.Foo", JsonUtils.buildJsonObject() //
						.add("ip", null) //
						.build())) //
				.buildEdgeConfig();
		var config2 = EdgeConfig.empty();
		var diff = EdgeConfigDiff.diff(config1, config2);
		assertTrue(diff.isDifferent());
	}

}
