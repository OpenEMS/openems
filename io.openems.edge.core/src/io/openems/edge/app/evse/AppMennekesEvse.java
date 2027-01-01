package io.openems.edge.app.evse;

import static io.openems.edge.app.common.props.CommonProps.alias;
import static io.openems.edge.app.common.props.CommunicationProps.modbusUnitId;
import static io.openems.edge.core.appmanager.formly.enums.InputType.NUMBER;
import static io.openems.edge.core.appmanager.formly.enums.Wrappers.PANEL;
import static io.openems.edge.core.appmanager.validator.Checkables.checkEvcsNotInstalled;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import com.google.common.collect.Lists;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.function.ThrowingTriFunction;
import io.openems.common.session.Language;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.common.props.AppInstanceProps;
import io.openems.edge.app.common.props.CommonProps;
import io.openems.edge.app.common.props.CommunicationProps;
import io.openems.edge.app.enums.EMobilityArchitectureType;
import io.openems.edge.app.evcs.EvcsProps;
import io.openems.edge.app.evse.AppMennekesEvse.Property;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.host.Host;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.type.Phase.SingleOrThreePhase;
import io.openems.edge.core.appmanager.AbstractOpenemsApp;
import io.openems.edge.core.appmanager.AbstractOpenemsAppWithProps;
import io.openems.edge.core.appmanager.AppConfiguration;
import io.openems.edge.core.appmanager.AppDef;
import io.openems.edge.core.appmanager.AppManagerUtil;
import io.openems.edge.core.appmanager.AppManagerUtilSupplier;
import io.openems.edge.core.appmanager.ComponentManagerSupplier;
import io.openems.edge.core.appmanager.ComponentUtil;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.EMobilityApp;
import io.openems.edge.core.appmanager.HostSupplier;
import io.openems.edge.core.appmanager.MetaSupplier;
import io.openems.edge.core.appmanager.Nameable;
import io.openems.edge.core.appmanager.OpenemsApp;
import io.openems.edge.core.appmanager.OpenemsAppCardinality;
import io.openems.edge.core.appmanager.OpenemsAppCategory;
import io.openems.edge.core.appmanager.TranslationUtil;
import io.openems.edge.core.appmanager.Type;
import io.openems.edge.core.appmanager.Type.Parameter;
import io.openems.edge.core.appmanager.Type.Parameter.BundleParameter;
import io.openems.edge.core.appmanager.dependency.DependencyDeclaration;
import io.openems.edge.core.appmanager.dependency.Tasks;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef.Configuration;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties;
import io.openems.edge.core.appmanager.formly.Exp;
import io.openems.edge.core.appmanager.formly.JsonFormlyUtil;
import io.openems.edge.core.appmanager.formly.builder.FormlyBuilder;
import io.openems.edge.core.appmanager.formly.expression.StringExpression;
import io.openems.edge.core.appmanager.validator.ValidatorConfig;
import io.openems.edge.meter.api.PhaseRotation;

@Component(name = AppMennekesEvse.APP_EVSE_MENNEKES)
public class AppMennekesEvse extends AbstractOpenemsAppWithProps<AppMennekesEvse, Property, Parameter.BundleParameter>
		implements OpenemsApp, HostSupplier, MetaSupplier, AppManagerUtilSupplier, EMobilityApp {

	public static final String APP_EVSE_MENNEKES = "App.Evse.ChargePoint.Mennekes";

	private static final String CHARGING_STATION_LABEL = "App.Evcs.chargingStation.label";

	private static final int MIN_PORT = 1;
	private static final int MAX_PORT = 65534;

	public enum Property implements Nameable, Type<Property, AppMennekesEvse, Parameter.BundleParameter> {
		// Component-IDs
		EVCS_ID(AppDef.componentId("evcs0")), //
		CTRL_SINGLE_ID(AppDef.componentId("ctrlEvseSingle0")), //
		EVCS_ID_CP_2(AppDef.componentId("evcs0")), //
		CTRL_SINGLE_ID_CP_2(AppDef.componentId("ctrlEvseSingle0")), //
		MODBUS_ID(AppDef.componentId("modbus0")), //
		MODBUS_ID_CP_2(AppDef.componentId("modbus0")), //
		// Properties
		NUMBER_OF_CHARGING_STATIONS(AppDef.copyOfGeneric(EvcsProps.numberOfChargePoints(2))), //
		IP(AppDef.copyOfGeneric(CommunicationProps.excludingIp())//
				.setDefaultValue("192.168.25.11")//
				.setRequired(true)), //
		// Base port: charge point 1 uses the port, charge point 2 uses port + 1. Bound
		// to the bridge of charge point 1, so existing installations keep their
		// configured port.
		MODBUS_PORT(AppDef.copyOfGeneric(CommunicationProps.port(), def -> def //
				.setTranslatedDescription("App.Evse.ChargePoint.Mennekes.modbusPort.description") //
				.setRequired(true) //
				.setField(JsonFormlyUtil::buildInputFromNameable, (_, _, _, _, field) -> field//
						.setInputType(NUMBER)//
						.setMin(MIN_PORT)//
						.setMax(MAX_PORT))//
				.bidirectional(MODBUS_ID, "port", ComponentManagerSupplier::getComponentManager))), //
		ALIAS(AppDef.copyOfGeneric(alias())//
				.setAutoGenerateField(false)//
				.setTranslatedDefaultValue("App.Evse.ChargePoint.Mennekes.alias.value", 1)), //
		MODBUS_UNIT_ID(AppDef.copyOfGeneric(modbusUnitId())//
				.setDefaultValue(1)), //
		ELECTRIC_VEHICLE_ID(AppInstanceProps.pickInstanceId("App.Evse.ElectricVehicle.Generic")//
				.setRequired(true)//
				.setAutoGenerateField(false)//
				.setTranslatedLabel("App.Evse.pickVehicleId.label")//
				.setTranslatedDescription("App.Evse.pickVehicleId.description")), //
		CONFIGURE_VEHICLE(AppDef.copyOfGeneric(EvseProps.configureVehicle())//
				.setAutoGenerateField(false)), //
		PHASE_ROTATION(AppDef.copyOfGeneric(EvcsProps.phaseRotation())//
				.setAutoGenerateField(false)), //
		ALIAS_CP_2(AppDef.copyOfGeneric(alias()) //
				.setAutoGenerateField(false) //
				.setDefaultValue((_, _, _,
						parameter) -> new JsonPrimitive(TranslationUtil.getTranslation(parameter.bundle(),
								"App.Evse.ChargePoint.Mennekes.alias.value", 2)))//
				.setRequired(true)), //
		ELECTRIC_VEHICLE_ID_CP_2(AppInstanceProps.pickInstanceId("App.Evse.ElectricVehicle.Generic")//
				.setRequired(true)//
				.setAutoGenerateField(false)//
				.setTranslatedLabel("App.Evse.pickVehicleId.label")//
				.setTranslatedDescription("App.Evse.pickVehicleId.description")), //
		CONFIGURE_VEHICLE_CP_2(AppDef.copyOfGeneric(EvseProps.configureVehicle())//
				.setAutoGenerateField(false)), //
		PHASE_ROTATION_CP_2(AppDef.copyOfGeneric(EvcsProps.phaseRotation())//
				.setDefaultValue(PhaseRotation.L3_L1_L2)//
				.setAutoGenerateField(false)), //
		WRAPPER_FIRST_CHARGE_POINT(AppDef.of(AppMennekesEvse.class) //
				.setTranslatedLabel(CHARGING_STATION_LABEL, 1) //
				.setField(JsonFormlyUtil::buildFieldGroupFromNameable, (app, _, l, parameter, field) -> {
					field.addWrapper(PANEL)//
							.setFieldGroup(fields(app, l, parameter, //
									ALIAS, ELECTRIC_VEHICLE_ID, CONFIGURE_VEHICLE, PHASE_ROTATION))//
							.setLabelExpression(Exp.ifElse(Exp.currentModelValue(Property.NUMBER_OF_CHARGING_STATIONS)//
									.equal(Exp.staticValue(1)), StringExpression.of(""), //
									StringExpression.of(TranslationUtil.getTranslation(parameter.bundle(),
											CHARGING_STATION_LABEL, 1))))//
							.hideKey();
				})), //
		WRAPPER_SECOND_CHARGE_POINT(AppDef.of(AppMennekesEvse.class) //
				.setTranslatedLabel(CHARGING_STATION_LABEL, 2) //
				.setField(JsonFormlyUtil::buildFieldGroupFromNameable, (app, _, l, parameter, field) -> {
					field.addWrapper(PANEL)//
							.setFieldGroup(fields(app, l, parameter, //
									ALIAS_CP_2, ELECTRIC_VEHICLE_ID_CP_2, CONFIGURE_VEHICLE_CP_2, PHASE_ROTATION_CP_2))//
							.onlyShowIf(Exp.currentModelValue(NUMBER_OF_CHARGING_STATIONS)//
									.equal(Exp.staticValue(2)))//
							.hideKey();
				})), //
		WIRING(AppDef.copyOfGeneric(EvseProps.wiring())), //
		NAVIGATION_MIGRATION_ACKNOWLEDGEMENT(CommonProps.acknowledgeNavigationMigration(EVCS_ID)), //
		;

		private final AppDef<? super AppMennekesEvse, ? super Property, ? super BundleParameter> def;

		private Property(AppDef<? super AppMennekesEvse, ? super Property, ? super BundleParameter> def) {
			this.def = def;
		}

		@Override
		public Type<Property, AppMennekesEvse, BundleParameter> self() {
			return this;
		}

		@Override
		public AppDef<? super AppMennekesEvse, ? super Property, ? super BundleParameter> def() {
			return this.def;
		}

		@Override
		public Function<GetParameterValues<AppMennekesEvse>, BundleParameter> getParamter() {
			return Parameter.functionOf(AbstractOpenemsApp::getTranslationBundle);
		}

		private static JsonArray fields(AppMennekesEvse app, Language l, BundleParameter parameter,
				Property... properties) {
			// Panel properties must define a field; fail fast on a missing field
			// definition instead of silently omitting it from the form.
			return Arrays.stream(properties) //
					.map(property -> Objects
							.requireNonNull(property.def.getField(), () -> "Missing field for " + property.name())
							.get(app, property, l, parameter)) //
					.map(FormlyBuilder::build) //
					.collect(JsonUtils.toJsonArray());
		}

	}

	private record ChargePoint(String evcsId, String ctrlSingleId, String alias, String modbusId, UUID vehicleId) {
	}

	private final Host host;
	private final Meta meta;
	private final AppManagerUtil appManagerUtil;

	@Activate
	public AppMennekesEvse(//
			@Reference final ComponentManager componentManager, //
			final ComponentContext componentContext, //
			@Reference final ConfigurationAdmin cm, //
			@Reference final ComponentUtil componentUtil, //
			@Reference final AppManagerUtil appManagerUtil, //
			@Reference final Host host, //
			@Reference final Meta meta //
	) {
		super(componentManager, componentContext, cm, componentUtil);
		this.host = host;
		this.meta = meta;
		this.appManagerUtil = appManagerUtil;
	}

	@Override
	protected ThrowingTriFunction<ConfigurationTarget, Map<Property, JsonElement>, Language, AppConfiguration, OpenemsNamedException> appPropertyConfigurationFactory() {
		return (t, p, l) -> {
			final var bundle = AbstractOpenemsApp.getTranslationBundle(l);

			final var numberOfChargingStations = this.getInt(p, Property.NUMBER_OF_CHARGING_STATIONS);
			if (numberOfChargingStations <= 0 || numberOfChargingStations > 2) {
				throw new OpenemsException("Number of charging stations can only be 0 < n <= 2.");
			}
			// values which are being auto generated by the appmanager
			final var evcsId = this.getId(t, p, Property.EVCS_ID);
			final var modbusId = this.getId(t, p, Property.MODBUS_ID);

			// values the user enters
			final var ip = this.getString(p, l, Property.IP);
			final var alias = this.getString(p, l, Property.ALIAS);
			final var phaseRotation = this.getString(p, l, Property.PHASE_ROTATION);
			final var wiring = this.getEnum(p, SingleOrThreePhase.class, Property.WIRING);

			final var modbusUnitId = this.getInt(p, Property.MODBUS_UNIT_ID);
			final var basePort = this.getInt(p, Property.MODBUS_PORT);
			if (!t.isDeleteOrTest()) {
				validateBasePort(basePort);
			}
			final var bridgeAlias = TranslationUtil.getTranslation(bundle, "App.Evse.ChargePoint.communication.alias");

			final var components = new ArrayList<ComponentDef>();

			// Both bridges share the same IP; the port is always set so the AppManager
			// can distinguish them when reusing existing components.
			components.add(modbusBridge(modbusId, bridgeAlias, ip, basePort));
			final var modbusIdCp2 = numberOfChargingStations >= 2 ? this.getId(t, p, Property.MODBUS_ID_CP_2) : null;
			// Declare both bridges before the charge point components to keep the
			// AppManager's component id assignment (evcs0/evcs1) stable.
			if (modbusIdCp2 != null) {
				components.add(modbusBridge(modbusIdCp2, bridgeAlias, ip, basePort + 1));
			}

			final var vehicleId = UUID.fromString(this.getString(p, Property.ELECTRIC_VEHICLE_ID));
			final var ctrlSingleId = this.getId(t, p, Property.CTRL_SINGLE_ID);

			this.addChargePointComponents(components, t, l,
					new ChargePoint(evcsId, ctrlSingleId, alias, modbusId, vehicleId), modbusUnitId, wiring,
					phaseRotation);

			final var dependencies = Lists.newArrayList(vehicleDependency("VEHICLE", vehicleId));
			final var ctrlIds = new ArrayList<String>();
			ctrlIds.add(ctrlSingleId);

			if (modbusIdCp2 != null) {
				final var evcsIdCp2 = this.getId(t, p, Property.EVCS_ID_CP_2);
				final var aliasCp2 = this.getString(p, l, Property.ALIAS_CP_2);
				final var vehicleIdCp2 = UUID.fromString(this.getString(p, Property.ELECTRIC_VEHICLE_ID_CP_2));
				final var ctrlSingleIdCp2 = this.getId(t, p, Property.CTRL_SINGLE_ID_CP_2);
				final var phaseRotationCp2 = this.getString(p, l, Property.PHASE_ROTATION_CP_2);

				this.addChargePointComponents(components, t, l,
						new ChargePoint(evcsIdCp2, ctrlSingleIdCp2, aliasCp2, modbusIdCp2, vehicleIdCp2), modbusUnitId,
						wiring, phaseRotationCp2);

				dependencies.add(vehicleDependency("VEHICLE_CP_2", vehicleIdCp2));
				ctrlIds.add(ctrlSingleIdCp2);
			}

			final var appConfig = AppConfiguration.create();
			dependencies.addAll(AppEvseCluster.dependency());
			appConfig.addTask(Tasks.cluster(ctrlIds));
			appConfig.addDependencies(dependencies);
			appConfig.addTask(Tasks.componentFromComponentConfig(components));

			return appConfig.build();
		};
	}

	private void addChargePointComponents(//
			List<ComponentDef> components, //
			ConfigurationTarget target, //
			Language language, //
			ChargePoint chargePoint, //
			int modbusUnitId, //
			SingleOrThreePhase wiring, //
			String phaseRotation //
	) throws OpenemsNamedException {
		components.add(new ComponentDef(chargePoint.evcsId(), chargePoint.alias(), "Evse.ChargePoint.Mennekes", //
				new ComponentProperties(List.of(//
						ComponentProperties.Property.of("phaseRotation").withValue(phaseRotation), //
						ComponentProperties.Property.of("wiring").withValue(wiring.toString()), //
						ComponentProperties.Property.of("modbus.id").withValue(chargePoint.modbusId()), //
						ComponentProperties.Property.of("modbusUnitId").withValue(modbusUnitId) //
				)), //
				Configuration.defaultConfig()));

		final var vehicleComponentId = this.resolveVehicleComponentId(target, chargePoint.vehicleId(), language);
		components.add(new ComponentDef(chargePoint.ctrlSingleId(), chargePoint.alias(), "Evse.Controller.Single", //
				new ComponentProperties(List.of(//
						ComponentProperties.Property.of("electricVehicle.id").withValue(vehicleComponentId), //
						ComponentProperties.Property.of("chargePoint.id").withValue(chargePoint.evcsId()) //
				)), //
				Configuration.defaultConfig()));
	}

	private String resolveVehicleComponentId(ConfigurationTarget target, UUID vehicleId, Language language)
			throws OpenemsNamedException {
		if (target.isDeleteOrTest()) {
			// These targets only need component IDs, not the vehicle reference.
			return "";
		}
		final var instance = this.appManagerUtil.findInstanceById(vehicleId)
				.orElseThrow(() -> new OpenemsException("Unable to find Vehicle-App Instance"));
		final var appConfiguration = this.appManagerUtil.getAppConfiguration(ConfigurationTarget.VALIDATE, instance,
				language);
		return appConfiguration.getComponents().stream() //
				.map(ComponentDef::id) //
				.filter(id -> id.startsWith("evseElectricVehicle")) //
				.findFirst() //
				.orElseThrow(() -> new OpenemsException("Unable to find Vehicle component"));
	}

	private static void validateBasePort(int basePort) throws OpenemsException {
		if (basePort < MIN_PORT || basePort > MAX_PORT) {
			throw new OpenemsException(
					"Modbus port must be between " + MIN_PORT + " and " + MAX_PORT + ", but was " + basePort + ".");
		}
	}

	private static ComponentDef modbusBridge(String id, String alias, String ip, int port) {
		return new ComponentDef(id, alias, "Bridge.Modbus.Tcp", new ComponentProperties(List.of(//
				ComponentProperties.Property.of("ip").withValue(ip), //
				ComponentProperties.Property.of("port").withValue(port) //
		)), Configuration.defaultConfig());
	}

	private static DependencyDeclaration vehicleDependency(String key, UUID vehicleId) {
		return new DependencyDeclaration(key, //
				DependencyDeclaration.CreatePolicy.NEVER, //
				DependencyDeclaration.UpdatePolicy.NEVER, //
				DependencyDeclaration.DeletePolicy.NEVER, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ALL, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setSpecificInstanceId(vehicleId) //
						.build());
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
	protected AppMennekesEvse getApp() {
		return this;
	}

	@Override
	protected ValidatorConfig.Builder getValidateBuilder() {
		return ValidatorConfig.create() //
				.setInstallableCheckableConfigs(checkEvcsNotInstalled());
	}

	@Override
	protected Property[] propertyValues() {
		return Property.values();
	}

	@Override
	public Host getHost() {
		return this.host;
	}

	@Override
	public Meta getMeta() {
		return this.meta;
	}

	@Override
	public AppManagerUtil getAppManagerUtil() {
		return this.appManagerUtil;
	}

	@Override
	public List<EMobilityArchitectureType> supportedArchitectureTypes() {
		return List.of(EMobilityArchitectureType.EVSE);
	}
}