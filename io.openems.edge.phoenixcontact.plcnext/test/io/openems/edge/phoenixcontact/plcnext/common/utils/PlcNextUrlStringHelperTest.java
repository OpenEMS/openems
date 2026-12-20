package io.openems.edge.phoenixcontact.plcnext.common.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class PlcNextUrlStringHelperTest {

	private static final String EXPECTED_RESULT = "https://test.local/baseUrl/hello/world";

	@Test
	void testUrlConcatenationWithoutTrailingSlashOnBaseUrlAndWithoutLeadingSlashOnPath_Successfully() {
		String baseUrl = "https://test.local/baseUrl";
		String resourcePath = "hello/world";

		String result = PlcNextUrlStringHelper.buildUrlString(baseUrl, resourcePath);

		Assertions.assertEquals(EXPECTED_RESULT, result);
	}

	@Test
	void testUrlConcatenationWithTrailingSlashOnBaseUrlAndWithLeadingSlashOnPath_Successfully() {
		String baseUrl = "https://test.local/baseUrl/";
		String resourcePath = "/hello/world";

		String result = PlcNextUrlStringHelper.buildUrlString(baseUrl, resourcePath);

		Assertions.assertEquals(EXPECTED_RESULT, result);
	}

	@Test
	void testUrlConcatenationWithTrailingSlashOnBaseUrlAndWithoutLeadingSlashOnPath_Successfully() {
		String baseUrl = "https://test.local/baseUrl/";
		String resourcePath = "hello/world";

		String result = PlcNextUrlStringHelper.buildUrlString(baseUrl, resourcePath);

		Assertions.assertEquals(EXPECTED_RESULT, result);
	}

	@Test
	void testUrlConcatenationWithoutTrailingSlashOnBaseUrlAndWithLeadingSlashOnPath_Successfully() {
		String baseUrl = "https://test.local/baseUrl";
		String resourcePath = "/hello/world";

		String result = PlcNextUrlStringHelper.buildUrlString(baseUrl, resourcePath);

		Assertions.assertEquals(EXPECTED_RESULT, result);
	}
}
