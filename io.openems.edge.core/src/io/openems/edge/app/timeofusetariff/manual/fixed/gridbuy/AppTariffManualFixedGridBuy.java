package io.openems.edge.app.timeofusetariff.manual.fixed.gridbuy;

import java.util.Map;
import java.util.function.Function;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import com.google.gson.JsonElement;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.function.ThrowingTriFunction;
import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.timeofusetariff.TimeOfUseProps;
import io.openems.edge.app.timeofusetariff.manual.fixed.gridbuy.AppTariffManualFixedGridBuy.Property;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.core.appmanager.AbstractOpenemsApp;
import io.openems.edge.core.appmanager.AbstractOpenemsAppWithProps;
import io.openems.edge.core.appmanager.AppConfiguration;
import io.openems.edge.core.appmanager.AppDef;
import io.openems.edge.core.appmanager.ComponentUtil;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.MetaSupplier;
import io.openems.edge.core.appmanager.Nameable;
import io.openems.edge.core.appmanager.OpenemsApp;
import io.openems.edge.core.appmanager.OpenemsAppCardinality;
import io.openems.edge.core.appmanager.OpenemsAppCategory;
import io.openems.edge.core.appmanager.OpenemsAppPermissions;
import io.openems.edge.core.appmanager.Type;
import io.openems.edge.core.appmanager.dependency.Tasks;

@Component(name = "App.Tariff.Manual.Fixed.GridBuy")
public class AppTariffManualFixedGridBuy
		extends AbstractOpenemsAppWithProps<AppTariffManualFixedGridBuy, Property, Type.Parameter.BundleParameter>
		implements OpenemsApp, MetaSupplier {

	public enum Property
			implements Type<Property, AppTariffManualFixedGridBuy, Type.Parameter.BundleParameter>, Nameable {
		TARIFF_GRID_BUY_ID(AppDef.componentId("timeOfUseTariff0")), //
		FIXED_GRID_BUY_PRICE(AppDef.copyOfGeneric(TimeOfUseProps.fixedPrice(), def -> def//
				.setTranslatedLabelWithAppPrefix(".fixedGridBuyPrice.label")//
				.setTranslatedDescriptionWithAppPrefix(".fixedGridBuyPrice.description"))), //
		;

		private final AppDef<? super AppTariffManualFixedGridBuy, ? super Property, ? super Parameter.BundleParameter> def;

		Property(AppDef<? super AppTariffManualFixedGridBuy, ? super Property, ? super Parameter.BundleParameter> def) {
			this.def = def;
		}

		@Override
		public Property self() {
			return this;
		}

		@Override
		public AppDef<? super AppTariffManualFixedGridBuy, ? super Property, ? super Parameter.BundleParameter> def() {
			return this.def;
		}

		@Override
		public Function<GetParameterValues<AppTariffManualFixedGridBuy>, Parameter.BundleParameter> getParamter() {
			return Parameter.functionOf(AbstractOpenemsApp::getTranslationBundle);
		}
	}

	private final Meta meta;

	@Activate
	public AppTariffManualFixedGridBuy(@Reference ComponentManager componentManager, ComponentContext context,
			@Reference ConfigurationAdmin cm, @Reference ComponentUtil componentUtil, @Reference Meta meta) {
		super(componentManager, context, cm, componentUtil);
		this.meta = meta;
	}

	@Override
	public Meta getMeta() {
		return this.meta;
	}

	@Override
	protected ThrowingTriFunction<ConfigurationTarget, Map<Property, JsonElement>, Language, AppConfiguration, OpenemsNamedException> appPropertyConfigurationFactory() {
		return (t, p, l) -> {
			final var id = this.getId(t, p, Property.TARIFF_GRID_BUY_ID);
			final var price = this.getDouble(p, Property.FIXED_GRID_BUY_PRICE) * 10;
			final var component = new EdgeConfig.Component(id, this.getName(l), "Tariff.Manual.Fixed.GridBuy",
					JsonUtils.buildJsonObject() //
							.addProperty("fixedGridBuyPrice", price) //
							.build());
			return AppConfiguration.create() //
					.addTask(Tasks.component(component)) //
					.build();
		};
	}

	@Override
	public OpenemsAppCategory[] getCategories() {
		return new OpenemsAppCategory[] { OpenemsAppCategory.TIME_OF_USE_TARIFF };
	}

	@Override
	protected Property[] propertyValues() {
		return Property.values();
	}

	@Override
	public OpenemsAppCardinality getCardinality() {
		return OpenemsAppCardinality.SINGLE_IN_CATEGORY;
	}

	@Override
	public OpenemsAppPermissions getAppPermissions() {
		return OpenemsAppPermissions.create() //
				.setCanSee(Role.ADMIN) //
				.setCanDelete(Role.ADMIN) //
				.setCanInstall(Role.ADMIN) //
				.build();
	}

	@Override
	protected AppTariffManualFixedGridBuy getApp() {
		return this;
	}
}
