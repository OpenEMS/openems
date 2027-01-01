package io.openems.edge.core.appmanager;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.oem.DummyOpenemsEdgeOem;
import io.openems.common.session.Language;
import io.openems.common.types.CurrencyConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.common.props.CommonProps;
import io.openems.edge.app.core.GridFeedInLimitationType;
import io.openems.edge.app.enums.Phase;
import io.openems.edge.app.hardware.GpioHardwareType;
import io.openems.edge.app.integratedsystem.FeneconPro912.GridMeterType;
import io.openems.edge.app.integratedsystem.GoodWeGridMeterCategory;
import io.openems.edge.app.integratedsystem.TestFeneconHome10;
import io.openems.edge.app.integratedsystem.TestFeneconHome10Gen2;
import io.openems.edge.app.integratedsystem.TestFeneconHome15;
import io.openems.edge.app.integratedsystem.TestFeneconHome20;
import io.openems.edge.app.integratedsystem.TestFeneconHome30;
import io.openems.edge.app.integratedsystem.TestFeneconHome6;
import io.openems.edge.app.timeofusetariff.AncillaryCostsProps.GermanDSO;
import io.openems.edge.common.meta.ThirdPartyUsageAcceptance;
import io.openems.edge.common.meta.types.SubdivisionCode;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;

class TestTranslations {

	private record TestTranslation(OpenemsApp app, boolean validateAppAssistant, JsonObject config) {

	}

	private AppManagerTestBundle testBundle;
	private List<TestTranslation> apps;

	@BeforeEach
	void beforeEach() throws Exception {
		this.apps = new ArrayList<>();
		this.testBundle = new AppManagerTestBundle(null, null, t -> {
			this.apps.add(new TestTranslation(Apps.feneconHome10(t), true, TestFeneconHome10.fullSettings()));
			this.apps.add(new TestTranslation(Apps.feneconHome20(t), true, TestFeneconHome20.fullSettings()));
			this.apps.add(new TestTranslation(Apps.feneconHome30(t), true, TestFeneconHome30.fullSettings()));
			this.apps.add(new TestTranslation(Apps.feneconHome6(t), true, TestFeneconHome6.fullSettings()));
			this.apps.add(new TestTranslation(Apps.feneconHome10Gen2(t), true, TestFeneconHome10Gen2.fullSettings()));
			this.apps.add(new TestTranslation(Apps.feneconHome15(t), true, TestFeneconHome15.fullSettings()));
			this.apps.add(new TestTranslation(Apps.stateLed(t), true, JsonUtils.buildJsonObject() //
					.addProperty("RELAY_ID", "io1") //
					.addProperty("LED_ORDER", "DEFAULT_RED_BLUE_GREEN") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconCommercial50Gen3(t), true, JsonUtils.buildJsonObject() //
					.addProperty("SAFETY_COUNTRY", "GERMANY") //
					.addProperty("GRID_CODE", "VDE_4105") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconCommercial92(t), true, JsonUtils.buildJsonObject() //
					.addProperty("SAFETY_COUNTRY", "GERMANY") //
					.addProperty("GRID_CODE", "VDE_4105") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconCommercial92ClusterMaster(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.feneconCommercial92ClusterSlave(t), true, JsonUtils.buildJsonObject() //
					.addProperty("SAFETY_COUNTRY", "GERMANY") //
					.addProperty("GRID_CODE", "VDE_4105") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconCommercial100(t), true, JsonUtils.buildJsonObject() //
					.addProperty("SAFETY_COUNTRY", "GERMANY") //
					.addProperty("GRID_CODE", "VDE_4105") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconProHybrid10(t), true, JsonUtils.buildJsonObject() //
					.addProperty("USER_KEY", CommonProps.MASKED_PASSWORD) //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconProHybridGW(t), true, JsonUtils.buildJsonObject() //
					.addProperty("HAS_DC_PV1", "true") //
					.addProperty("DC_PV1_ALIAS", "charger0") //
					.addProperty("HAS_DC_PV1", "false") //
					.addProperty("DC_PV1_ALIAS", "charger1") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconMiniEs33(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_PHASE", Phase.L1) //
					.addProperty("ESS_READ_ONLY", true) //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconMiniEs36(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_PHASE", Phase.L1) //
					.addProperty("ESS_READ_ONLY", true) //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconPro912(t), true, JsonUtils.buildJsonObject() //
					.addProperty("GRID_METER_TYPE", GridMeterType.CARLO_GAVAZZI) //
					.addProperty("HAS_TOTAL_LIMIT_DISCHARGE", true) //
					.addProperty("FORCE_CHARGE_SOC", 15) //
					.addProperty("MIN_SOC", 20) //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconPro912Cluster(t), true, JsonUtils.buildJsonObject() //
					.addProperty("GRID_METER_TYPE", GridMeterType.SOCOMEC_THREEPHASE) //
					.addProperty("HAS_TOTAL_LIMIT_DISCHARGE_1", true) //
					.addProperty("FORCE_CHARGE_SOC_1", 15) //
					.addProperty("MIN_SOC_1", 20) //
					.addProperty("HAS_TOTAL_LIMIT_DISCHARGE_2", false) //
					.addProperty("HAS_THIRD_ESS", false) //
					.build()));
			this.apps.add(new TestTranslation(Apps.ancillaryCosts(t), true, JsonUtils.buildJsonObject() //
					.addProperty("FIXED_ELECTRICITY_TARIFF", 0.0) //
					.addProperty("GERMAN_DSO", GermanDSO.BAYERNWERK) //
					.build()));
			this.apps.add(new TestTranslation(Apps.fixedGridBuyTariff(t), true, JsonUtils.buildJsonObject() //
					.addProperty("FIXED_GRID_BUY_PRICE", 30.0) //
					.build()));
			this.apps.add(new TestTranslation(Apps.fixedGridSellTariff(t), true, JsonUtils.buildJsonObject() //
					.addProperty("FIXED_GRID_SELL_PRICE", 8.0) //
					.build()));
			this.apps.add(new TestTranslation(Apps.luoxEnergy(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.awattarHourly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.entsoE(t), true, JsonUtils.buildJsonObject() //
					.addProperty("BIDDING_ZONE", "GERMANY") //
					.build()));
			this.apps.add(new TestTranslation(Apps.groupeE(t), true, JsonUtils.buildJsonObject() //
					.build()));
			this.apps.add(new TestTranslation(Apps.spotTariffVendor(t), true, JsonUtils.buildJsonObject() //
					.addProperty("PRICE_SOURCE", "ENTSOE") //
					.addProperty("ACCESS_TOKEN", "token") //
					.build()));
			this.apps.add(new TestTranslation(Apps.octopusGo(t), true, JsonUtils.buildJsonObject() //
					.addProperty("STANDARD_PRICE", 27.6) //
					.addProperty("LOW_PRICE", 14.8) //
					.build()));
			this.apps.add(new TestTranslation(Apps.octopusHeat(t), true, JsonUtils.buildJsonObject() //
					.addProperty("HIGH_PRICE", 34.6) //
					.addProperty("STANDARD_PRICE", 27.6) //
					.addProperty("LOW_PRICE", 14.8) //
					.build()));
			this.apps.add(new TestTranslation(Apps.rabotCharge(t), true, JsonUtils.buildJsonObject() //
					.build()));
			this.apps.add(new TestTranslation(Apps.stadtwerkHassfurt(t), true, JsonUtils.buildJsonObject() //
					.build()));
			this.apps.add(new TestTranslation(Apps.swisspower(t), true, JsonUtils.buildJsonObject() //
					.addProperty("METERING_CODE", "bf7777") //
					.build()));
			this.apps.add(new TestTranslation(Apps.stromdaoCorrently(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ZIP_CODE", "123456789") //
					.build()));
			this.apps.add(new TestTranslation(Apps.tibber(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ACCESS_TOKEN", "123456789") //
					.build()));
			this.apps.add(new TestTranslation(Apps.beagleBoneBlack(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.compulab(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm3(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm4(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm4Max(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm4s(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm4sGen2(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.techbaseCm4sGen3(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.enerixControl(t), true, JsonUtils.buildJsonObject()//
					.addProperty("URL",
							"https://push.clever-pv.com/api/v1/first-id/electricMeters/fenecon/"
									+ "second-id?code=code") //
					.build()));
			this.apps.add(new TestTranslation(Apps.cleverPv(t), true, JsonUtils.buildJsonObject()//
					.addProperty("URL",
							"https://push.clever-pv.com/api/v1/first-id/electricMeters/fenecon/"
									+ "second-id?code=code") //
					.build()));
			this.apps.add(new TestTranslation(Apps.ortsnetzAuslastung(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.modbusTcpApiReadOnly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.modbusTcpApiReadWrite(t), true, JsonUtils.buildJsonObject() //
					.addProperty("API_TIMEOUT", 60) //
					.add("COMPONENT_IDS", new JsonArray()) //
					.build()));
			this.apps.add(new TestTranslation(Apps.restJsonApiReadOnly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.restJsonApiReadWrite(t), true, JsonUtils.buildJsonObject() //
					.addProperty("API_TIMEOUT", 60) //
					.build()));
			this.apps.add(new TestTranslation(Apps.timedataInfluxDb(t), true, JsonUtils.buildJsonObject() //
					.addProperty("API_KEY", "123456789") //
					.addProperty("BUCKET", "bucket")//
					.build()));
			this.apps.add(new TestTranslation(Apps.meta(t), true, JsonUtils.buildJsonObject() //
					.addProperty("CURRENCY", CurrencyConfig.EUR) //
					.addProperty("IS_ESS_CHARGE_FROM_GRID_ALLOWED", false) //
					.addProperty("IS_ESS_DISCHARGE_TO_GRID_ALLOWED", false) //
					.addProperty("GRID_CONNECTION_POINT_FUSE_LIMIT", 32) //
					.addProperty("SUBDIVISION_CODE", SubdivisionCode.DE_BY) //
					.addProperty("PLACE_NAME", "") //
					.addProperty("GRID_FEED_IN_LIMITATION_TYPE", GridFeedInLimitationType.NO_LIMITATION) //
					.addProperty("MAXIMUM_GRID_FEED_IN_LIMIT", 0) //
					.addProperty("INSTALLED_PV_PEAK_POWER", 120_000) //
					.addProperty("POSTCODE", "12345") //
					.addProperty("LATITUDE", -1) //
					.addProperty("LONGITUDE", -1) //
					.addProperty("TIMEZONE", "Europe/Berlin") //
					.addProperty("THIRD_PARTY_USAGE_ACCEPTANCE", ThirdPartyUsageAcceptance.UNDECIDED) //
					.build()));
			this.apps.add(new TestTranslation(Apps.ablEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.alpitronicEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.hardyBarthEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.hardyBarthEvcsReadOnly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.kebaEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.kebaEvcsReadonly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.goeEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.heidelbergEvcsReadOnlyEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.mennekesEvcsReadOnlyEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.iesKeywattEvcs(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.webastoNext(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.webastoUnite(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.evcsCluster(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.clusterEvse(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.genericVehicle(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.kmtronic8Channel(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.ioGpio(t), true, JsonUtils.buildJsonObject() //
					.addProperty("HARDWARE_TYPE", GpioHardwareType.MODBERRY_X500_M40804_WB) //
					.build()));
			this.apps.add(new TestTranslation(Apps.masterBox2v0(t), true, JsonUtils.buildJsonObject() //
					.addProperty("HARDWARE_TYPE", GpioHardwareType.MODBERRY_X500_M4S_GEN3) //
					.build()));
			this.apps.add(new TestTranslation(Apps.heatPump(t), true, JsonUtils.buildJsonObject() //
					.addProperty("OUTPUT_CHANNEL_1", "io0/Relay1") //
					.addProperty("OUTPUT_CHANNEL_2", "io0/Relay2") //
					.build()));
			this.apps.add(new TestTranslation(Apps.combinedHeatAndPower(t), true, JsonUtils.buildJsonObject() //
					.addProperty("OUTPUT_CHANNEL", "io0/Relay1") //
					.build()));
			this.apps.add(new TestTranslation(Apps.heatingElement(t), true, JsonUtils.buildJsonObject() //
					.addProperty("OUTPUT_CHANNEL_PHASE_L1", "io0/Relay1") //
					.addProperty("OUTPUT_CHANNEL_PHASE_L2", "io0/Relay2") //
					.addProperty("OUTPUT_CHANNEL_PHASE_L3", "io0/Relay3") //
					.build()));
			this.apps.add(new TestTranslation(Apps.gridOptimizedCharge(t), true, JsonUtils.buildJsonObject() //
					.build()));
			this.apps.add(new TestTranslation(Apps.selfConsumptionOptimization(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.addProperty("METER_ID", "meter0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.manualRelayControl(t), true, JsonUtils.buildJsonObject() //
					.addProperty("OUTPUT_CHANNEL", "io0/Relay1") //
					.build()));
			this.apps.add(new TestTranslation(Apps.thresholdControl(t), true, JsonUtils.buildJsonObject() //
					.add("OUTPUT_CHANNELS", JsonUtils.buildJsonArray().add("io0/Relay1").build()) //
					.build()));
			this.apps.add(new TestTranslation(Apps.braiinsOsDiy(t), true, JsonUtils.buildJsonObject() //
					.addProperty("IP", "192.168.178.100") //
					.addProperty("USERNAME", "root") //
					.build()));
			this.apps.add(new TestTranslation(Apps.shellyMeterDiy(t), true, JsonUtils.buildJsonObject() //
					.add("DEVICE", JsonUtils.buildJsonObject() //
							.addProperty("name", "dummyName") //
							.addProperty("type", "PLUS_PLUG_S") //
							.build()) //
					.build()));
			this.apps.add(new TestTranslation(Apps.shellyMeterPaid(t), true, JsonUtils.buildJsonObject() //
					.add("DEVICE", JsonUtils.buildJsonObject() //
							.addProperty("name", "dummyNamePro") //
							.addProperty("type", "PRO_3EM") //
							.build()) //
					.build()));
			this.apps.add(new TestTranslation(Apps.discovergyMeter(t), false, JsonUtils.buildJsonObject() //
					.addProperty("EMAIL", "test@test.test") //
					.addProperty("PASSWORD", "xxxx") //
					.build()));
			this.apps.add(new TestTranslation(Apps.socomecMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.siemensMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.carloGavazziMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("MODBUS_UNIT_ID", 5) //
					.build()));
			this.apps.add(new TestTranslation(Apps.eastronMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.janitzaMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.janitzaGridMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.kdkMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.kdkGridMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("MODBUS_UNIT_ID", 1) //
					.build()));
			this.apps.add(new TestTranslation(Apps.goodWeGridMeter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("GRID_METER_CATEGORY", GoodWeGridMeterCategory.COMMERCIAL_METER) //
					.addProperty("CT_RATIO_FIRST", 200) //
					.build()));
			this.apps.add(new TestTranslation(Apps.pqPlusMeter(t), false, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.phoenixContactMeter(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.froniusPvInverter(t), false, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("PORT", 502) //
					.addProperty("MODBUS_UNIT_ID", 1) //
					.build()));
			this.apps.add(new TestTranslation(Apps.kacoPvInverter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("PORT", 502) //
					.build()));
			this.apps.add(new TestTranslation(Apps.kostalPvInverter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("PORT", 502) //
					.addProperty("MODBUS_UNIT_ID", 1) //
					.build()));
			this.apps.add(new TestTranslation(Apps.smaPvInverter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.solarEdgePvInverter(t), true, JsonUtils.buildJsonObject() //
					.addProperty("MODBUS_ID", "modbus0") //
					.addProperty("PORT", 502) //
					.build()));
			this.apps.add(new TestTranslation(Apps.peakShaving(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.addProperty("METER_ID", "meter0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.phaseAccuratePeakShaving(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.addProperty("METER_ID", "meter0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.timeSlotPeakShaving(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.addProperty("METER_ID", "meter0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.fixActivePower(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.fixReactivePower(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.fixStateOfCharge(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.powerPlantController(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.prepareBatteryExtension(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.limiter14a(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.addProperty("INPUT_CHANNEL_ADDRESS", "io0/Relay1") //
					.build()));
			this.apps.add(new TestTranslation(Apps.essSingle(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.heatMyPv(t), true, JsonUtils.buildJsonObject() //
					.addProperty("IP", "192.168.178.152") //
					.addProperty("STORAGE_VOLUME", 333) //
					.addProperty("HEATED_SHARE", 50) //
					.addProperty("MAX_HEAT_POWER", 3000) //
					.build()));
			this.apps.add(new TestTranslation(Apps.heatMyPvReadOnly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.heatAskoma(t), true, JsonUtils.buildJsonObject() //
					.addProperty("IP", "192.168.178.152") //
					.addProperty("STORAGE_VOLUME", 333) //
					.addProperty("HEATED_SHARE", 50) //
					.addProperty("MAX_HEAT_POWER", 3000) //
					.build()));
			this.apps.add(new TestTranslation(Apps.heatAskomaReadOnly(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.predictionUnmanagedConsumption(t), true, new JsonObject()));
			this.apps.add(new TestTranslation(Apps.appSohCycle(t), true, JsonUtils.buildJsonObject() //
					.addProperty("ESS_ID", "ess0") //
					.build()));
			this.apps.add(new TestTranslation(Apps.feneconProHybrid910(t), true, JsonUtils.buildJsonObject() //
					.addProperty("HAS_DC_PV1", "true") //
					.addProperty("DC_PV1_ALIAS", "charger0") //
					.addProperty("HAS_DC_PV1", "false") //
					.addProperty("DC_PV1_ALIAS", "charger1") //
					.build()));
			var availableApps = new ArrayList<>(this.apps.stream().map(TestTranslation::app).toList());
			availableApps.add(Apps.mennekesEvse(t));
			availableApps.add(Apps.kebaEvse(t));
			return availableApps;
		}, null, new AppManagerTestBundle.PseudoComponentManagerFactory());
	}

	@Test
	void testGermanTranslation() throws Exception {
		this.testTranslations(Language.DE);
	}

	@Test
	void testEnglishTranslation() throws Exception {
		this.testTranslations(Language.EN);
	}

	@Test
	// TODO this is certainly not the best place for this test, but it holds the
	// most testable Apps.
	void testOemWebsiteUrl() throws Exception {
		var dummyOem = new DummyOpenemsEdgeOem();
		this.addEvseApps();
		var missing = this.apps.stream() //
				.map(TestTranslation::app) //
				.map(OpenemsApp::getAppId) //
				.filter(appId -> dummyOem.getAppWebsiteUrl(appId, Language.DE) == null) //
				.toList();
		assertTrue(missing.isEmpty(), "Missing Website-URLs in Edge-OEM for [" + String.join(", ", missing) + "]");
	}

	private void addEvseApps() throws OpenemsNamedException {
		UUID vehicleInstanceId;

		var vehicleApp = this.testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic", "key", "", new JsonObject()));
		vehicleInstanceId = vehicleApp.instance().instanceId;

		this.apps.add(new TestTranslation(Apps.mennekesEvse(this.testBundle), true, JsonUtils.buildJsonObject() //
				.addProperty("ELECTRIC_VEHICLE_ID", vehicleInstanceId.toString()) //
				.build()));
		this.apps.add(new TestTranslation(Apps.kebaEvse(this.testBundle), true, JsonUtils.buildJsonObject() //
				.addProperty("ELECTRIC_VEHICLE_ID", vehicleInstanceId.toString()) //
				.build()));
	}

	private void testTranslations(Language l) throws Exception {
		final var debugTranslator = TranslationUtil.enableDebugMode();

		this.testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request("App.OpenemsHardware.CM4S.Gen2", "key", "", new JsonObject()));

		this.addEvseApps();

		for (var entry : this.apps) {
			final var app = entry.app();

			app.getName(l);
			app.getShortName(l);

			if (entry.validateAppAssistant()) {
				app.getAppAssistant(DUMMY_ADMIN);
			}
			if (entry.config() != null) {
				app.getAppConfiguration(ConfigurationTarget.ADD, entry.config(), l);
			}
		}

		assertTrue(debugTranslator.getMissingKeys().isEmpty(), "Missing Translation Keys for Language " + l + " ["
				+ String.join(", ", debugTranslator.getMissingKeys()) + "]");
	}

}
