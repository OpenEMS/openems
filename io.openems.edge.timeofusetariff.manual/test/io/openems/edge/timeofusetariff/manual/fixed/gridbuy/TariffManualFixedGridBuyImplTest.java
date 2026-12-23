package io.openems.edge.timeofusetariff.manual.fixed.gridbuy;

import static io.openems.common.test.TestUtils.createDummyClock;
import static io.openems.common.utils.DateUtils.QUARTERS_PER_DAY;
import static io.openems.common.utils.DateUtils.roundDownToQuarter;
import static java.time.temporal.ChronoUnit.MINUTES;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyMeta;

class TariffManualFixedGridBuyImplTest {

	@Test
	void suppliesFixedPricesForRollingTwoDayHorizon() throws Exception {
		final var clock = createDummyClock();
		clock.leap(7, MINUTES);
		final var sut = new TariffManualFixedGridBuyImpl();
		new ComponentTest(sut) //
				.addReference("meta", new DummyMeta()) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.activate(MyConfig.create() //
						.setId("timeOfUseTariff0") //
						.setFixedGridBuyPrice(325.5) //
						.build());

		var prices = sut.getPrices();
		assertEquals(roundDownToQuarter(clock.instant()), prices.getFirstTime());
		assertEquals(QUARTERS_PER_DAY * 2, prices.asArray().length);
		for (var price : prices.asArray()) {
			assertEquals(325.5, price);
		}

		clock.leap(20, MINUTES);
		prices = sut.getPrices();
		assertEquals(roundDownToQuarter(clock.instant()), prices.getFirstTime());
		assertEquals(QUARTERS_PER_DAY * 2, prices.asArray().length);
		assertEquals(325.5, prices.getAt(clock.instant()));
	}

	@Test
	void acceptsZeroPrice() throws Exception {
		final var clock = createDummyClock();
		final var sut = new TariffManualFixedGridBuyImpl();
		new ComponentTest(sut) //
				.addReference("meta", new DummyMeta()) //
				.addReference("componentManager", new DummyComponentManager(clock)) //
				.activate(MyConfig.create() //
						.setId("timeOfUseTariff0") //
						.setFixedGridBuyPrice(0) //
						.build());
		assertEquals(0.0, sut.getPrices().getAt(clock.instant()));
	}
}
