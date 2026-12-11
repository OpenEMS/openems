package io.openems.edge.app.timeofusetariff.manual.fixed.gridbuy;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static io.openems.edge.common.test.DummyUser.DUMMY_GUEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.tariff.gridsell.manual.fixed.AppTariffManualFixedGridSell;
import io.openems.edge.common.currency.Currency;
import io.openems.edge.core.appmanager.AppManagerTestBundle;
import io.openems.edge.core.appmanager.Apps;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.OpenemsApp;
import io.openems.edge.core.appmanager.Type.GetParameterValues;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;
import io.openems.edge.core.appmanager.jsonrpc.UpdateAppInstance;
import io.openems.edge.core.appmanager.validator.ValidatorConfig;

class AppTariffManualFixedGridBuyTest {

	private AppManagerTestBundle bundle;
	private AppTariffManualFixedGridBuy buy;
	private AppTariffManualFixedGridSell sell;
	private OpenemsApp dynamicBuy;

	@BeforeEach
	void setUp() throws Exception {
		this.bundle = new AppManagerTestBundle(null, null, t -> List.of(//
				this.buy = new AppTariffManualFixedGridBuy(t.componentManger,
						AppManagerTestBundle.getComponentContext("App.Tariff.Manual.Fixed.GridBuy"), t.cm,
						t.componentUtil, t.meta), //
				this.sell = new AppTariffManualFixedGridSell(t.componentManger,
						AppManagerTestBundle.getComponentContext("App.Tariff.Manual.Fixed.GridSell"), t.cm,
						t.componentUtil, t.meta), //
				this.dynamicBuy = Apps.awattarHourly(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());
		this.bundle.addComponentAggregateTask();
	}

	@Test
	void restrictsAppToAdmins() {
		final var permissions = this.buy.getAppPermissions();
		assertEquals(Role.ADMIN, permissions.canSee());
		assertEquals(Role.ADMIN, permissions.canDelete());
		assertEquals(List.of(Role.ADMIN), permissions.canInstall());
	}

	@Test
	void configuresPriceInCurrencyPerMwh() throws Exception {
		final var config = this.buy.getAppConfiguration(ConfigurationTarget.ADD,
				JsonUtils.buildJsonObject().addProperty("FIXED_GRID_BUY_PRICE", 32.55).build(), Language.DEFAULT);
		assertEquals(1, config.getComponents().size());
		final var component = config.getComponents().getFirst();
		assertEquals("Tariff.Manual.Fixed.GridBuy", component.factoryId());
		assertEquals(325.5, component.properties().getOrNull("fixedGridBuyPrice").value().getAsDouble(), 0.000001);
		assertTrue(config.dependencies().isEmpty());
	}

	@Test
	void excludesOtherBuyTariffsButAllowsSellTariff() throws Exception {
		this.bundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request(this.buy.getAppId(), "key",
				"alias", JsonUtils.buildJsonObject().addProperty("FIXED_GRID_BUY_PRICE", 30).build()));

		final var check = this.bundle.getCheckCardinality();
		check.setProperties(new ValidatorConfig.MapBuilder<>(new TreeMap<String, Object>()) //
				.put("openemsApp", this.sell) //
				.build());
		assertTrue(check.check());

		check.setProperties(new ValidatorConfig.MapBuilder<>(new TreeMap<String, Object>()) //
				.put("openemsApp", this.dynamicBuy) //
				.build());
		assertFalse(check.check());

		check.setProperties(new ValidatorConfig.MapBuilder<>(new TreeMap<String, Object>()) //
				.put("openemsApp", this.buy) //
				.build());
		assertFalse(check.check());

		this.bundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request(this.sell.getAppId(), "key",
				"alias", JsonUtils.buildJsonObject().addProperty("FIXED_GRID_SELL_PRICE", 8).build()));
		assertEquals(2, this.bundle.sut.getInstantiatedApps().size());
	}

	@ParameterizedTest
	@ValueSource(doubles = { 30, 0 })
	void updatesInstalledPrice(double price) throws Exception {
		final var instance = this.bundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN,
						new AddAppInstance.Request(this.buy.getAppId(), "key", "alias",
								JsonUtils.buildJsonObject().addProperty("FIXED_GRID_BUY_PRICE", 35).build()))
				.instance();
		this.bundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN, new UpdateAppInstance.Request(instance.instanceId,
				"alias", JsonUtils.buildJsonObject().addProperty("FIXED_GRID_BUY_PRICE", price).build()));
		this.bundle
				.assertComponentsExist(new EdgeConfig.Component("timeOfUseTariff0", null, "Tariff.Manual.Fixed.GridBuy",
						JsonUtils.buildJsonObject().addProperty("fixedGridBuyPrice", price * 10).build()));
	}

	@Test
	void requiresExplicitPriceWithoutDefault() {
		this.bundle.withApp(this.buy) //
				.assertThatProperty(AppTariffManualFixedGridBuy.Property.FIXED_GRID_BUY_PRICE) //
				.isRequired() //
				.hasNoDefaultValue();
	}

	@ParameterizedTest
	@CsvSource({ //
			"EUR, Cent/kWh", //
			"CHF, Rappen/kWh", //
			"SEK, Öre/kWh", //
			"UNDEFINED, Currency/kWh" })
	void showsConfiguredCurrencySubunit(Currency currency, String expectedUnit) {
		this.bundle.meta.withCurrency(currency);
		final var property = AppTariffManualFixedGridBuy.Property.FIXED_GRID_BUY_PRICE;
		final var field = property.def().getField()
				.get(this.buy, property, Language.DEFAULT,
						property.getParamter().apply(new GetParameterValues<>(this.buy, Language.DEFAULT, DUMMY_GUEST)))
				.build();
		assertEquals(expectedUnit, field.getAsJsonObject("templateOptions").get("unit").getAsString());
	}
}
