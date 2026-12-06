package io.openems.edge.app.integratedsystem;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.types.EdgeConfig;
import io.openems.common.types.EdgeConfig.Component;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.enums.AppSafetyCountry;
import io.openems.edge.app.enums.ExternalLimitationType;
import io.openems.edge.app.enums.Parity;
import io.openems.edge.app.ess.AppSohCycle;
import io.openems.edge.app.ess.Limiter14a;
import io.openems.edge.app.ess.PrepareBatteryExtension;
import io.openems.edge.app.hardware.IoGpio;
import io.openems.edge.app.hardware.MasterBox2v0;
import io.openems.edge.app.openemshardware.TechbaseCm4sGen2;
import io.openems.edge.app.openemshardware.TechbaseCm4sGen3;
import io.openems.edge.app.pvselfconsumption.GridOptimizedCharge;
import io.openems.edge.app.pvselfconsumption.SelfConsumptionOptimization;
import io.openems.edge.core.appmanager.AppManagerUtil;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.OpenemsAppCategory;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.TranslationUtil;
import io.openems.edge.core.appmanager.dependency.DependencyDeclaration;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties;
import io.openems.edge.core.appmanager.dependency.aggregatetask.SchedulerByCentralOrderConfiguration;

public final class FeneconHomeComponents {
	/**
	 * Creates a default battery component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param batteryId        the id of the battery
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component battery(//
			final ResourceBundle bundle, //
			final String batteryId, //
			final String modbusIdInternal //
	) {
		return battery(bundle, batteryId, modbusIdInternal, "AUTO");
	}

	/**
	 * Creates a default battery component for a FENECON Home.
	 * 
	 * @param deviceHardware   the device hardware; used to determine the correct
	 *                         startup relay for the battery component
	 * @param bundle           the translation bundle
	 * @param batteryId        the id of the battery
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component battery(//
			final OpenemsAppInstance deviceHardware, //
			final ResourceBundle bundle, //
			final String batteryId, //
			final String modbusIdInternal //
	) {
		if (deviceHardware == null) {
			return battery(bundle, batteryId, modbusIdInternal);
		}

		return deviceHardware.appId.equals(TechbaseCm4sGen3.APPID) //
				? battery(bundle, batteryId, modbusIdInternal, "AUTO", "io0/Relay6")
				: battery(bundle, batteryId, modbusIdInternal);
	}

	/**
	 * Creates a default battery component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param batteryId        the id of the battery
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @param batteryStartStop the startStop target of the bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component battery(//
			final ResourceBundle bundle, //
			final String batteryId, //
			final String modbusIdInternal, //
			final String batteryStartStop //
	) {
		return battery(bundle, batteryId, modbusIdInternal, batteryStartStop, "io0/Relay4");
	}

	/**
	 * Creates a default battery component for a FENECON Home or Commercial.
	 *
	 * @param bundle              the translation bundle
	 * @param batteryId           the id of the battery
	 * @param modbusIdInternal    the id of the internal modbus bridge
	 * @param batteryStartStop    the startStop target of the bridge
	 * @param batteryStartUpRelay the start up relay of the battery
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component battery(//
			final ResourceBundle bundle, //
			final String batteryId, //
			final String modbusIdInternal, //
			final String batteryStartStop, //
			final String batteryStartUpRelay //
	) {
		return new EdgeConfig.Component(batteryId,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.battery0.alias"), "Battery.Fenecon.Home", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("batteryStartUpRelay", batteryStartUpRelay) //
						.addProperty("modbus.id", modbusIdInternal) //
						.addProperty("modbusUnitId", 1) //
						.addProperty("startStop", batteryStartStop) //
						.build());
	}

	/**
	 * Creates a default battery component for a FENECON Home.
	 * 
	 * @param deviceHardware   the device hardware; used to determine the correct
	 *                         startup relay for the battery component
	 * @param bundle           the translation bundle
	 * @param batteryId        the id of the battery
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @param batteryStartStop the startStop target of the bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component battery(//
			final OpenemsAppInstance deviceHardware, //
			final ResourceBundle bundle, //
			final String batteryId, //
			final String modbusIdInternal, //
			final String batteryStartStop //
	) {
		if (deviceHardware == null) {
			return battery(bundle, batteryId, modbusIdInternal, batteryStartStop);
		}
		return deviceHardware.appId.equals(TechbaseCm4sGen3.APPID) //
				? battery(bundle, batteryId, modbusIdInternal, batteryStartStop, "io0/Relay6")
				: battery(bundle, batteryId, modbusIdInternal, batteryStartStop, "io0/Relay4");
	}

	/**
	 * Creates a default battery inverter component for a FENECON Home.
	 *
	 * @param bundle                   the translation bundle
	 * @param batteryInverterId        the id of the battery inverter
	 * @param hasEmergencyReserve      if the system has emergency reserve enabled
	 * @param feedInType               the {@link ExternalLimitationType}
	 * @param modbusIdExternal         the id of the external modbus bridge
	 * @param shadowManagementDisabled if shadowmanagement is disabled
	 * @param safetyCountry            the {@link AppSafetyCountry}
	 * @param feedInSetting            the feedInSetting
	 * @param naProtectionEnabled      if NA-protection is enabled
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component batteryInverter(//
			final ResourceBundle bundle, //
			final String batteryInverterId, //
			final boolean hasEmergencyReserve, //
			final ExternalLimitationType feedInType, //
			final String modbusIdExternal, //
			final boolean shadowManagementDisabled, //
			final AppSafetyCountry safetyCountry, //
			final String feedInSetting, //
			final boolean naProtectionEnabled //
	) {
		return batteryInverter(bundle, batteryInverterId, hasEmergencyReserve, feedInType, modbusIdExternal,
				shadowManagementDisabled, safetyCountry, feedInSetting, naProtectionEnabled, null);
	}

	/**
	 * Creates a default battery inverter component for a FENECON Home.
	 *
	 * @param bundle                   the translation bundle
	 * @param batteryInverterId        the id of the battery inverter
	 * @param hasEmergencyReserve      if the system has emergency reserve enabled
	 * @param feedInType               the {@link ExternalLimitationType}
	 * @param modbusIdExternal         the id of the external modbus bridge
	 * @param shadowManagementDisabled if shadowmanagement is disabled
	 * @param safetyCountry            the {@link AppSafetyCountry}
	 * @param feedInSetting            the feedInSetting
	 * @param naProtectionEnabled      if NA-protection is enabled
	 * @param gridCode                 the grid code
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component batteryInverter(//
			final ResourceBundle bundle, //
			final String batteryInverterId, //
			final boolean hasEmergencyReserve, //
			final ExternalLimitationType feedInType, //
			final String modbusIdExternal, //
			final boolean shadowManagementDisabled, //
			final AppSafetyCountry safetyCountry, //
			final String feedInSetting, //
			final boolean naProtectionEnabled, //
			final String gridCode //
	) {
		return new EdgeConfig.Component(batteryInverterId,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.batteryInverter0.alias"),
				"GoodWe.BatteryInverter", getBatteryInverterConfig(hasEmergencyReserve, feedInType, modbusIdExternal,
						shadowManagementDisabled, safetyCountry, feedInSetting, naProtectionEnabled, gridCode).build());
	}

	/**
	 * Creates a default ess component for a FENECON Home.
	 *
	 * @param bundle            the translation bundle
	 * @param essId             the id of the ess
	 * @param batteryId         the id of the battery
	 * @param batteryInverterId the id of the battery inverter
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component ess(//
			final ResourceBundle bundle, //
			final String essId, //
			final String batteryId, //
			final String batteryInverterId //
	) {
		return new EdgeConfig.Component(essId,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.ess0.alias"),
				"Ess.Generic.ManagedSymmetric", JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("battery.id", batteryId) //
						.addProperty("batteryInverter.id", batteryInverterId) //
						.addProperty("startStop", "START") //
						.build());
	}

	/**
	 * Creates a default io component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component io(//
			final ResourceBundle bundle, //
			final String modbusIdInternal //
	) {
		return new EdgeConfig.Component("io0", TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.io0.alias"),
				"IO.KMtronic", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusIdInternal) //
						.addProperty("modbusUnitId", 2) //
						.build());
	}

	/**
	 * Creates a battery depending on the deviceHardware with different startup
	 * relay and an io if the installed hardware isn't a TechbaseCm4sGen3.
	 *
	 * @param bundle           the translation bundle
	 * @param deviceHardware   the device hardware; used to determine the correct
	 *                         startup relay for the battery component and if the io
	 *                         should be installed
	 * @param batteryId        the battery id
	 * @param modbusIdInternal the internal modbus id
	 * @return a {@link List} of {@link Component}
	 */
	public static List<Component> batteryAndIo(//
			final ResourceBundle bundle, //
			final OpenemsAppInstance deviceHardware, //
			final String batteryId, //
			final String modbusIdInternal //
	) {
		var result = new ArrayList<Component>();
		result.add(battery(deviceHardware, bundle, batteryId, modbusIdInternal));
		if (!isHardwareInstalledForMasterBox(deviceHardware)) {
			result.add(io(bundle, modbusIdInternal));
		}
		return result;
	}

	/**
	 * Creates a battery depending on the deviceHardware with different startup
	 * relay and an io if the installed hardware isn't a TechbaseCm4sGen3.
	 *
	 * @param bundle           the translation bundle
	 * @param deviceHardware   the device hardware; used to determine the correct
	 *                         startup relay for the battery component and if the io
	 *                         should be installed
	 * @param batteryId        the battery id
	 * @param modbusIdInternal the internal modbus id
	 * @param batteryStartStop the startStop target of the bridge
	 * @return a {@link List} of {@link Component}
	 */
	public static List<Component> batteryAndIo(//
			final ResourceBundle bundle, //
			final OpenemsAppInstance deviceHardware, //
			final String batteryId, //
			final String modbusIdInternal, //
			final String batteryStartStop //
	) {
		var result = new ArrayList<Component>();
		result.add(battery(deviceHardware, bundle, batteryId, modbusIdInternal, batteryStartStop));
		if (!isHardwareInstalledForMasterBox(deviceHardware)) {
			result.add(io(bundle, modbusIdInternal));
		}
		return result;
	}

	/**
	 * Creates a default grid meter component for a FENECON Home.
	 *
	 * @param bundle            the translation bundle
	 * @param gridMeterId       the id of the grid meter
	 * @param modbusIdExternal  the id of the external modbus bridge
	 * @param gridMeterCategory the type of the Grid-Meter
	 * @param ctRatioFirst      the first value of the CT-Ratio
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component gridMeter(//
			final ResourceBundle bundle, //
			final String gridMeterId, //
			final String modbusIdExternal, //
			final GoodWeGridMeterCategory gridMeterCategory, //
			final Integer ctRatioFirst //
	) {
		return new EdgeConfig.Component(gridMeterId, //
				TranslationUtil.getTranslation(bundle, "gridMeterId.label"), "GoodWe.Grid-Meter", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusIdExternal) //
						.addProperty("modbusUnitId", 247) //
						.addProperty("goodWeMeterCategory", gridMeterCategory) //
						.onlyIf(gridMeterCategory == GoodWeGridMeterCategory.COMMERCIAL_METER, t -> {
							t.addProperty("externalMeterRatioValueA", ctRatioFirst);
							t.addProperty("externalMeterRatioValueB", 5 /* Default to 5 A */);
						}) //
						.build());
	}

	/**
	 * Creates a default internal modbus component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param t                the current {@link ConfigurationTarget}
	 * @param modbusIdInternal the id of the internal modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusInternal(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusIdInternal //
	) {
		return new EdgeConfig.Component(modbusIdInternal,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.modbusToBattery.alias"),
				"Bridge.Modbus.Serial", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("baudRate", 19200) //
						.addProperty("databits", 8) //
						.addProperty("parity", Parity.NONE) //
						.addProperty("portName", "/dev/busUSB1") //
						.addProperty("stopbits", "ONE") //
						.onlyIf(t == ConfigurationTarget.ADD, b -> b.addProperty("invalidateElementsAfterReadErrors", 1) //
								.addProperty("logVerbosity", "NONE"))
						.build());
	}

	/**
	 * Creates a default external modbus component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param t                the current {@link ConfigurationTarget}
	 * @param modbusIdExternal the id of the external modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusExternal(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusIdExternal //
	) {
		return new EdgeConfig.Component(modbusIdExternal,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.modbus1.alias"), "Bridge.Modbus.Serial", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("baudRate", 9600) //
						.addProperty("databits", 8) //
						.addProperty("parity", Parity.NONE) //
						.addProperty("portName", "/dev/busUSB2") //
						.addProperty("stopbits", "ONE") //
						.onlyIf(t == ConfigurationTarget.ADD, b -> b.addProperty("invalidateElementsAfterReadErrors", 1) //
								.addProperty("logVerbosity", "NONE"))
						.build());
	}

	/**
	 * Creates a default external modbus component for external meters for a FENECON
	 * Home.
	 *
	 * @param bundle           the translation bundle
	 * @param t                the current {@link ConfigurationTarget}
	 * @param modbusIdExternal the id of the external modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusForExternalMeters(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusIdExternal //
	) {
		return modbusForExternalMeters(bundle, t, modbusIdExternal, null);
	}

	/**
	 * Creates a default external modbus component for external meters for a FENECON
	 * Home.
	 *
	 * @param bundle           the translation bundle
	 * @param t                the current {@link ConfigurationTarget}
	 * @param modbusIdExternal the id of the external modbus bridge
	 * @param deviceHardware   the current device hardware; can be null if not
	 *                         available or needed
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component modbusForExternalMeters(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String modbusIdExternal, //
			final OpenemsAppInstance deviceHardware //
	) {
		final var portName = isHardwareGen2OrGen3(deviceHardware) //
				? "/dev/busUSB3" //
				: "/dev/bus0";

		return new EdgeConfig.Component(modbusIdExternal,
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.modbus2.alias"), "Bridge.Modbus.Serial", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("baudRate", 9600) //
						.addProperty("databits", 8) //
						.addProperty("parity", Parity.NONE) //
						.addProperty("portName", portName) //
						.addProperty("stopbits", "ONE") //
						.onlyIf(t == ConfigurationTarget.ADD, b -> {
							b.addProperty("invalidateElementsAfterReadErrors", 1) //
									.addProperty("logVerbosity", "NONE");
						}).build());
	}

	/**
	 * Creates a default ctrlEssSurplusFeedToGrid component for a FENECON Home.
	 *
	 * @param bundle the translation bundle
	 * @param essId  the id of the ess
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component ctrlEssSurplusFeedToGrid(//
			final ResourceBundle bundle, //
			final String essId //
	) {
		return new EdgeConfig.Component("ctrlEssSurplusFeedToGrid0",
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.ctrlEssSurplusFeedToGrid0.alias"),
				"Controller.Ess.Hybrid.Surplus-Feed-To-Grid", JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("ess.id", essId) //
						.build());
	}

	/**
	 * Creates a default power component for a FENECON Home.
	 *
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component power() {
		return new EdgeConfig.Component("_power", "", "Ess.Power", JsonUtils.buildJsonObject() //
				.addProperty("enablePid", false) //
				.build());
	}

	/**
	 * Creates a default power component for a FENECON Home.
	 *
	 * @param enablePidPriority the priority of the PID controller for not being
	 *                          enabled
	 * @return the {@link ComponentDef}
	 */
	public static ComponentDef power(int enablePidPriority) {
		return new ComponentDef("_power", "", "Ess.Power", new ComponentProperties(List.of(//
				ComponentProperties.Property.of("enablePid") //
						.withValue(false) //
						.withPriority(enablePidPriority))),
				ComponentDef.Configuration.defaultConfig());
	}

	/**
	 * Creates a default emergency meter component for a FENECON Home.
	 *
	 * @param bundle           the translation bundle
	 * @param modbusIdExternal the id of the external modbus bridge
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component emergencyMeter(//
			final ResourceBundle bundle, //
			final String modbusIdExternal //
	) {
		return new EdgeConfig.Component("meter2",
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.emergencyMeter.alias"),
				"GoodWe.EmergencyPowerMeter", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("modbus.id", modbusIdExternal) //
						.addProperty("modbusUnitId", 247) //
						.build());
	}

	/**
	 * Creates a default ctrlEmergencyCapacityReserve component for a FENECON Home.
	 *
	 * @param bundle                  the translation bundle
	 * @param t                       the current {@link ConfigurationTarget}
	 * @param essId                   the id of the ess
	 * @param emergencyReserveEnabled if emergency reserve is enabled
	 * @param emergencyReserveSoc     the emergency reserve soc
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component ctrlEmergencyCapacityReserve(//
			final ResourceBundle bundle, //
			final ConfigurationTarget t, //
			final String essId, //
			final boolean emergencyReserveEnabled, //
			final int emergencyReserveSoc //
	) {
		return new EdgeConfig.Component("ctrlEmergencyCapacityReserve0",
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.ctrlEmergencyCapacityReserve0.alias"),
				"Controller.Ess.EmergencyCapacityReserve", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("ess.id", essId) //
						.onlyIf(t != ConfigurationTarget.VALIDATE,
								b -> b.addProperty("isReserveSocEnabled", emergencyReserveEnabled)) //
						.onlyIf(t != ConfigurationTarget.VALIDATE,
								b -> b.addProperty("reserveSoc", emergencyReserveSoc)) //
						.build());
	}

	/**
	 * Creates a default charger component for a FENECON Home.
	 *
	 * @param chargerId         the id of the charger
	 * @param chargerAlias      the alias of the charger
	 * @param batteryInverterId the id of the battery inverter
	 * @param i                 the index of the pv-port
	 * @return the {@link Component}
	 */
	// @Deprecated(since = "2024.2.2", forRemoval = true)
	public static EdgeConfig.Component chargerOld(//
			final String chargerId, //
			final String chargerAlias, //
			final String batteryInverterId, //
			final int i //
	) {
		return new EdgeConfig.Component(chargerId, chargerAlias, //
				"GoodWe.Charger.Two-String", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("essOrBatteryInverter.id", batteryInverterId) //
						.addProperty("pvPort", "PV_" + (i + 1)) //
						.build());
	}

	/**
	 * Creates a default charger component for a FENECON Home 20/30.
	 *
	 * @param chargerId         the id of the charger
	 * @param chargerAlias      the alias of the charger
	 * @param batteryInverterId the id of the battery inverter
	 * @param mpptPort          the zero-based index of the mppt-port
	 * @return the {@link Component}
	 */
	public static EdgeConfig.Component charger(//
			final String chargerId, //
			final String chargerAlias, //
			final String batteryInverterId, //
			final int mpptPort //
	) {
		return new EdgeConfig.Component(chargerId, chargerAlias, //
				"GoodWe.Charger.Mppt.Two-String", //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("essOrBatteryInverter.id", batteryInverterId) //
						.addProperty("mpptPort", "MPPT_" + (mpptPort + 1)) //
						.build());
	}

	/**
	 * Creates a goodwe charger component for a FENECON Home Gen2.
	 *
	 * @param chargerId         the id of the charger
	 * @param pvNumber          the string number of the charger
	 * @param alias             the alias for the charger
	 * @param modbusIdExternal  the id of the modbus external
	 * @param batteryInverterId the battery inver id
	 * @return the component
	 */
	public static EdgeConfig.Component chargerPv(String chargerId, int pvNumber, String alias,
			final String modbusIdExternal, final String batteryInverterId) {
		return new EdgeConfig.Component(chargerId, alias, "GoodWe.Charger-PV" + pvNumber, //
				JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("essOrBatteryInverter.id", batteryInverterId) //
						.addProperty("modbus.id", modbusIdExternal) //
						.addProperty("modbusUnitId", 247) //
						.build());
	}

	/**
	 * Creates a dynamic rippleControlReceiver component for a FENECON Home.
	 *
	 * @param bundle the translation bundle
	 * @param ioId   the id of the io component
	 * @return the {@link Component}
	 * @throws OpenemsException when the io id is not provided
	 */
	public static EdgeConfig.Component dynamicRippleControlReceiverComponent(//
			final ResourceBundle bundle, //
			final String ioId //
	) throws OpenemsException {
		if (ioId == null) {
			throw new OpenemsException("Cannot create dynamic ripple control receiver without a valid IO id.");
		}
		return new EdgeConfig.Component("ctrlEssRippleControlReceiver0",
				TranslationUtil.getTranslation(bundle, "App.IntegratedSystem.dynamicRippleControlReceiver.alias"),
				"Controller.Ess.RippleControlReceiver", JsonUtils.buildJsonObject() //
						.addProperty("enabled", true) //
						.addProperty("inputChannelAddress1", ioId + "/DigitalInput2") //
						.addProperty("inputChannelAddress2", ioId + "/DigitalInput3") //
						.addProperty("inputChannelAddress3", ioId + "/DigitalInput4") //
						.build());
	}

	/**
	 * Creates a dynamic rippleControlReceiver scheduler config for a FENECON Home.
	 * 
	 * @param appId the id of the calling app
	 * @return the {@link SchedulerByCentralOrderConfiguration.SchedulerComponent}
	 */
	public static SchedulerByCentralOrderConfiguration.SchedulerComponent dynamicRippleControlReceiverScheduler(
			final String appId //
	) {
		return new SchedulerByCentralOrderConfiguration.SchedulerComponent("ctrlEssRippleControlReceiver0",
				"Controller.Ess.RippleControlReceiver", appId);
	}

	/**
	 * Creates a default gridOptimizedCharge dependency for a FENECON Home.
	 *
	 * @param t the {@link ConfigurationTarget}
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration gridOptimizedCharge(ConfigurationTarget t) {
		return new DependencyDeclaration("GRID_OPTIMIZED_CHARGE", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.ALWAYS, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.PvSelfConsumption.GridOptimizedCharge") //
						.setProperties(JsonUtils.buildJsonObject() //
								.onlyIf(t == ConfigurationTarget.ADD, //
										j -> j.addProperty(GridOptimizedCharge.Property.MODE.name(), "AUTOMATIC")) //
								.build())
						.build());
	}

	/**
	 * Creates a default stateLED dependency for a FENECON Home.
	 * 
	 * @param ioId the id of the io component
	 * 
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration stateLed(String ioId) {

		return new DependencyDeclaration("STATE_LED", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.IF_MINE, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.System.Fenecon.Home") //
						.setInitialProperties(JsonUtils.buildJsonObject() //
								.addProperty(SystemFeneconHome.Property.RELAY_ID.name(), ioId) //
								.addProperty(SystemFeneconHome.Property.LED_ORDER.name(), "DEFAULT_RED_BLUE_GREEN") //
								.build())
						.build());
	}

	/**
	 * Creates a default selfConsumptionOptimization dependency for a FENECON Home.
	 *
	 * @param t           the {@link ConfigurationTarget}
	 * @param essId       the id of the ess
	 * @param gridMeterId the id of the grid meter
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration selfConsumptionOptimization(//
			final ConfigurationTarget t, //
			final String essId, //
			final String gridMeterId //
	) {
		return selfConsumptionOptimization(t, essId, gridMeterId,
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED);
	}

	/**
	 * Creates a default gridOptimizedCharge dependency for a FENECON Home.
	 *
	 * @param t            the {@link ConfigurationTarget}
	 * @param essId        the id of the ess
	 * @param gridMeterId  the id of the grid meter
	 * @param deletePolicy the {@link DependencyDeclaration.DependencyDeletePolicy}
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration selfConsumptionOptimization(//
			final ConfigurationTarget t, //
			final String essId, //
			final String gridMeterId, //
			final DependencyDeclaration.DependencyDeletePolicy deletePolicy //
	) {
		return new DependencyDeclaration("SELF_CONSUMPTION_OPTIMIZATION", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.NEVER, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				deletePolicy, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.PvSelfConsumption.SelfConsumptionOptimization") //
						.setProperties(JsonUtils.buildJsonObject() //
								.addProperty(SelfConsumptionOptimization.Property.ESS_ID.name(), essId) //
								.addProperty(SelfConsumptionOptimization.Property.METER_ID.name(), gridMeterId) //
								.build())
						.build());
	}

	/**
	 * Creates a deinstallable selfConsumptionOptimization dependency for a FENECON
	 * Home.
	 *
	 * @param t           the {@link ConfigurationTarget}
	 * @param essId       the id of the ess
	 * @param gridMeterId the id of the grid meter
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration deinstallableSelfConsumptionOptimization(//
			final ConfigurationTarget t, //
			final String essId, //
			final String gridMeterId //
	) {
		if (t == ConfigurationTarget.ADD) {
			return selfConsumptionOptimization(t, essId, gridMeterId,
					DependencyDeclaration.DependencyDeletePolicy.ALLOWED);
		} else {
			return selfConsumptionOptimization(t, essId, gridMeterId,
					DependencyDeclaration.DependencyDeletePolicy.ALLOWED) //
					.withCreatePolicy(DependencyDeclaration.CreatePolicy.NEVER);
		}
	}

	/**
	 * Creates a default prepareBatteryExtension dependency for a FENECON Home.
	 *
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration prepareBatteryExtension() {
		return new DependencyDeclaration("PREPARE_BATTERY_EXTENSION", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.NEVER, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.Ess.PrepareBatteryExtension") //
						.setProperties(JsonUtils.buildJsonObject() //
								.addProperty(PrepareBatteryExtension.Property.TARGET_SOC.name(), 30) //
								.build())
						.build());
	}

	/**
	 * Creates a default SoH Cycle dependency for a FENECON Home.
	 *
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration sohCycle() {
		return new DependencyDeclaration("ESS_SOH_CYCLE", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.NEVER, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId(AppSohCycle.APP_ESS_SOH_CYCLE) //
						.setProperties(JsonUtils.buildJsonObject() //
								.addProperty(AppSohCycle.Property.ESS_ID.name(), "ess0") //
								.build())
						.build());
	}

	/**
	 * Creates a default essLimiter14a dependency for a FENECON Home.
	 *
	 * @param deviceHardware the hardware app which is installed
	 * @param ioId           the id of the input component
	 * @return the {@link DependencyDeclaration}
	 * @throws OpenemsException on error
	 */
	public static DependencyDeclaration essLimiter14a(//
			final OpenemsAppInstance deviceHardware, //
			final String ioId //
	) throws OpenemsException {
		if (!isLimiter14aCompatible(deviceHardware)) {
			throw new OpenemsException("Hardware '" + deviceHardware.appId + "' not supported for ess limiter 14a.");
		}
		if (ioId == null) {
			throw new OpenemsException("Cannot create Limiter14a dependency without a valid IO id.");
		}
		return new DependencyDeclaration("ESS_LIMITER_14A", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.NEVER, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.Ess.Limiter14a") //
						.setProperties(JsonUtils.buildJsonObject() //
								.addProperty(Limiter14a.Property.ESS_ID.name(), "ess0") //
								.addProperty(Limiter14a.Property.INPUT_CHANNEL_ADDRESS.name(), ioId + "/DigitalInput1") //
								.build()) //
						.build());
	}

	/**
	 * Creates a default essLimiter14a dependency for a FENECON Home which can be
	 * different depending on the hardware type.
	 *
	 * @param appManagerUtil the {@link AppManagerUtil} to get the hardware type
	 * @return the {@link DependencyDeclaration} of the specific hardware or null if
	 *         not specified for the current hardware
	 * @throws OpenemsNamedException on error
	 */
	public static DependencyDeclaration essLimiter14aToHardware(AppManagerUtil appManagerUtil)
			throws OpenemsNamedException {
		final var deviceHardware = appManagerUtil
				.getFirstInstantiatedAppByCategories(OpenemsAppCategory.OPENEMS_DEVICE_HARDWARE);
		return essLimiter14aToHardware(appManagerUtil, deviceHardware);
	}

	/**
	 * Creates a default essLimiter14a dependency for a FENECON Home which can be
	 * different depending on the hardware type.
	 *
	 * @param appManagerUtil the {@link AppManagerUtil} to get the hardware type
	 * @param deviceHardware the hardware app which is installed
	 * @return the {@link DependencyDeclaration} of the specific hardware or null if
	 *         not specified for the current hardware
	 * @throws OpenemsNamedException on error
	 */
	public static DependencyDeclaration essLimiter14aToHardware(//
			AppManagerUtil appManagerUtil, //
			OpenemsAppInstance deviceHardware //
	) throws OpenemsNamedException {
		return essLimiter14a(deviceHardware, getGpioId(appManagerUtil, deviceHardware));
	}

	/**
	 * Gets the gpio id of the provided hardware or throws an error if not
	 * supported.
	 *
	 * @param appManagerUtil the {@link AppManagerUtil} to get the hardware type
	 * @param deviceHardware the hardware app which is installed
	 * @return the {@link DependencyDeclaration} of the specific hardware or null if
	 *         not specified for the current hardware
	 * @throws OpenemsNamedException on error
	 */
	public static String getGpioId(//
			AppManagerUtil appManagerUtil, //
			OpenemsAppInstance deviceHardware //
	) throws OpenemsNamedException {
		if (deviceHardware == null) {
			return null;
		}

		for (var dependency : deviceHardware.dependencies) {
			if (!"IO_GPIO".equals(dependency.key)) {
				continue;
			}
			final var instance = appManagerUtil.findInstanceByIdOrError(dependency.instanceId);
			return instance.properties.get(IoGpio.Property.IO_ID.name()).getAsString();
		}
		return null;
	}

	/**
	 * Checks if the provided id of the app is compatible with the
	 * {@link Limiter14a}.
	 *
	 * @param hardwareInstance the current installed hardware instance; nullable
	 * @return true if there is a default relay for it; else false
	 */
	public static final boolean isLimiter14aCompatible(OpenemsAppInstance hardwareInstance) {
		return isHardwareRelayInstalled(hardwareInstance);
	}

	/**
	 * Checks if the provided id of the app is compatible with the
	 * {@link SystemFeneconHome}.
	 *
	 * @param hardwareInstance the current installed hardware instance; nullable
	 * @return true if there is a default relay for it; else false
	 */
	public static final boolean isStateLedCompatible(OpenemsAppInstance hardwareInstance) {
		return isHardwareRelayInstalled(hardwareInstance);
	}

	/**
	 * Checks if the current installed hardware instance has a relay installed.
	 *
	 * @param hardwareInstance the current installed hardware instance; nullable
	 * @return true if there is a default relay for it; else false
	 */
	private static final boolean isHardwareRelayInstalled(OpenemsAppInstance hardwareInstance) {
		if (hardwareInstance == null) {
			return false;
		}
		return switch (hardwareInstance.appId) {
		case "App.OpenemsHardware.CM3", "App.OpenemsHardware.CM4", "App.OpenemsHardware.CM4S",
				"App.OpenemsHardware.CM4S.Gen2", "App.OpenemsHardware.CM4S.Gen3" ->
			true;
		default -> false;
		};
	}

	/**
	 * Checks if the current installed hardware instance is compatible with the
	 * {@link MasterBox2v0}.
	 * 
	 * @param deviceHardware the current installed hardware instance
	 * @return true if the hardware is compatible with the {@link MasterBox2v0};
	 *         else false
	 */
	public static final boolean isHardwareInstalledForMasterBox(OpenemsAppInstance deviceHardware) {
		if (deviceHardware == null) {
			return false;
		}
		return deviceHardware.appId.equals(TechbaseCm4sGen3.APPID);
	}

	/**
	 * Creates a default predictionDefault dependency for a FENECON Home.
	 *
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration predictionDefault() {
		return new DependencyDeclaration("PREDICTION_DEFAULT", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.ALWAYS, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create()//
						.setAppId("App.Prediction.Default")//
						.build());
	}

	/**
	 * Creates a default predictionUnmanagedConsumption dependency for a FENECON
	 * Home.
	 *
	 * @return the {@link DependencyDeclaration}
	 */
	public static DependencyDeclaration predictionUnmanagedConsumption() {
		return new DependencyDeclaration("PREDICTION_UNMANAGED_CONSUMPTION", //
				DependencyDeclaration.CreatePolicy.IF_NOT_EXISTING, //
				DependencyDeclaration.UpdatePolicy.ALWAYS, //
				DependencyDeclaration.DeletePolicy.IF_MINE, //
				DependencyDeclaration.DependencyUpdatePolicy.ALLOW_ONLY_UNCONFIGURED_PROPERTIES, //
				DependencyDeclaration.DependencyDeletePolicy.NOT_ALLOWED, //
				DependencyDeclaration.AppDependencyConfig.create() //
						.setAppId("App.Prediction.UnmanagedConsumption") //
						.build());
	}

	/**
	 * Gets the config of the GoodWe battery inverter as a {@link JsonObject}.
	 * 
	 * @param hasEmergencyReserve      if the system has emergency reserve enabled
	 * @param feedInType               the {@link ExternalLimitationType}
	 * @param modbusIdExternal         the id of the external modbus bridge
	 * @param shadowManagementDisabled if shadowmanagement is disabled
	 * @param safetyCountry            the {@link AppSafetyCountry}
	 * @param feedInSetting            the feedInSetting
	 * @param naProtectionEnabled      if NA-protection is enabled
	 * @param gridCode                 the grid code
	 * @return the {@link JsonUtils.JsonObjectBuilder}
	 */
	public static JsonUtils.JsonObjectBuilder getBatteryInverterConfig(final boolean hasEmergencyReserve, //
			final ExternalLimitationType feedInType, //
			final String modbusIdExternal, //
			final boolean shadowManagementDisabled, //
			final AppSafetyCountry safetyCountry, //
			final String feedInSetting, //
			final boolean naProtectionEnabled, //
			final String gridCode) {
		return JsonUtils.buildJsonObject() //
				.addProperty("enabled", true) //
				.addProperty("backupEnable", //
						hasEmergencyReserve ? "ENABLE" : "DISABLE") //
				.addProperty("controlMode", "SMART") //
				// Value got migrated to Meta#maximumGridFeedInLimit
				.addProperty("feedPowerPara", -1) //
				.addProperty("modbus.id", modbusIdExternal) //
				.addProperty("modbusUnitId", 247) //
				.addProperty("mpptForShadowEnable", shadowManagementDisabled ? "DISABLE" : "ENABLE") //
				.addProperty("safetyCountry", safetyCountry.goodWeValue) //
				.addProperty("setfeedInPowerSettings", feedInSetting) //
				.addProperty("rcrEnable",
						feedInType == ExternalLimitationType.EXTERNAL_LIMITATION
								|| feedInType == ExternalLimitationType.DYNAMIC_AND_EXTERNAL_LIMITATION ? "ENABLE"
										: "DISABLE") //
				.addProperty("naProtectionEnable", naProtectionEnabled ? "ENABLE" : "DISABLE") //
				.addPropertyIfNotNull("gridCode", gridCode);
	}

	private FeneconHomeComponents() {
	}

	/**
	 * Checks if the provided device hardware is a TechbaseCm4sGen2 or
	 * TechbaseCm4sGen3.
	 * 
	 * @param deviceHardware the device hardware
	 * @return true if the device hardware is a TechbaseCm4sGen2 or
	 *         TechbaseCm4sGen3; else false
	 */
	public static boolean isHardwareGen2OrGen3(OpenemsAppInstance deviceHardware) {
		if (deviceHardware == null) {
			return false;
		}
		return deviceHardware.appId.equals(TechbaseCm4sGen2.APPID)
				|| deviceHardware.appId.equals(TechbaseCm4sGen3.APPID);
	}
}
