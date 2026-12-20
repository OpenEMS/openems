package io.openems.common.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.common.session.Language;

class TextProviderTest {

	@Test
	void testTextProvider() {
		var translationProvider = TextProvider.byTranslation(TextProviderTest.class, "Testing");
		assertEquals("Das ist ein deutscher Text", translationProvider.getText(Language.DE));
		assertEquals("This is an English test", translationProvider.getText(Language.EN));
		assertEquals("Das ist ein deutscher Text", translationProvider.getText(null));

		var staticProvider = TextProvider.byStatic("Testing");
		assertEquals("Testing", staticProvider.getText(Language.DE));
		assertEquals("Testing", staticProvider.getText(null));
	}
}
