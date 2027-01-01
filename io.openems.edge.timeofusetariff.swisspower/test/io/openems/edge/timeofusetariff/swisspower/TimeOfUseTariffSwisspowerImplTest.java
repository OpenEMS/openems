package io.openems.edge.timeofusetariff.swisspower;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.edge.common.currency.Currency.EUR;
import static io.openems.edge.timeofusetariff.swisspower.TimeOfUseTariffSwisspowerImpl.parsePrices;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import io.openems.common.bridge.http.api.UrlBuilder;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpFactory;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.services.currency.DummyCurrencyExchange;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;

class TimeOfUseTariffSwisspowerImplTest {

	private static final String PRICE_RESULT_STRING = """
							{
							  "status": "ok",
							  "prices": [
							    {
							      "start_timestamp": "2024-08-12T00:00:00+02:00",
							      "end_timestamp": "2024-08-12T00:15:00+02:00",
							      "integrated": [
							        {
							          "value": 0.49249999999999994,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T00:15:00+02:00",
							      "end_timestamp": "2024-08-12T00:30:00+02:00",
							      "integrated": [
							        {
							          "value": 0.491133,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T00:30:00+02:00",
							      "end_timestamp": "2024-08-12T00:45:00+02:00",
							      "integrated": [
							        {
							          "value": 0.486722,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T00:45:00+02:00",
							      "end_timestamp": "2024-08-12T01:00:00+02:00",
							      "integrated": [
							        {
							          "value": 0.478854,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T01:00:00+02:00",
							      "end_timestamp": "2024-08-12T01:15:00+02:00",
							      "integrated": [
							        {
							          "value": 0.46720300000000003,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T01:15:00+02:00",
							      "end_timestamp": "2024-08-12T01:30:00+02:00",
							      "integrated": [
							        {
							          "value": 0.451539,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T01:30:00+02:00",
							      "end_timestamp": "2024-08-12T01:45:00+02:00",
							      "integrated": [
							        {
							          "value": 0.431753,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T01:45:00+02:00",
							      "end_timestamp": "2024-08-12T02:00:00+02:00",
							      "integrated": [
							        {
							          "value": 0.407858,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T02:00:00+02:00",
							      "end_timestamp": "2024-08-12T02:15:00+02:00",
							      "integrated": [
							        {
							          "value": 0.38,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T02:15:00+02:00",
							      "end_timestamp": "2024-08-12T02:30:00+02:00",
							      "integrated": [
							        {
							          "value": 0.348458,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T02:30:00+02:00",
							      "end_timestamp": "2024-08-12T02:45:00+02:00",
							      "integrated": [
							        {
							          "value": 0.3425,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T02:45:00+02:00",
							      "end_timestamp": "2024-08-12T03:00:00+02:00",
							      "integrated": [
							        {
							          "value": 0.3425,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T03:00:00+02:00",
							      "end_timestamp": "2024-08-12T03:15:00+02:00",
							      "integrated": [
							        {
							          "value": 0.3425,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T03:15:00+02:00",
							      "end_timestamp": "2024-08-12T03:30:00+02:00",
							      "integrated": [
							        {
							          "value": 0.3425,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    },
							    {
							      "start_timestamp": "2024-08-12T03:30:00+02:00",
							      "end_timestamp": "2024-08-12T03:45:00+02:00",
							      "integrated": [
							        {
							          "value": 0.3425,
							          "unit": "CHF/kWh",
							          "component": "work"
							        }
							      ]
							    }
							  ]
							}

			""";

	@Test
	void test() throws Exception {
		final var clock = createDummyClock();
		var swissPower = new TimeOfUseTariffSwisspowerImpl();
		var dummyMeta = new DummyMeta() //
				.withCurrency(EUR);

		new ComponentTest(swissPower) //
				.addReference("httpBridgeFactory",
						DummyBridgeHttpFactory.ofBridgeImpl(DummyBridgeHttpFactory::dummyEndpointFetcher,
								DummyBridgeHttpFactory::dummyBridgeHttpExecutor)) //
				.addReference("meta", dummyMeta) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.addReference("currencyExchange", new DummyCurrencyExchange()) //
				.activate(MyConfig.create() //
						.setId("ctrl0") //
						.setAccessToken("foo-bar") //
						.setMeteringCode("test") //
						.build()) //
		;
	}

	@Test
	void testUrlEncode() {
		final var url = UrlBuilder.parse(
				"https://portal.dynamische-stromtarife.ch/api/v2/metering_code?start_timestamp=2026-02-19T00:00:00+01:00");
		assertEquals(
				"https://portal.dynamische-stromtarife.ch/api/v2/metering_code?start_timestamp=2026-02-19T00%3A00%3A00%2B01%3A00",
				url.toEncodedString());
	}

	@Test
	void nonEmptyStringTest() throws OpenemsNamedException {
		// Parsing with custom data
		var prices = parsePrices(PRICE_RESULT_STRING, 1. /* currency exchange rate */); //

		// To check if the Map is not empty
		assertFalse(prices.isEmpty());

		// To check if a value is present in map.
		assertEquals(492.499, prices.getFirst(), 0.001);
	}

}
