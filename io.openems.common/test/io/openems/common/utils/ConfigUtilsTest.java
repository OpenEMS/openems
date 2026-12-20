package io.openems.common.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ConfigUtilsTest {

	private static final String PID = "Abc.Def.12345";

	private static final String CTRL0_ID = "ctrl0";
	private static final String CTRL1_ID = "ctrl1";

	@Test
	void testGenerateReferenceTargetFilter() {
		Assertions.assertEquals(//
				"(&(enabled=true)(!(service.pid=" + ConfigUtilsTest.PID + "))(|(id=" + ConfigUtilsTest.CTRL0_ID + ")))", //
				ConfigUtils.generateReferenceTargetFilter(ConfigUtilsTest.PID, ConfigUtilsTest.CTRL0_ID));

		Assertions.assertEquals(//
				"(&(enabled=true)(!(service.pid=" + ConfigUtilsTest.PID + "))(|(id=" + ConfigUtilsTest.CTRL0_ID
						+ ")(id=" + ConfigUtilsTest.CTRL1_ID + ")))", //
				ConfigUtils.generateReferenceTargetFilter(ConfigUtilsTest.PID, ConfigUtilsTest.CTRL0_ID,
						ConfigUtilsTest.CTRL1_ID));

		Assertions.assertEquals(//
				"(&(enabled=true))", //
				ConfigUtils.generateReferenceTargetFilter(null));

		Assertions.assertEquals(//
				"(&(enabled=true)(!(service.pid=" + ConfigUtilsTest.PID + ")))", //
				ConfigUtils.generateReferenceTargetFilter(ConfigUtilsTest.PID));

		Assertions.assertEquals(//
				"(&(enabled=true)(|(id=" + ConfigUtilsTest.CTRL0_ID + ")))", //
				ConfigUtils.generateReferenceTargetFilter(null, ConfigUtilsTest.CTRL0_ID));
	}

}
