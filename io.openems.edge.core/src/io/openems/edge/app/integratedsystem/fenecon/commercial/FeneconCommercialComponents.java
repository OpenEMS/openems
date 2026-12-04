package io.openems.edge.app.integratedsystem.fenecon.commercial;

import static io.openems.edge.app.integratedsystem.FeneconHomeComponents.isHardwareGen2OrGen3;
import static io.openems.edge.app.integratedsystem.FeneconHomeComponents.isHardwareInstalledForMasterBox;
import static io.openems.edge.core.appmanager.TranslationUtil.translate;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.stream.Stream;

import com.google.common.collect.Lists;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.function.ThrowingFunction;
import io.openems.common.types.EdgeConfig;
import io.openems.common.types.EdgeConfig.Component;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.enums.AppSafetyCountry;
import io.openems.edge.app.enums.EnableDisable;
import io.openems.edge.app.enums.ExternalLimitationType;
import io.openems.edge.app.enums.MeterType;
import io.openems.edge.app.enums.Parity;
import io.openems.edge.app.integratedsystem.FeneconHomeComponents;
import io.openems.edge.app.meter.KdkMeter;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.Nameable;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.TranslationUtil;
import io.openems.edge.core.appmanager.dependency.DependencyDeclaration;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties;
import io.openems.edge.goodwe.common.enums.ControlMode;
import io.openems.edge.goodwe.common.enums.MultiplexingMode;

public final class FeneconCommercialComponents {

	/**
	 * Creates a cluster battery {@link ComponentDef}.
	 *
	 * @param bundle          the translation bundle
	 * @param batteryId       the id of the battery
	 * @param slaveBatteryIds the id of the slave batteries
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef clusterBattery(//
			ResourceBundle bundle, //
			String batteryId, //
			List<String> slaveBatteryIds //
	) {
		return new ComponentDef(batteryId, translate(bundle, "App.IntegratedSystem.battery0.alias"),
				"GoodWe.BatteryCluster.FeneconHome",
				new ComponentProperties(List.of(ComponentProperties.Property.of("battery.ids") //
						.withValue(slaveBatteryIds),
						ComponentProperties.Property.of("enabled") //
								.withValue(true),
						ComponentProperties.Property.of("startStop") //
								.withValue("AUTO"))),
				ComponentDef.Configuration.defaultConfig()); //
	}

	/**
	 * Creates a slave cluster battery {@link ComponentDef}. Battery is connected to
	 * port 1.
	 *
	 * @param bundle         the translation bundle
	 * @param batteryId      the id of the battery
	 * @param deviceHardware the device hardware
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef clusterBatterySlave1(//
			ResourceBundle bundle, //
			String batteryId, //
			OpenemsAppInstance deviceHardware //
	) {

		final var startUpRelay = isHardwareInstalledForMasterBox(deviceHardware) //
				? "io0/Relay6" //
				: "io0/Relay4";
		return new ComponentDef(batteryId, translate(bundle, "App.IntegratedSystem.batteryN.alias", 1),
				"Battery.Fenecon.Home",
				new ComponentProperties(List.of(ComponentProperties.Property.of("batteryStartUpRelay") //
						.withValue(startUpRelay),
						ComponentProperties.Property.of("enabled") //
								.withValue(true),
						ComponentProperties.Property.of("inverterPort") //
								.withValue("PORT_1"),
						ComponentProperties.Property.of("modbus.id") //
								.withValue("modbus0"),
						ComponentProperties.Property.of("modbusUnitId") //
								.withValue(1),
						ComponentProperties.Property.of("startStop") //
								.withValue("AUTO"))),
				ComponentDef.Configuration.defaultConfig()); //
	}

	/**
	 * Creates a slave cluster battery {@link ComponentDef}. Battery is connected to
	 * port 2.
	 *
	 * @param bundle    the translation bundle
	 * @param batteryId the id of the battery
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef clusterBatterySlave2(//
			ResourceBundle bundle, //
			String batteryId //
	) {
		return new ComponentDef(batteryId, translate(bundle, "App.IntegratedSystem.batteryN.alias", 2),
				"Battery.Fenecon.Home",
				new ComponentProperties(List.of(ComponentProperties.Property.of("batteryStartUpRelay") //
						.withValue("io2/Relay1"),
						ComponentProperties.Property.of("enabled") //
								.withValue(true),
						ComponentProperties.Property.of("inverterPort") //
								.withValue("PORT_2"),
						ComponentProperties.Property.of("modbus.id") //
								.withValue("modbus2"),
						ComponentProperties.Property.of("modbusUnitId") //
								.withValue(1),
						ComponentProperties.Property.of("startStop") //
								.withValue("AUTO"))),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a modbus bridge for the second battery relay.
	 *
	 * @param bundle           the translation bundle
	 * @param t                the {@link ConfigurationTarget}
	 * @param modbusIdExternal the id of the modbus
	 * @param deviceHardware   the device hardware type
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef modbusForClusterSlaveBattery2(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusIdExternal, //
			final OpenemsAppInstance deviceHardware //
	) {
		final var portName = isHardwareGen2OrGen3(deviceHardware) //
				? "/dev/busUSB3" //
				: "/dev/bus0";

		final var properties = Lists.newArrayList(//
				ComponentProperties.Property.of("enabled") //
						.withValue(true),
				ComponentProperties.Property.of("baudRate") //
						.withValue(19200),
				ComponentProperties.Property.of("databits") //
						.withValue(8),
				ComponentProperties.Property.of("parity") //
						.withValue(Parity.NONE.name()),
				ComponentProperties.Property.of("portName") //
						.withValue(portName),
				ComponentProperties.Property.of("stopbits") //
						.withValue("ONE") //
		);

		if (t == ConfigurationTarget.ADD) {
			properties.add(ComponentProperties.Property.of("invalidateElementsAfterReadErrors") //
					.withValue(1));
			properties.add(ComponentProperties.Property.of("logVerbosity") //
					.withValue("NONE"));
		}

		return new ComponentDef(modbusIdExternal, translate(bundle, "App.IntegratedSystem.modbus2.alias"),
				"Bridge.Modbus.Serial", new ComponentProperties(properties),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a default battery inverter component for a FENECON Commercial 92.
	 * 
	 * @param bundle            the translation bundle
	 * @param batteryInverterId the id of the battery inverter
	 * @param modbusId          the id of the modbus bridge
	 * @param gridCode          the gridCode
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component batteryInverter(//
			final ResourceBundle bundle, //
			final String batteryInverterId, //
			final String modbusId, //
			final String gridCode //
	) {
		return new EdgeConfig.Component(batteryInverterId,
				translate(bundle, "App.IntegratedSystem.batteryInverter0.alias"),
				"Battery-Inverter.Kaco.BlueplanetGridsave", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusId) //
						.addProperty("startStop", "AUTO") //
						.addProperty("gridCode", gridCode) //
						.build());
	}

	/**
	 * Creates a battery inverter component for a FENECON Commercial 92 with the
	 * error behaviour "ALLOWED_ERRORS_RESTART".
	 *
	 * @param bundle            the translation bundle
	 * @param batteryInverterId the id of the battery inverter
	 * @param modbusId          the id of the modbus bridge
	 * @param dcMinVoltage      the minimum DC voltage
	 * @param gridCode          the gridCode
	 * @return the {@link Component}
	 */
	public static ComponentDef batteryInverterWithForceErrorBehaviour(//
			final ResourceBundle bundle, //
			final String batteryInverterId, //
			final String modbusId, //
			final int dcMinVoltage, //
			final String gridCode //
	) {
		return ComponentDef
				.from(FeneconCommercialComponents.batteryInverter(bundle, batteryInverterId, modbusId, gridCode))
				.withAdditionalProperties(new ComponentProperties(List.of(
						ComponentProperties.Property.of("errorBehaviour") //
								.withValue("ALWAYS_RESTART") //
								.withForceUpdate(true),
						ComponentProperties.Property.of("dcMinVoltage") //
								.withValue(dcMinVoltage) //
								.withForceUpdate(true))));
	}

	/**
	 * Creates a battery inverter component with the controlMode being SMART to be
	 * lower prioritized than default.
	 * 
	 * @param batteryInverter the {@link EdgeConfig.Component} battery inverter
	 * @return the {@link ComponentDef} of the battery inverter with lower
	 *         prioritized controlMode
	 */
	public static ComponentDef batteryInverterWithLowPrioritySmartControlMode(EdgeConfig.Component batteryInverter) {
		final var batteryInverterDef = ComponentDef.from(batteryInverter);

		return batteryInverterDef.withReplacedProperties(new ComponentProperties(List.of(//
				ComponentProperties.Property.of("controlMode") //
						.withValue(ControlMode.SMART.toString()) //
						.withPriority(5) //
		)));
	}

	/**
	 * Creates a battery inverter with extended GoodWe Settings.
	 *
	 * @param configTarget             the {@link ConfigurationTarget}
	 * @param bundle                   the translation bundle
	 * @param batteryInverterId        the id of the battery inverter
	 * @param hasEmergencyReserve      the id of the modbus bridge
	 * @param feedInType               the {@link ExternalLimitationType}
	 * @param modbusIdExternal         the id of the external modbus bridge
	 * @param shadowManagementDisabled if shadowmanagement is disabled
	 * @param safetyCountry            the {@link AppSafetyCountry}
	 * @param feedInSetting            the feedInSetting
	 * @param naProtectionEnabled      if NA-protection is enabled
	 * @param gridCode                 the grid code
	 * @param goodWeDefs               the extended GoodWe App Definitions
	 * @param <PROPERTY>               the Property extending from {@link Nameable}
	 * @param getJsonElementOrNull     a function for getting the
	 *                                 {@link JsonElement} of a property or
	 *                                 {@link JsonNull} if it has no default value
	 *                                 and is not configured
	 * @return the {@link Component}
	 */
	public static <PROPERTY extends Nameable> EdgeConfig.Component batteryInverterWithExtendedSettings(
			final ConfigurationTarget configTarget, //
			final ResourceBundle bundle, //
			final String batteryInverterId, //
			final boolean hasEmergencyReserve, //
			final ExternalLimitationType feedInType, //
			final String modbusIdExternal, //
			final boolean shadowManagementDisabled, //
			final AppSafetyCountry safetyCountry, //
			final String feedInSetting, //
			final boolean naProtectionEnabled, //
			final String gridCode, //
			final Map<String, PROPERTY> goodWeDefs, //
			final ThrowingFunction<PROPERTY, JsonElement, OpenemsNamedException> getJsonElementOrNull //
	) throws OpenemsNamedException {
		var batteryInverterConfig = FeneconHomeComponents.getBatteryInverterConfig(hasEmergencyReserve, feedInType,
				modbusIdExternal, shadowManagementDisabled, safetyCountry, feedInSetting, naProtectionEnabled,
				gridCode);

		List<GoodWePropertiesConfig.PropertyAttributes> goodWeExtendedProperties = GoodWePropertiesConfig
				.getProperties();

		for (var propAttributes : goodWeExtendedProperties) {
			var propertyParent = goodWeDefs.get(propAttributes.name());
			var property = getJsonElementOrNull.apply(propertyParent);

			var valueForConfig = propAttributes.toConfigValue().apply(property);

			batteryInverterConfig.onlyIf(propAttributes.includeInComponentConfig().test(configTarget),
					b -> b.add(propAttributes.configName(), valueForConfig));
		}

		return new EdgeConfig.Component(batteryInverterId,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.batteryInverter0.alias"),
				"GoodWe.BatteryInverter", batteryInverterConfig.build());
	}

	/**
	 * Creates a default modbus bridge component to the battery inverter for a
	 * FENECON Commercial 92.
	 * 
	 * @param bundle   the translation bundle
	 * @param t        the current {@link ConfigurationTarget}
	 * @param modbusId the id of the modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusToBatteryInverter(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusId //
	) {
		return new EdgeConfig.Component(modbusId, translate(bundle, "App.IntegratedSystem.modbus1.alias"),
				"Bridge.Modbus.Tcp", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("ip", "172.16.0.100") //
						.addProperty("port", 502) //
						.onlyIf(t == ConfigurationTarget.ADD, b -> b//
								.addProperty("invalidateElementsAfterReadErrors", 1) //
								.addProperty("logVerbosity", "NONE"))
						.build());
	}

	/**
	 * Creates a default modbus bridge component to the grid meter for a FENECON
	 * Commercial 92.
	 * 
	 * @param bundle   the translation bundle
	 * @param t        the current {@link ConfigurationTarget}
	 * @param modbusId the id of the external modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusToGridMeter(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusId //
	) {
		return new EdgeConfig.Component(modbusId, translate(bundle, "App.IntegratedSystem.modbusToGridMeter.alias"),
				"Bridge.Modbus.Serial", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("baudRate", 9600) //
						.addProperty("databits", 8) //
						.addProperty("parity", Parity.NONE) //
						.addProperty("portName", "/dev/busUSB2") //
						.addProperty("stopbits", "ONE") //
						.onlyIf(t == ConfigurationTarget.ADD, b -> b//
								.addProperty("invalidateElementsAfterReadErrors", 1) //
								.addProperty("logVerbosity", "NONE"))
						.build());
	}

	/**
	 * Creates a default modbus bridge component to the grid meter and external
	 * meters for a FENECON Commercial 92 Cluster Master.
	 *
	 * @param bundle   the translation bundle
	 * @param t        the current {@link ConfigurationTarget}
	 * @param modbusId the id of the external modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusToGridMeterAndExternal(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusId //
	) {
		return new EdgeConfig.Component(modbusId, translate(bundle, "App.IntegratedSystem.modbus2.alias"),
				"Bridge.Modbus.Serial", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("baudRate", 9600) //
						.addProperty("databits", 8) //
						.addProperty("parity", Parity.NONE) //
						.addProperty("portName", "/dev/busUSB2") //
						.addProperty("stopbits", "ONE") //
						.onlyIf(t == ConfigurationTarget.ADD, b -> b//
								.addProperty("invalidateElementsAfterReadErrors", 1) //
								.addProperty("logVerbosity", "NONE"))
						.build());
	}

	/**
	 * Creates a default Genset component for a FENECON Commercial 50/100.
	 * 
	 * @param bundle   the translation bundle
	 * @param gensetId the id of the Genset
	 * @param modbusId the id of the modbus bridge
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef genset(//
			final ResourceBundle bundle, //
			final String gensetId, //
			final String modbusId //
	) {
		return new ComponentDef(gensetId, translate(bundle, "App.IntegratedSystem.genset.alias"), //
				"GoodWe.Genset", //
				ComponentProperties.fromJson(JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusId) //
						.build()),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a default io for the second battery used in a
	 * {@link FeneconCommercial100} system.
	 * 
	 * @param bundle   the translation bundle
	 * @param modbusId the id of the external modbus bridge
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef ioForSecondBattery(//
			final ResourceBundle bundle, //
			final String modbusId //
	) {
		return new ComponentDef("io2", translate(bundle, "App.FENECON.Commercial.100.ioForSecondBattery.alias"), //
				"IO.KMtronic.4Port", //
				ComponentProperties.fromJson(JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusId) //
						.addProperty("modbusUnitId", 2) //
						.build()),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a default sts-box component for a FENECON Commercial 50/100.
	 * 
	 * @param bundle          the translation bundle
	 * @param stsBoxId        the id of the sts-box
	 * @param modbusId        the id of the modbus bridge
	 * @param gensetId        the id of the genset, nullable
	 * @param ratedPower      the rated power
	 * @param preheatingTime  the preheating time
	 * @param runtime         the runtime
	 * @param enableCharge    should the battery charge from genset
	 * @param chargeSocStart  the charge soc start
	 * @param chargeSocEnd    the charge soc end
	 * @param maxPowerPercent the max power in percent
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef stsBox(//
			final ResourceBundle bundle, //
			final String stsBoxId, //
			final String modbusId, //
			final String gensetId, //
			final int ratedPower, //
			final int preheatingTime, //
			final int runtime, //
			final boolean enableCharge, //
			final int chargeSocStart, //
			final int chargeSocEnd, //
			final int maxPowerPercent //
	) {
		return new ComponentDef(stsBoxId, translate(bundle, "App.IntegratedSystem.stsBox.alias"), //
				"GoodWe.StsBox", //
				ComponentProperties.fromJson(JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusId) //
						.addProperty("modbusUnitId", 247) //
						.addProperty("portMultiplexingMode", gensetId != null //
								? MultiplexingMode.GENSET
								: MultiplexingMode.UNDEFINED)
						.addProperty("genset.id", gensetId != null //
								? gensetId //
								: "") //
						.addProperty("ratedPower", ratedPower) //
						.addProperty("preheatingTime", preheatingTime) //
						.addProperty("runtime", runtime) //
						.addProperty("enableCharge", enableCharge //
								? EnableDisable.ENABLE
								: EnableDisable.DISABLE) //
						.addProperty("chargeSocStart", chargeSocStart) //
						.addProperty("chargeSocEnd", chargeSocEnd) //
						.addProperty("maxPowerPercent", maxPowerPercent) //
						.build()),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a ess component for a FENECON Commercial 92 with the fault behaviour
	 * "IGNORE_BATTERY_INVERTER_ERRORS".
	 *
	 * @param bundle            the translation bundle
	 * @param essId             the id of the ess
	 * @param batteryId         the id of the battery
	 * @param batteryInverterId the id of the battery inverter
	 * @param essProtection     the ESS protection mode
	 * @return the {@link Component}
	 */
	public static ComponentDef essWithForceEssFaultBehaviour(//
			final ResourceBundle bundle, //
			final String essId, //
			final String batteryId, //
			final String batteryInverterId, //
			final String essProtection //
	) {
		return ComponentDef.from(FeneconHomeComponents.ess(bundle, essId, batteryId, batteryInverterId))
				.withAdditionalProperties(new ComponentProperties(List.of(//
						ComponentProperties.Property.of("essFaultBehaviour") //
								.withValue("IGNORE_BATTERY_INVERTER_ERRORS") //
								.withForceUpdate(true), //
						ComponentProperties.Property.of("essProtection") //
								.withValue(essProtection) //
								.withForceUpdate(true))));
	}

	/**
	 * Creates a default gridMeter dependency for a FENECON Commercial 92.
	 *
	 * @param bundle the translation bundle
	 * @param target the configuration target
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration gridMeter(//
			final ResourceBundle bundle, //
			final ConfigurationTarget target //
	) {
		return gridMeterBase(bundle, target);
	}

	/**
	 * Creates a default gridMeter dependency for a FENECON Commercial 92.
	 * 
	 * @param bundle      the translation bundle
	 * @param gridMeterId the id of the grid meter
	 * @param modbusId    the id of the modbus bridge
	 * @param target      the configuration target
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration gridMeterWithOldDependency(//
			final ResourceBundle bundle, //
			final String gridMeterId, //
			final String modbusId, //
			final ConfigurationTarget target //
	) {
		return gridMeterBase(//
				bundle, //
				target, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.Meter.Kdk") //
						.setAlias(translate(bundle, "App.Meter.gridMeter")) //
						.setProperties(JsonUtils.buildJsonObject() //
								.addProperty(KdkMeter.Property.METER_ID.name(), gridMeterId) //
								.addProperty(KdkMeter.Property.MODBUS_ID.name(), modbusId) //
								.addProperty(KdkMeter.Property.MODBUS_UNIT_ID.name(), 5) //
								.addProperty(KdkMeter.Property.TYPE.name(), MeterType.GRID) //
								.build()) //
						.build());
	}

	private static DependencyDeclaration gridMeterBase(//
			final ResourceBundle bundle, //
			final ConfigurationTarget target, //
			final DependencyDeclaration.AppDependencyConfig... extraAppConfigs //
	) {
		var configs = Stream.concat(//
				Arrays.stream(getGridMeterAppConfigs(bundle)), //
				Arrays.stream(extraAppConfigs)) //
				.toArray(DependencyDeclaration.AppDependencyConfig[]::new);

		return new DependencyDeclaration("GRID_METER", //
				target == ConfigurationTarget.ADD //
						? DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING //
						: DependencyDeclaration.CreatePolicy.NEVER, //
				DependencyDeclaration.UpdatePolicy.ALWAYS, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.ALLOWED, //
				configs);
	}

	private static DependencyDeclaration.AppDependencyConfig[] getGridMeterAppConfigs(//
			final ResourceBundle bundle //
	) {
		return new DependencyDeclaration.AppDependencyConfig[] { //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.GridMeter.Kdk") //
						.setAlias(translate(bundle, "App.Meter.gridMeter")) //
						.setProperties(JsonUtils.buildJsonObject() //
								.build()) //
						.build(),
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.GridMeter.Janitza") //
						.setAlias(translate(bundle, "App.Meter.gridMeter")) //
						.setProperties(JsonUtils.buildJsonObject() //
								.build()) //
						.build() //
		};
	}

	private FeneconCommercialComponents() {
	}
}
