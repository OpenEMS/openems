package io.openems.edge.core.appmanager;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.openems.common.session.Language;

class OpenemsAppCategoryTest {

	@Test
	void testEnglishTranslations() {
		this.testTranslations(Language.EN);
	}

	@Test
	void testGermanTranslations() {
		this.testTranslations(Language.DE);
	}

	private void testTranslations(Language l) {
		final var debugTranslator = TranslationUtil.enableDebugMode();

		for (var entry : OpenemsAppCategory.values()) {
			entry.getReadableName(l);
		}

		assertTrue(debugTranslator.getMissingKeys().isEmpty(), //
				"Missing Translation Keys for Language " + l + " ["
						+ String.join(", ", debugTranslator.getMissingKeys()) + "]");
	}
}
