package io.openems.edge.timeofusetariff.manual.fixed.gridbuy;

import static io.openems.common.utils.DateUtils.QUARTERS_PER_DAY;
import static io.openems.edge.timeofusetariff.api.utils.TimeOfUseTariffUtils.generateDebugLog;

import java.time.Instant;
import java.util.Arrays;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.timeofusetariff.api.TimeOfUsePrices;
import io.openems.edge.timeofusetariff.api.TimeOfUseTariff;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Tariff.Manual.Fixed.GridBuy", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
public class TariffManualFixedGridBuyImpl extends AbstractOpenemsComponent
		implements OpenemsComponent, TimeOfUseTariff, TariffManualFixedGridBuy {

	@Reference
	private ComponentManager componentManager;

	@Reference
	private Meta meta;

	private double fixedGridBuyPrice;

	public TariffManualFixedGridBuyImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				TariffManualFixedGridBuy.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());

		if (!config.enabled()) {
			return;
		}

		this.fixedGridBuyPrice = config.fixedGridBuyPrice();
	}

	@Deactivate
	protected void deactivate() {
		super.deactivate();
	}

	@Override
	public TimeOfUsePrices getPrices() {
		final var now = Instant.now(this.componentManager.getClock());
		final var prices = new Double[QUARTERS_PER_DAY * 2];
		Arrays.fill(prices, this.fixedGridBuyPrice);
		return TimeOfUsePrices.from(now, prices);
	}

	@Override
	public String debugLog() {
		return generateDebugLog(this, this.meta.getCurrency());
	}
}
