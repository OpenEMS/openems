package io.openems.edge.app.evse;

import static io.openems.edge.app.common.props.CommonProps.alias;
import static io.openems.edge.app.common.props.CommonProps.defaultDef;
import static io.openems.edge.core.appmanager.formly.enums.InputType.PASSWORD;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import com.google.common.collect.Lists;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.function.ThrowingTriFunction;
import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.common.props.AppInstanceProps;
import io.openems.edge.app.common.props.CommonProps;
import io.openems.edge.app.evse.AppAmbiboxEvse.Property;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.host.Host;
import io.openems.edge.core.appmanager.AbstractOpenemsApp;
import io.openems.edge.core.appmanager.AbstractOpenemsAppWithProps;
import io.openems.edge.core.appmanager.AppConfiguration;
import io.openems.edge.core.appmanager.AppDef;
import io.openems.edge.core.appmanager.AppManagerUtil;
import io.openems.edge.core.appmanager.AppManagerUtilSupplier;
import io.openems.edge.core.appmanager.ComponentManagerSupplier;
import io.openems.edge.core.appmanager.ComponentUtil;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.HostSupplier;
import io.openems.edge.core.appmanager.OpenemsApp;
import io.openems.edge.core.appmanager.OpenemsAppCardinality;
import io.openems.edge.core.appmanager.OpenemsAppCategory;
import io.openems.edge.core.appmanager.OpenemsAppPermissions;
import io.openems.edge.core.appmanager.TranslationUtil;
import io.openems.edge.core.appmanager.Type;
import io.openems.edge.core.appmanager.Type.Parameter;
import io.openems.edge.core.appmanager.Type.Parameter.BundleParameter;
import io.openems.edge.core.appmanager.dependency.DependencyDeclaration;
import io.openems.edge.core.appmanager.dependency.Tasks;
import io.openems.edge.core.appmanager.formly.JsonFormlyUtil;

@Component(name = "App.Evse.ChargePoint.Ambibox")
public class AppAmbiboxEvse extends AbstractOpenemsAppWithProps<AppAmbiboxEvse, Property, Parameter.BundleParameter>
		implements OpenemsApp, HostSupplier, AppManagerUtilSupplier {

	public static final String VEHICLE = "VEHICLE";

	public enum Property implements Type<Property, AppAmbiboxEvse, Parameter.BundleParameter> {
		EVSE_SINGLE_ID(AppDef.componentId("ctrlEvseSingle0")), //
		CHARGEPOINT_ID(AppDef.componentId("evseChargePoint0")), //
		MQTT_ID(AppDef.componentId("mqtt0")), //

		ALIAS(AppDef.copyOfGeneric(alias())), //
		ELECTRIC_VEHICLE_ID(AppInstanceProps.pickInstanceId("App.Evse.ElectricVehicle.Generic")//
				.setRequired(true)//
				.setTranslatedLabel("App.Evse.pickVehicleId.label")),

		// MQTT broker of the Ambibox (IPC interface)
		MQTT_HOST(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".mqttHost.label")//
				.setRequired(true)//
				.setDefaultValue("192.168.0.100")),
		MQTT_PORT(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".mqttPort.label")//
				.setRequired(true)//
				.setDefaultValue(1883)),
		MQTT_SECURE(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".mqttSecure.label")//
				.setDefaultValue(false)),
		MQTT_CLIENT_ID(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".mqttClientId.label")//
				.setDefaultValue("openems")),
		MQTT_USERNAME(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".mqttUsername.label")),
		MQTT_PASSWORD(AppDef.copyOfGeneric(defaultDef(), def -> def//
				.setTranslatedLabelWithAppPrefix(".mqttPassword.label")//
				.setField(JsonFormlyUtil::buildInputFromNameable, (_, _, _, _, field) -> field //
						.setInputType(PASSWORD)) //
				.bidirectional(MQTT_ID, "password", ComponentManagerSupplier::getComponentManager, t -> {
					return JsonUtils.getAsOptionalString(t) //
							.map(s -> {
								if (s.isEmpty()) {
									return null;
								}
								return new JsonPrimitive(CommonProps.MASKED_PASSWORD);
							})//
							.orElse(null);
				}))),

		// Charger
		MAX_HW_POWER(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".maxHwPower.label")//
				.setRequired(true)//
				.setDefaultValue(11000)),
		MIN_DC_POWER(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".minDcPower.label")//
				.setTranslatedDescriptionWithAppPrefix(".minDcPower.description")//
				.setRequired(true)//
				.setDefaultValue(600)),
		EFFICIENCY(AppDef.copyOfGeneric(defaultDef())//
				.setTranslatedLabelWithAppPrefix(".efficiency.label")//
				.setTranslatedDescriptionWithAppPrefix(".efficiency.description")//
				.setRequired(true)//
				.setDefaultValue(0.95)),
		READ_ONLY(EvseProps.readOnly()),
		;

		private final AppDef<? super AppAmbiboxEvse, ? super Property, ? super BundleParameter> def;

		private Property(AppDef<? super AppAmbiboxEvse, ? super Property, ? super BundleParameter> def) {
			this.def = def;
		}

		@Override
		public Type<Property, AppAmbiboxEvse, BundleParameter> self() {
			return this;
		}

		@Override
		public AppDef<? super AppAmbiboxEvse, ? super Property, ? super BundleParameter> def() {
			return this.def;
		}

		@Override
		public Function<GetParameterValues<AppAmbiboxEvse>, BundleParameter> getParamter() {
			return Parameter.functionOf(AbstractOpenemsApp::getTranslationBundle);
		}
	}

	private final Host host;
	private final AppManagerUtil appManagerUtil;

	@Activate
	public AppAmbiboxEvse(//
			@Reference final ComponentManager componentManager, //
			final ComponentContext componentContext, //
			@Reference final ConfigurationAdmin cm, //
			@Reference final ComponentUtil componentUtil, //
			@Reference final AppManagerUtil appManagerUtil, //
			@Reference final Host host) {
		super(componentManager, componentContext, cm, componentUtil);
		this.appManagerUtil = appManagerUtil;
		this.host = host;
	}

	@Override
	protected ThrowingTriFunction<ConfigurationTarget, Map<Property, JsonElement>, Language, AppConfiguration, OpenemsNamedException> appPropertyConfigurationFactory() {
		return (t, p, l) -> {
			final var bundle = AbstractOpenemsApp.getTranslationBundle(l);
			var cpId = this.getId(t, p, Property.CHARGEPOINT_ID);
			var mqttId = this.getId(t, p, Property.MQTT_ID);

			final var vehicleId = UUID.fromString(this.getString(p, Property.ELECTRIC_VEHICLE_ID));

			final var components = new ArrayList<EdgeConfig.Component>();

			var alias = this.getString(p, l, Property.ALIAS);
			var mqttUsername = this.getStringOrNull(p, Property.MQTT_USERNAME);
			var mqttPassword = this.getString(p, Property.MQTT_PASSWORD);

			// MQTT bridge to the charger's IPC broker
			components.add(//
					new EdgeConfig.Component(//
							mqttId, //
							TranslationUtil.getTranslation(bundle, "App.Evse.ChargePoint.communication.alias"), //
							"Bridge.Mqtt", //
							JsonUtils.buildJsonObject() //
									.addProperty("host", this.getString(p, Property.MQTT_HOST)) //
									.addProperty("port", this.getInt(p, Property.MQTT_PORT)) //
									.addProperty("secureConnect", this.getBoolean(p, Property.MQTT_SECURE)) //
									.addProperty("clientId", this.getString(p, Property.MQTT_CLIENT_ID)) //
									.onlyIf(mqttUsername != null && !mqttUsername.isEmpty(),
											b -> b.addProperty("username", mqttUsername)) //
									.onlyIf(mqttPassword != null && !mqttPassword.equals(CommonProps.MASKED_PASSWORD),
											b -> b.addProperty("password", mqttPassword)) //
									.build() //
				));

			// Charge-Point
			components.add(//
					new EdgeConfig.Component(//
							cpId, //
							alias, //
							"Evse.ChargePoint.Ambibox", //
							JsonUtils.buildJsonObject() //
									.addProperty("mqtt.id", mqttId) //
									.addProperty("maxHwPower", this.getInt(p, Property.MAX_HW_POWER)) //
									.addProperty("minDcPower", this.getInt(p, Property.MIN_DC_POWER)) //
									.addProperty("efficiency", this.getDouble(p, Property.EFFICIENCY)) //
									.addProperty("readOnly", this.getBoolean(p, Property.READ_ONLY)) //
									.build() //
				));

			var instance = this.appManagerUtil.findInstanceById(vehicleId);
			var vehicleComponentId = "";
			if (instance.isPresent()) {
				var appConfig = this.appManagerUtil.getAppConfiguration(ConfigurationTarget.VALIDATE, instance.get(),
						l);
				vehicleComponentId = appConfig.getComponents().stream().map(b -> b.id())
						.filter(b -> b.startsWith("evseElectricVehicle")).findFirst().get();
			}

			var ctrlSingleId = this.getId(t, p, Property.EVSE_SINGLE_ID);
			components.add(new EdgeConfig.Component(ctrlSingleId, alias, "Evse.Controller.Single",
					JsonUtils.buildJsonObject()//
							.addProperty("electricVehicle.id", vehicleComponentId)//
							.addProperty("chargePoint.id", cpId)//
							.build()));

			final var dependencies = Lists.newArrayList(new DependencyDeclaration(VEHICLE, //
					DependencyDeclaration.CreatePolicy.NEVER, //
					DependencyDeclaration.UpdatePolicy.NEVER, //
					DependencyDeclaration.DeletePolicy.IF_MINE, //
					DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ALL, //
					DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
					DependencyDeclaration.AppDependencyConfig.create() //
							.setSpecificInstanceId(vehicleId) //
							.build()) //
			);

			return AppConfiguration.create() //
					.addTask(Tasks.component(components)) //
					.addTask(Tasks.cluster(ctrlSingleId)) //
					.addDependencies(dependencies)//
					.addDependencies(AppEvseCluster.dependency())//
					.build();
		};
	}

	@Override
	public OpenemsAppCardinality getCardinality() {
		return OpenemsAppCardinality.MULTIPLE;
	}

	@Override
	public OpenemsAppCategory[] getCategories() {
		return new OpenemsAppCategory[] { OpenemsAppCategory.EVCS };
	}

	@Override
	protected AppAmbiboxEvse getApp() {
		return this;
	}

	@Override
	protected Property[] propertyValues() {
		return Property.values();
	}

	@Override
	public OpenemsAppPermissions getAppPermissions() {
		return OpenemsAppPermissions.create()//
				.setCanSee(Role.ADMIN)//
				.setCanInstall(List.of(Role.ADMIN))//
				.setCanDelete(Role.ADMIN)//
				.build();
	}

	@Override
	public Host getHost() {
		return this.host;
	}

	@Override
	public AppManagerUtil getAppManagerUtil() {
		return this.appManagerUtil;
	}
}
