package io.openems.edge.app.evse;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.core.appmanager.AppManagerTestBundle;
import io.openems.edge.core.appmanager.Apps;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;

class AppAmbiboxEvseTest {

	private AppManagerTestBundle appManagerTestBundle;
	private AppAmbiboxEvse ambiboxEvse;

	@BeforeEach
	void beforeEach() throws Exception {
		this.appManagerTestBundle = new AppManagerTestBundle(null, null, t -> List.of(//
				this.ambiboxEvse = Apps.ambiboxEvse(t), //
				Apps.genericVehicle(t), //
				Apps.clusterEvse(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());
		this.appManagerTestBundle.addComponentAggregateTask();
	}

	@Test
	void testHasOnlyExpectedProperties() {
		assertEquals(15, AppAmbiboxEvse.Property.values().length);
		this.appManagerTestBundle //
				.withApp(this.ambiboxEvse) //
				.hasOnlyProperties(//
						AppAmbiboxEvse.Property.EVSE_SINGLE_ID, //
						AppAmbiboxEvse.Property.CHARGEPOINT_ID, //
						AppAmbiboxEvse.Property.MQTT_ID, //
						AppAmbiboxEvse.Property.ALIAS, //
						AppAmbiboxEvse.Property.ELECTRIC_VEHICLE_ID, //
						AppAmbiboxEvse.Property.MQTT_HOST, //
						AppAmbiboxEvse.Property.MQTT_PORT, //
						AppAmbiboxEvse.Property.MQTT_SECURE, //
						AppAmbiboxEvse.Property.MQTT_CLIENT_ID, //
						AppAmbiboxEvse.Property.MQTT_USERNAME, //
						AppAmbiboxEvse.Property.MQTT_PASSWORD, //
						AppAmbiboxEvse.Property.MAX_HW_POWER, //
						AppAmbiboxEvse.Property.MIN_DC_POWER, //
						AppAmbiboxEvse.Property.EFFICIENCY, //
						AppAmbiboxEvse.Property.READ_ONLY);
	}

	@Test
	void testCreateApp() throws Exception {
		var vehicle = this.appManagerTestBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic", "key", "Vehicle",
						JsonUtils.buildJsonObject() //
								.build()))
				.instance();

		var instance = this.createApp(vehicle.instanceId.toString());

		assertEquals(3, this.appManagerTestBundle.sut.getInstantiatedApps().size());
		assertEquals("App.Evse.ChargePoint.Ambibox", instance.appId);

		this.appManagerTestBundle.assertComponentsExist(//
				new EdgeConfig.Component("mqtt0", null, "Bridge.Mqtt", JsonUtils.buildJsonObject() //
						.addProperty("host", "192.168.123.45") //
						.addProperty("port", 1883) //
						.addProperty("secureConnect", false) //
						.addProperty("clientId", "openems") //
						.addProperty("username", "ems") //
						.addProperty("password", "secret") //
						.build()), //
				new EdgeConfig.Component("evseChargePoint0", null, "Evse.ChargePoint.Ambibox", JsonUtils.buildJsonObject() //
						.addProperty("mqtt.id", "mqtt0") //
						.addProperty("maxHwPower", 11000) //
						.addProperty("minDcPower", 600) //
						.addProperty("efficiency", 0.95) //
						.addProperty("readOnly", false) //
						.build()), //
				new EdgeConfig.Component("ctrlEvseSingle0", null, "Evse.Controller.Single", JsonUtils.buildJsonObject() //
						.addProperty("electricVehicle.id", "evseElectricVehicle0") //
						.addProperty("chargePoint.id", "evseChargePoint0") //
						.build()));
	}

	private OpenemsAppInstance createApp(String vehicleId) throws Exception {
		return this.appManagerTestBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN,
						new AddAppInstance.Request(this.ambiboxEvse.getAppId(), "key", "Ambibox", properties(vehicleId)))
				.instance();
	}

	private static JsonObject properties(String vehicleId) {
		return JsonUtils.buildJsonObject() //
				.addProperty("MQTT_HOST", "192.168.123.45") //
				.addProperty("MQTT_PORT", 1883) //
				.addProperty("MQTT_SECURE", false) //
				.addProperty("MQTT_CLIENT_ID", "openems") //
				.addProperty("MQTT_USERNAME", "ems") //
				.addProperty("MQTT_PASSWORD", "secret") //
				.addProperty("MAX_HW_POWER", 11000) //
				.addProperty("MIN_DC_POWER", 600) //
				.addProperty("EFFICIENCY", 0.95) //
				.addProperty("ELECTRIC_VEHICLE_ID", vehicleId) //
				.addProperty("READ_ONLY", false) //
				.build();
	}
}
