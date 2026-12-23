package io.openems.edge.app.peakshaving;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.request.UpdateComponentConfigRequest;
import io.openems.common.jsonrpc.type.CreateComponentConfig;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.core.appmanager.AppManagerTestBundle;
import io.openems.edge.core.appmanager.Apps;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties.Priority;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;
import io.openems.edge.goodwe.common.enums.ControlMode;

class PeakShavingTest {

	private static final String CTRL_ID = "ctrlPeakShaving0";
	private static final String ESS_ID = "ess0";
	private static final String METER_ID = "meter0";
	private static final int PEAK_SHAVING_POWER = 7000;
	private static final int RECHARGE_POWER = 6000;

	private static final String BATTERY_INVERTER_ID = "batteryInverter0";
	private static final String BATTERY_INVERTER_ALIAS = "GoodWe Batteriewechselrichter";
	private static final String GOODWE_BATTERY_INVERTER_FACTORY_ID = "GoodWe.BatteryInverter";

	private AppManagerTestBundle appManagerTestBundle;
	private PeakShaving peakShaving;

	@BeforeEach
	void beforeEach() throws Exception {
		this.appManagerTestBundle = new AppManagerTestBundle(null, null, t -> List.of(//
				this.peakShaving = Apps.peakShaving(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());

		final var componentTask = this.appManagerTestBundle.addComponentAggregateTask();
		this.appManagerTestBundle.addSchedulerByCentralOrderAggregateTask(componentTask);
	}

	@Test
	void testHasOnlyExpectedProperties() {
		this.appManagerTestBundle //
				.withApp(this.peakShaving) //
				.hasOnlyProperties(//
						PeakShaving.Property.CTRL_PEAK_SHAVING_ID, //
						PeakShaving.Property.ALIAS, //
						PeakShaving.Property.ESS_ID, //
						PeakShaving.Property.METER_ID, //
						PeakShaving.Property.PEAK_SHAVING_POWER, //
						PeakShaving.Property.RECHARGE_POWER, //
						PeakShaving.Property.PEAK_SHAVING_RECHARGE_POWER_GROUP);
	}

	@Test
	void testCreateApp() throws Exception {
		final var instance = this.createApp();

		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
		assertEquals("App.PeakShaving.PeakShaving", instance.appId);
		assertEquals(CTRL_ID, instance.properties.get(PeakShaving.Property.CTRL_PEAK_SHAVING_ID.name()).getAsString());
	}

	@Test
	void testGeneratedComponentsWithoutBatteryInverter() throws Exception {
		this.createApp();

		this.appManagerTestBundle.assertComponentsExist(//
				new EdgeConfig.Component(CTRL_ID, null, "Controller.Symmetric.PeakShaving", JsonUtils.buildJsonObject() //
						.addProperty("ess.id", ESS_ID) //
						.addProperty("meter.id", METER_ID) //
						.addProperty("peakShavingPower", PEAK_SHAVING_POWER) //
						.addProperty("rechargePower", RECHARGE_POWER) //
						.build()), //
				new EdgeConfig.Component("_power", null, "Ess.Power", JsonUtils.buildJsonObject() //
						.addProperty("enablePid", true) //
						.build()) //
		);

		// the app must not create a battery inverter on its own
		assertTrue(this.getGoodWeBatteryInverters().isEmpty());
	}

	@Test
	void testSetsGoodWeBatteryInverterToRemote() throws Exception {
		this.createGoodWeBatteryInverter();

		this.createApp();

		this.appManagerTestBundle.assertComponentExist(//
				new EdgeConfig.Component(BATTERY_INVERTER_ID, null, GOODWE_BATTERY_INVERTER_FACTORY_ID,
						JsonUtils.buildJsonObject() //
								.addProperty("controlMode", ControlMode.REMOTE.name()) //
								.build()));

		final var inverters = this.getGoodWeBatteryInverters();
		assertEquals(1, inverters.size());
		assertEquals(BATTERY_INVERTER_ALIAS, inverters.getFirst().getAlias());
	}

	@Test
	void testBatteryInverterComponentDef() {
		final var batteryInverter = new EdgeConfig.Component(BATTERY_INVERTER_ID, BATTERY_INVERTER_ALIAS,
				GOODWE_BATTERY_INVERTER_FACTORY_ID, JsonUtils.buildJsonObject() //
						.addProperty("controlMode", ControlMode.SMART.name()) //
						.build());

		final var def = PeakShavingComponents.batteryInverter(batteryInverter);

		final var controlMode = def.properties().getOrNull("controlMode");
		assertNotNull(controlMode);
		assertEquals(ControlMode.REMOTE.name(), controlMode.value().getAsString());
		assertTrue(controlMode.forceUpdate());
		assertTrue(controlMode.priority().isSame(Priority.order(10)));
		assertTrue(controlMode.priority().isLowerThan(Priority.required()));
	}

	private List<EdgeConfig.Component> getGoodWeBatteryInverters() {
		return this.appManagerTestBundle.componentManger.getEdgeConfig()
				.getComponentsByFactory(GOODWE_BATTERY_INVERTER_FACTORY_ID);
	}

	private void createGoodWeBatteryInverter() throws Exception {
		this.appManagerTestBundle.componentManger.handleCreateComponentConfigRequestGuarded(DUMMY_ADMIN,
				new CreateComponentConfig.Request(GOODWE_BATTERY_INVERTER_FACTORY_ID, List.of(//
						new UpdateComponentConfigRequest.Property("id", BATTERY_INVERTER_ID), //
						new UpdateComponentConfigRequest.Property("alias", BATTERY_INVERTER_ALIAS), //
						new UpdateComponentConfigRequest.Property("controlMode", ControlMode.SMART.name()) //
				)));
	}

	private OpenemsAppInstance createApp() throws Exception {
		return this.appManagerTestBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN,
						new AddAppInstance.Request(this.peakShaving.getAppId(), "key", "alias", properties()))
				.instance();
	}

	private static JsonObject properties() {
		return JsonUtils.buildJsonObject() //
				.addProperty(PeakShaving.Property.ESS_ID.name(), ESS_ID) //
				.addProperty(PeakShaving.Property.METER_ID.name(), METER_ID) //
				.addProperty(PeakShaving.Property.PEAK_SHAVING_POWER.name(), PEAK_SHAVING_POWER) //
				.addProperty(PeakShaving.Property.RECHARGE_POWER.name(), RECHARGE_POWER) //
				.build();
	}
}
