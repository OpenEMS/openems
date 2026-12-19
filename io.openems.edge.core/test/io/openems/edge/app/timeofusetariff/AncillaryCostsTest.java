package io.openems.edge.app.timeofusetariff;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.gson.JsonElement;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.session.Language;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.timeofusetariff.AncillaryCostsProps.GermanDSO;
import io.openems.edge.core.appmanager.AppManagerTestBundle;
import io.openems.edge.core.appmanager.Apps;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.timeofusetariff.api.GermanDsoCatalog;

class AncillaryCostsTest {

	private AncillaryCosts app;

	@BeforeEach
	void setUp() throws Exception {
		new AppManagerTestBundle(null, null, t -> List.of(//
				this.app = Apps.ancillaryCosts(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());
	}

	@ParameterizedTest
	@ValueSource(strings = { "BAYERNWERK", "VNB_80" })
	void configuresSelectedDso(String dso) throws Exception {
		final var config = this.app.getAppConfiguration(ConfigurationTarget.ADD, JsonUtils.buildJsonObject() //
				.addProperty("FIXED_ELECTRICITY_TARIFF", 0.0) //
				.addProperty("GERMAN_DSO", dso) //
				.build(), Language.DEFAULT);

		final var component = config.getComponents().stream() //
				.filter(c -> c.factoryId().equals("TimeOfUseTariff.AncillaryCosts")) //
				.findFirst().orElseThrow();
		assertEquals("{\"dso\":\"" + dso + "\"}",
				component.properties().getOrNull("ancillaryCosts").value().getAsString());
	}

	@Test
	void rejectsUnknownDso() {
		assertThrows(OpenemsNamedException.class,
				() -> this.app.getAppConfiguration(ConfigurationTarget.ADD, JsonUtils.buildJsonObject() //
						.addProperty("FIXED_ELECTRICITY_TARIFF", 0.0) //
						.addProperty("GERMAN_DSO", "VNB_0") //
						.build(), Language.DEFAULT));
	}

	@Test
	void listsPredefinedDsosAndOtherBeforeCatalog() {
		final var germanDsoField = this.app.getAppAssistant(DUMMY_ADMIN).fields.asList().stream() //
				.map(JsonElement::getAsJsonObject) //
				.filter(field -> field.get("key").getAsString().equals("GERMAN_DSO")) //
				.findFirst().orElseThrow();
		final var values = germanDsoField.getAsJsonObject("templateOptions").getAsJsonArray("options").asList().stream() //
				.map(option -> option.getAsJsonObject().get("value").getAsString()) //
				.toList();
		final var predefined = GermanDSO.values();
		final var catalog = GermanDsoCatalog.getEntries();

		assertEquals(predefined.length + catalog.size(), values.size());
		for (var i = 0; i < predefined.length; i++) {
			assertEquals(predefined[i].name(), values.get(i));
		}
		assertEquals("OTHER", values.get(predefined.length - 1));
		assertEquals(catalog.keySet().asList().getFirst(), values.get(predefined.length));
	}
}
