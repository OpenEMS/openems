package io.openems.edge.app.evse;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.serialization.JsonSerializerUtil;
import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.edge.common.user.User;
import io.openems.edge.core.appmanager.AbstractOpenemsApp;
import io.openems.edge.core.appmanager.AppManagerTestBundle;
import io.openems.edge.core.appmanager.Apps;
import io.openems.edge.core.appmanager.ConfigurationTarget;
import io.openems.edge.core.appmanager.MyConfig;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.Type.Parameter;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;
import io.openems.edge.core.appmanager.jsonrpc.DeleteAppInstance;
import io.openems.edge.core.appmanager.jsonrpc.UpdateAppInstance;

class AppMennekesEvseTest {

	private static final UUID LEGACY_INSTANCE_ID = UUID.fromString("4f4f1c94-5c20-4f7c-823a-6b3e1f2d9b10");

	private AppMennekesEvse app;

	@Test
	void testAppAssistantPropertyGroups() throws Exception {
		this.createEmptyTestBundle();

		final var assistant = this.app.getAppAssistant(DUMMY_ADMIN);
		final var fields = assistant.fields.asList().stream() //
				.map(JsonElement::getAsJsonObject) //
				.toList();

		assertEquals(List.of(//
				"NUMBER_OF_CHARGING_STATIONS", //
				"IP", //
				"MODBUS_PORT", //
				"MODBUS_UNIT_ID", //
				"WIRING", //
				"NAVIGATION_MIGRATION_ACKNOWLEDGEMENT" //
		), fields.stream() //
				.filter(field -> field.has("key")) //
				.map(field -> field.get("key").getAsString()) //
				.toList());
		final var numberOfChargingStations = fields.stream() //
				.filter(field -> "NUMBER_OF_CHARGING_STATIONS"
						.equals(JsonUtils.getAsOptionalString(field.get("key")).orElse(null))) //
				.findFirst() //
				.orElseThrow();
		assertFalse(numberOfChargingStations.has("expressionProperties")
				&& numberOfChargingStations.getAsJsonObject("expressionProperties").has("props.readonly"));

		final var panels = fields.stream() //
				.filter(field -> field.has("fieldGroup")) //
				.map(field -> field.getAsJsonArray("fieldGroup").get(0).getAsJsonObject()) //
				.toList();
		assertEquals(2, panels.size());
		assertEquals(List.of("ALIAS", "ELECTRIC_VEHICLE_ID", "link", "PHASE_ROTATION"),
				this.getFieldKeys(panels.get(0)));
		final var parameter = Parameter.of(AbstractOpenemsApp.getTranslationBundle(DUMMY_ADMIN.getLanguage()));
		final var secondPanelFields = panels.get(1).getAsJsonArray("fieldGroup").asList();
		for (var property : AppMennekesEvse.Property.values()) {
			if (!property.name().endsWith("_CP_2") || property.def().getField() == null) {
				continue;
			}
			assertTrue(secondPanelFields.contains(property.def().getField() //
					.get(this.app, property, DUMMY_ADMIN.getLanguage(), parameter) //
					.build()), () -> property.name() + " is missing from the second charge point panel");
		}
		final var alias = this.getFieldByKey(panels.get(0), "ALIAS");
		assertEquals("Mennekes Ladepunkt 1", assistant.alias);
		assertEquals("Mennekes Ladepunkt 1", alias.get("defaultValue").getAsString());
		assertFalse(alias.getAsJsonObject("templateOptions").has("defaultValueOptions"));
		assertEquals("Mennekes Chargepoint 1",
				this.app.getAppAssistant(new User("admin", "admin", Language.EN, Role.ADMIN)).alias);
	}

	private List<String> getFieldKeys(JsonObject panel) {
		return panel.getAsJsonArray("fieldGroup").asList().stream() //
				.map(JsonElement::getAsJsonObject) //
				.map(field -> field.has("key") ? field.get("key").getAsString() : field.get("type").getAsString()) //
				.toList();
	}

	private JsonObject getFieldByKey(JsonObject panel, String key) {
		return panel.getAsJsonArray("fieldGroup").asList().stream() //
				.map(JsonElement::getAsJsonObject) //
				.filter(field -> key.equals(JsonUtils.getAsOptionalString(field.get("key")).orElse(null))) //
				.findFirst() //
				.orElseThrow();
	}

	private AppManagerTestBundle createLegacySingleChargePointBundle(int port) throws Exception {
		final var testBundle = new AppManagerTestBundle(JsonUtils.parseToJsonObject("""
				{
				    "modbus0": {
				        "alias": "Modbus-Bridge",
				        "factoryId": "Bridge.Modbus.Tcp",
				        "properties": {
				            "enabled": true,
				            "ip": "192.168.25.11",
				            "port": %d
				        }
				    },
				    "evcs0": {
				        "alias": "Mennekes Ladepunkt",
				        "factoryId": "Evse.ChargePoint.Mennekes",
				        "properties": {
				            "enabled": true,
				            "modbus.id": "modbus0",
				            "modbusUnitId": 1,
				            "phaseRotation": "L1_L2_L3",
				            "wiring": "THREE_PHASE"
				        }
				    },
				    "ctrlEvseSingle0": {
				        "alias": "Mennekes Ladepunkt",
				        "factoryId": "Evse.Controller.Single",
				        "properties": {
				            "enabled": true,
				            "chargePoint.id": "evcs0",
				            "electricVehicle.id": "evseElectricVehicle0"
				        }
				    },
				    "evseElectricVehicle0": {
				        "alias": "Generisches Fahrzeug",
				        "factoryId": "Evse.ElectricVehicle.Generic",
				        "properties": {
				            "enabled": true,
				            "capacity": 50000,
				            "canInterrupt": true,
				            "maxPowerSinglePhase": 7360,
				            "maxPowerThreePhase": 11040,
				            "minPowerSinglePhase": 1380,
				            "minPowerThreePhase": 4140
				        }
				    },
				    "ctrlEvseCluster0": {
				        "alias": "Ladepunkt Cluster",
				        "factoryId": "Evse.Controller.Cluster",
				        "properties": {
				            "enabled": true,
				            "ctrl.ids": [
				                "ctrlEvseSingle0"
				            ]
				        }
				    },
				    "scheduler0": {
				        "alias": "scheduler0",
				        "factoryId": "Scheduler.AllAlphabetically",
				        "properties": {
				            "alias": "",
				            "controllers.ids": [
				                "ctrlEvseCluster0"
				            ],
				            "enabled": true
				        }
				    }
				}
				""".stripIndent().formatted(port)), MyConfig.create().setApps("""
				[
				    {
				        "appId": "App.Evse.ChargePoint.Mennekes",
				        "alias": "Mennekes Ladepunkt",
				        "instanceId": "4f4f1c94-5c20-4f7c-823a-6b3e1f2d9b10",
				        "properties": {
				            "EVCS_ID": "evcs0",
				            "CTRL_SINGLE_ID": "ctrlEvseSingle0",
				            "MODBUS_ID": "modbus0",
				            "IP": "192.168.25.11",
				            "MODBUS_UNIT_ID": 1,
				            "ELECTRIC_VEHICLE_ID": "07a74c08-806f-457c-8efe-bc32b8db672b",
				            "WIRING": "THREE_PHASE",
				            "PHASE_ROTATION": "L1_L2_L3"
				        },
				        "dependencies": [
				            {
				                "key": "VEHICLE",
				                "instanceId": "07a74c08-806f-457c-8efe-bc32b8db672b"
				            },
				            {
				                "key": "CLUSTER",
				                "instanceId": "0bc94f94-efdd-4837-b6a2-bd40595e2f3e"
				            }
				        ]
				    },
				    {
				        "appId": "App.Evse.ElectricVehicle.Generic",
				        "alias": "Generisches Fahrzeug",
				        "instanceId": "07a74c08-806f-457c-8efe-bc32b8db672b",
				        "properties": {
				            "VEHICLE_ID": "evseElectricVehicle0",
				            "MIN_POWER_SINGLE_PHASE": 1380,
				            "MAX_POWER_SINGLE_PHASE": 7360,
				            "MIN_POWER_THREE_PHASE": 4140,
				            "MAX_POWER_THREE_PHASE": 11040,
				            "CAPACITY": 50000,
				            "CAN_INTERRUPT": true
				        }
				    },
				    {
				        "appId": "App.Evse.Controller.Cluster",
				        "alias": "Ladepunkt Cluster",
				        "instanceId": "0bc94f94-efdd-4837-b6a2-bd40595e2f3e",
				        "properties": {
				            "EVSE_CLUSTER_ID": "ctrlEvseCluster0",
				            "EVSE_IDS": [
				                "ctrlEvseSingle0"
				            ]
				        }
				    }
				]
				""".stripIndent()).build(), t -> ImmutableList.of(//
				this.app = Apps.mennekesEvse(t), //
				Apps.genericVehicle(t), //
				Apps.clusterEvse(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());

		final var componentTask = testBundle.addComponentAggregateTask();
		testBundle.addSchedulerByCentralOrderAggregateTask(componentTask);
		testBundle.addEvseAggregateTask();
		return testBundle;
	}

	private void assertBridgePort(AppManagerTestBundle testBundle, String bridgeId, int expectedPort) throws Exception {
		assertEquals(expectedPort, testBundle.componentManger.getEdgeConfig().getComponent(bridgeId).orElseThrow()
				.getProperty("port").orElseThrow().getAsInt());
	}

	private static OpenemsAppInstance findLegacyInstance(AppManagerTestBundle testBundle) {
		return testBundle.sut.getInstantiatedApps().stream() //
				.filter(instance -> LEGACY_INSTANCE_ID.equals(instance.instanceId)) //
				.findFirst() //
				.orElseThrow();
	}

	@Test
	void testInstallTwoChargingPoints() throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var vehicle1 = testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic",
						"key", "Vehicle 1", JsonUtils.buildJsonObject().build()))
				.instance();
		final var vehicle2 = testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic",
						"key", "Vehicle 2", JsonUtils.buildJsonObject().build()))
				.instance();

		final var instance = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request(AppMennekesEvse.APP_EVSE_MENNEKES, "key", "Mennekes LP 1",
						JsonUtils.buildJsonObject() //
								.addProperty("NUMBER_OF_CHARGING_STATIONS", 2) //
								.addProperty("IP", "192.168.25.11") //
								.addProperty("MODBUS_UNIT_ID", 1) //
								.addProperty("ELECTRIC_VEHICLE_ID", vehicle1.instanceId.toString()) //
								.addProperty("ALIAS_CP_2", "Mennekes LP 2") //
								.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString()) //
								.addProperty("WIRING", "THREE_PHASE") //
								.build()))
				.instance();

		assertEquals(AppMennekesEvse.APP_EVSE_MENNEKES, instance.appId);
		assertEquals("modbus0", instance.properties.get("MODBUS_ID").getAsString());
		assertEquals("modbus1", instance.properties.get("MODBUS_ID_CP_2").getAsString());
		assertEquals(4, testBundle.sut.getInstantiatedApps().size());
		assertFalse(testBundle.sut.getInstantiatedApps().stream() //
				.filter(i -> instance.instanceId.equals(i.instanceId)) //
				.findFirst() //
				.orElseThrow().properties.has("MODBUS_PORT"));
		assertTrue(instance.dependencies.stream()
				.anyMatch(d -> "VEHICLE".equals(d.key) && vehicle1.instanceId.equals(d.instanceId)));
		assertTrue(instance.dependencies.stream()
				.anyMatch(d -> "VEHICLE_CP_2".equals(d.key) && vehicle2.instanceId.equals(d.instanceId)));
		assertTrue(instance.dependencies.stream().anyMatch(d -> "CLUSTER".equals(d.key)));

		testBundle.assertComponentsExist(//
				new EdgeConfig.Component("modbus0", null, "Bridge.Modbus.Tcp", JsonUtils.buildJsonObject() //
						.addProperty("ip", "192.168.25.11") //
						.addProperty("port", 502) //
						.build()), //
				new EdgeConfig.Component("modbus1", null, "Bridge.Modbus.Tcp", JsonUtils.buildJsonObject() //
						.addProperty("ip", "192.168.25.11") //
						.addProperty("port", 503) //
						.build()), //
				new EdgeConfig.Component("evcs0", "Mennekes LP 1", "Evse.ChargePoint.Mennekes",
						JsonUtils.buildJsonObject() //
								.addProperty("phaseRotation", "L1_L2_L3") //
								.addProperty("wiring", "THREE_PHASE") //
								.addProperty("modbus.id", "modbus0") //
								.addProperty("modbusUnitId", 1) //
								.build()), //
				new EdgeConfig.Component("evcs1", "Mennekes LP 2", "Evse.ChargePoint.Mennekes",
						JsonUtils.buildJsonObject() //
								.addProperty("phaseRotation", "L3_L1_L2") //
								.addProperty("wiring", "THREE_PHASE") //
								.addProperty("modbus.id", "modbus1") //
								.addProperty("modbusUnitId", 1) //
								.build()), //
				new EdgeConfig.Component("ctrlEvseSingle0", "Mennekes LP 1", "Evse.Controller.Single",
						JsonUtils.buildJsonObject() //
								.addProperty("electricVehicle.id", "evseElectricVehicle0") //
								.addProperty("chargePoint.id", "evcs0") //
								.build()), //
				new EdgeConfig.Component("ctrlEvseSingle1", "Mennekes LP 2", "Evse.Controller.Single",
						JsonUtils.buildJsonObject() //
								.addProperty("electricVehicle.id", "evseElectricVehicle1") //
								.addProperty("chargePoint.id", "evcs1") //
								.build()));

		final var cluster = testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Evse.Controller.Cluster")
				.getFirst();
		final var clusterIds = cluster.getProperty("ctrl.ids")
				.map(ids -> JsonSerializerUtil.stringSerializer().toListSerializer().deserialize(ids))
				.orElse(List.of());
		assertEquals(List.of("ctrlEvseSingle0", "ctrlEvseSingle1"), clusterIds);

		assertEquals(2,
				testBundle.componentManger.getEdgeConfig().getComponentIdsByFactory("Bridge.Modbus.Tcp").size());
		testBundle.assertNoValidationErrors();
	}

	@Nested
	class LegacyConfiguration {

		@Test
		void testExistingSingleChargePointInstallationWithoutNumberOfChargingStations() throws Exception {
			final var testBundle = AppMennekesEvseTest.this.createLegacySingleChargePointBundle(502);

			testBundle.assertNoValidationErrors();
		}

		@Test
		void testExistingSingleChargePointInstallationKeepsManualPortOnUpdate() throws Exception {
			final var testBundle = AppMennekesEvseTest.this.createLegacySingleChargePointBundle(5020);
			final var instance = findLegacyInstance(testBundle);

			assertFalse(instance.properties.has("MODBUS_PORT"));
			// value shown in the AppAssistant for the existing instance
			assertEquals(5020, AbstractOpenemsApp.fillUpProperties(AppMennekesEvseTest.this.app, instance.properties)
					.get("MODBUS_PORT").getAsInt());
			testBundle.assertNoValidationErrors();

			// regular update without MODBUS_PORT, e.g. by a direct JSON-RPC update
			final var properties = instance.properties.deepCopy();
			properties.addProperty("ALIAS", "Mennekes Garage");
			testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
					new UpdateAppInstance.Request(instance.instanceId, instance.alias, properties));
			AppMennekesEvseTest.this.assertBridgePort(testBundle, "modbus0", 5020);

			// regular update via UI sending the filled up MODBUS_PORT
			final var uiProperties = AbstractOpenemsApp.fillUpProperties(AppMennekesEvseTest.this.app,
					findLegacyInstance(testBundle).properties);
			testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
					new UpdateAppInstance.Request(instance.instanceId, instance.alias, uiProperties));

			assertEquals(1,
					testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").size());
			AppMennekesEvseTest.this.assertBridgePort(testBundle, "modbus0", 5020);
			assertFalse(findLegacyInstance(testBundle).properties.has("MODBUS_PORT"));
			testBundle.assertNoValidationErrors();
		}

		@Test
		void testExistingSingleChargePointCanChangeFormerMaximumPort() throws Exception {
			final var testBundle = AppMennekesEvseTest.this.createLegacySingleChargePointBundle(65535);
			final var instance = findLegacyInstance(testBundle);
			final var properties = instance.properties.deepCopy();
			properties.addProperty("MODBUS_PORT", 65534);

			final var updated = testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
					new UpdateAppInstance.Request(instance.instanceId, instance.alias, properties)).instance();

			assertEquals(instance.alias, updated.alias);
			AppMennekesEvseTest.this.assertBridgePort(testBundle, "modbus0", 65534);
			testBundle.assertNoValidationErrors();
		}

		@Test
		void testUpdateExistingSingleChargePointWithManualPortToTwoChargingPoints() throws Exception {
			final var testBundle = AppMennekesEvseTest.this.createLegacySingleChargePointBundle(5020);
			final var vehicle2 = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request(
					"App.Evse.ElectricVehicle.Generic", "key", "Vehicle 2", JsonUtils.buildJsonObject().build()))
					.instance();
			final var instance = findLegacyInstance(testBundle);

			final var properties = instance.properties.deepCopy();
			properties.addProperty("NUMBER_OF_CHARGING_STATIONS", 2);
			properties.addProperty("ALIAS_CP_2", "Mennekes LP 2");
			properties.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString());
			final var updated = testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
					new UpdateAppInstance.Request(instance.instanceId, instance.alias, properties)).instance();

			assertEquals(instance.alias, updated.alias);
			assertEquals(instance.alias,
					testBundle.componentManger.getEdgeConfig().getComponent("evcs0").orElseThrow().getAlias());
			assertEquals("modbus0", updated.properties.get("MODBUS_ID").getAsString());
			final var modbusIdCp2 = updated.properties.get("MODBUS_ID_CP_2").getAsString();
			assertEquals(2,
					testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").size());
			AppMennekesEvseTest.this.assertBridgePort(testBundle, "modbus0", 5020);
			AppMennekesEvseTest.this.assertBridgePort(testBundle, modbusIdCp2, 5021);
			testBundle.assertNoValidationErrors();
		}

		@Test
		void testUpdateFromLegacySingleToTwoChargingPoints() throws Exception {
			final var testBundle = AppMennekesEvseTest.this.createEmptyTestBundle();

			final var vehicle1 = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request(
					"App.Evse.ElectricVehicle.Generic", "key", "Vehicle 1", JsonUtils.buildJsonObject().build()))
					.instance();
			final var vehicle2 = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request(
					"App.Evse.ElectricVehicle.Generic", "key", "Vehicle 2", JsonUtils.buildJsonObject().build()))
					.instance();

			final var singleCpInstance = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
					new AddAppInstance.Request(AppMennekesEvse.APP_EVSE_MENNEKES, "key", "Mennekes Single",
							JsonUtils.buildJsonObject() //
									.addProperty("NUMBER_OF_CHARGING_STATIONS", 1) //
									.addProperty("IP", "192.168.25.11") //
									.addProperty("MODBUS_UNIT_ID", 1) //
									.addProperty("ELECTRIC_VEHICLE_ID", vehicle1.instanceId.toString()) //
									.addProperty("WIRING", "THREE_PHASE") //
									.addProperty("PHASE_ROTATION", "L1_L2_L3") //
									.build()))
					.instance();

			final var evcsId = singleCpInstance.properties.get("EVCS_ID").getAsString();
			final var ctrlSingleId = singleCpInstance.properties.get("CTRL_SINGLE_ID").getAsString();
			final var modbusId = singleCpInstance.properties.get("MODBUS_ID").getAsString();
			final var clusterInstanceId = singleCpInstance.dependencies.stream() //
					.filter(d -> "CLUSTER".equals(d.key)) //
					.findFirst() //
					.orElseThrow() //
							.instanceId;

			singleCpInstance.properties.remove("NUMBER_OF_CHARGING_STATIONS");
			testBundle.modified(MyConfig.create() //
					.setApps(testBundle.sut.getInstantiatedApps().stream() //
							.map(t -> t.toJsonObject()) //
							.collect(JsonUtils.toJsonArray()) //
							.toString()) //
					.build());

			final var properties = singleCpInstance.properties.deepCopy();
			properties.addProperty("NUMBER_OF_CHARGING_STATIONS", 2);
			properties.addProperty("ALIAS_CP_2", "Mennekes LP 2");
			properties.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString());

			final var updated = testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
					new UpdateAppInstance.Request(singleCpInstance.instanceId, singleCpInstance.alias, properties))
					.instance();

			assertEquals(evcsId, updated.properties.get("EVCS_ID").getAsString());
			assertEquals(ctrlSingleId, updated.properties.get("CTRL_SINGLE_ID").getAsString());
			assertEquals(modbusId, updated.properties.get("MODBUS_ID").getAsString());
			assertEquals("modbus1", updated.properties.get("MODBUS_ID_CP_2").getAsString());
			assertEquals("evcs1", updated.properties.get("EVCS_ID_CP_2").getAsString());
			assertEquals("ctrlEvseSingle1", updated.properties.get("CTRL_SINGLE_ID_CP_2").getAsString());
			assertTrue(updated.dependencies.stream()
					.anyMatch(d -> "VEHICLE".equals(d.key) && vehicle1.instanceId.equals(d.instanceId)));
			assertTrue(updated.dependencies.stream()
					.anyMatch(d -> "VEHICLE_CP_2".equals(d.key) && vehicle2.instanceId.equals(d.instanceId)));
			assertTrue(updated.dependencies.stream()
					.anyMatch(d -> "CLUSTER".equals(d.key) && clusterInstanceId.equals(d.instanceId)));

			final var edgeConfig = testBundle.componentManger.getEdgeConfig();
			assertEquals(2, edgeConfig.getComponentsByFactory("Bridge.Modbus.Tcp").size());
			assertEquals(2, edgeConfig.getComponentsByFactory("Evse.ChargePoint.Mennekes").size());
			assertEquals(2, edgeConfig.getComponentsByFactory("Evse.Controller.Single").size());
			testBundle.assertComponentsExist(//
					new EdgeConfig.Component(modbusId, null, "Bridge.Modbus.Tcp", JsonUtils.buildJsonObject() //
							.addProperty("ip", "192.168.25.11") //
							.addProperty("port", 502) //
							.build()), //
					new EdgeConfig.Component("modbus1", null, "Bridge.Modbus.Tcp", JsonUtils.buildJsonObject() //
							.addProperty("ip", "192.168.25.11") //
							.addProperty("port", 503) //
							.build()), //
					new EdgeConfig.Component("evcs0", "Mennekes Single", "Evse.ChargePoint.Mennekes",
							JsonUtils.buildJsonObject() //
									.addProperty("phaseRotation", "L1_L2_L3") //
									.addProperty("wiring", "THREE_PHASE") //
									.addProperty("modbus.id", modbusId) //
									.addProperty("modbusUnitId", 1) //
									.build()), //
					new EdgeConfig.Component("evcs1", "Mennekes LP 2", "Evse.ChargePoint.Mennekes",
							JsonUtils.buildJsonObject() //
									.addProperty("phaseRotation", "L3_L1_L2") //
									.addProperty("wiring", "THREE_PHASE") //
									.addProperty("modbus.id", "modbus1") //
									.addProperty("modbusUnitId", 1) //
									.build()), //
					new EdgeConfig.Component("ctrlEvseSingle1", "Mennekes LP 2", "Evse.Controller.Single",
							JsonUtils.buildJsonObject() //
									.addProperty("electricVehicle.id", "evseElectricVehicle1") //
									.addProperty("chargePoint.id", "evcs1") //
									.build()));

			final var clusterIds = edgeConfig.getComponentsByFactory("Evse.Controller.Cluster").getFirst()
					.getProperty("ctrl.ids").orElseThrow().getAsJsonArray().asList().stream() //
					.map(JsonElement::getAsString) //
					.toList();
			assertEquals(List.of(ctrlSingleId, "ctrlEvseSingle1"), clusterIds);
			testBundle.assertNoValidationErrors();
		}
	}

	@Test
	void testUpdateFromTwoToSingleChargingPoint() throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var vehicle1 = testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic",
						"key", "Vehicle 1", JsonUtils.buildJsonObject().build()))
				.instance();
		final var vehicle2 = testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic",
						"key", "Vehicle 2", JsonUtils.buildJsonObject().build()))
				.instance();
		final var dualCpInstance = testBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request(AppMennekesEvse.APP_EVSE_MENNEKES, "key", "Mennekes Dual",
						JsonUtils.buildJsonObject() //
								.addProperty("NUMBER_OF_CHARGING_STATIONS", 2) //
								.addProperty("IP", "192.168.25.12") //
								.addProperty("MODBUS_UNIT_ID", 1) //
								.addProperty("ELECTRIC_VEHICLE_ID", vehicle1.instanceId.toString()) //
								.addProperty("ALIAS_CP_2", "Mennekes Dual 2") //
								.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString()) //
								.addProperty("WIRING", "THREE_PHASE") //
								.addProperty("PHASE_ROTATION", "L2_L3_L1") //
								.addProperty("PHASE_ROTATION_CP_2", "L3_L1_L2") //
								.build()))
				.instance();

		final var evcsId = dualCpInstance.properties.get("EVCS_ID").getAsString();
		final var evcsIdCp2 = dualCpInstance.properties.get("EVCS_ID_CP_2").getAsString();
		final var ctrlSingleId = dualCpInstance.properties.get("CTRL_SINGLE_ID").getAsString();
		final var ctrlSingleIdCp2 = dualCpInstance.properties.get("CTRL_SINGLE_ID_CP_2").getAsString();
		final var modbusId = dualCpInstance.properties.get("MODBUS_ID").getAsString();
		final var modbusIdCp2 = dualCpInstance.properties.get("MODBUS_ID_CP_2").getAsString();
		final var clusterInstanceId = dualCpInstance.dependencies.stream() //
				.filter(d -> "CLUSTER".equals(d.key)) //
				.findFirst() //
				.orElseThrow() //
						.instanceId;
		final var properties = dualCpInstance.properties.deepCopy();
		properties.addProperty("NUMBER_OF_CHARGING_STATIONS", 1);

		final var updated = testBundle.sut
				.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
						new UpdateAppInstance.Request(dualCpInstance.instanceId, dualCpInstance.alias, properties))
				.instance();

		assertEquals(evcsId, updated.properties.get("EVCS_ID").getAsString());
		assertEquals(ctrlSingleId, updated.properties.get("CTRL_SINGLE_ID").getAsString());
		assertEquals(modbusId, updated.properties.get("MODBUS_ID").getAsString());
		assertTrue(updated.dependencies.stream()
				.anyMatch(d -> "VEHICLE".equals(d.key) && vehicle1.instanceId.equals(d.instanceId)));
		assertFalse(updated.dependencies.stream().anyMatch(d -> "VEHICLE_CP_2".equals(d.key)));
		assertTrue(updated.dependencies.stream()
				.anyMatch(d -> "CLUSTER".equals(d.key) && clusterInstanceId.equals(d.instanceId)));

		final var edgeConfig = testBundle.componentManger.getEdgeConfig();
		assertEquals(1, edgeConfig.getComponentsByFactory("Bridge.Modbus.Tcp").size());
		assertEquals(1, edgeConfig.getComponentsByFactory("Evse.ChargePoint.Mennekes").size());
		assertEquals(1, edgeConfig.getComponentsByFactory("Evse.Controller.Single").size());
		assertTrue(edgeConfig.getComponent(evcsIdCp2).isEmpty());
		assertTrue(edgeConfig.getComponent(ctrlSingleIdCp2).isEmpty());
		assertTrue(edgeConfig.getComponent(evcsId).isPresent());
		assertEquals("L2_L3_L1",
				edgeConfig.getComponent(evcsId).orElseThrow().getProperty("phaseRotation").orElseThrow().getAsString());
		assertTrue(edgeConfig.getComponent(ctrlSingleId).isPresent());
		assertTrue(edgeConfig.getComponent(modbusId).isPresent());
		this.assertBridgePort(testBundle, modbusId, 502);
		assertTrue(edgeConfig.getComponent(modbusIdCp2).isEmpty());

		final var clusterIds = edgeConfig.getComponentsByFactory("Evse.Controller.Cluster").getFirst()
				.getProperty("ctrl.ids").orElseThrow().getAsJsonArray().asList().stream() //
				.map(JsonElement::getAsString) //
				.toList();
		assertEquals(List.of(ctrlSingleId), clusterIds);
		testBundle.assertNoValidationErrors();
	}

	@Test
	void testInstallTwoChargingPointsWithCustomBasePort() throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var instance = this.installChargingPoints(testBundle, 2, 1502);

		assertEquals(2, testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").size());
		this.assertBridgePort(testBundle, instance.properties.get("MODBUS_ID").getAsString(), 1502);
		this.assertBridgePort(testBundle, instance.properties.get("MODBUS_ID_CP_2").getAsString(), 1503);
		testBundle.assertNoValidationErrors();
	}

	@Test
	void testUpdateBasePortOfExistingInstallation() throws Exception {
		final var testBundle = this.createEmptyTestBundle();
		final var instance = this.installChargingPoints(testBundle, 2, null);
		final var modbusId = instance.properties.get("MODBUS_ID").getAsString();
		final var modbusIdCp2 = instance.properties.get("MODBUS_ID_CP_2").getAsString();
		this.assertBridgePort(testBundle, modbusId, 502);
		this.assertBridgePort(testBundle, modbusIdCp2, 503);

		final var properties = instance.properties.deepCopy();
		properties.addProperty("MODBUS_PORT", 1502);
		final var updated = testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
				new UpdateAppInstance.Request(instance.instanceId, instance.alias, properties)).instance();

		assertEquals(modbusId, updated.properties.get("MODBUS_ID").getAsString());
		assertEquals(modbusIdCp2, updated.properties.get("MODBUS_ID_CP_2").getAsString());
		assertEquals(1502, updated.properties.get("MODBUS_PORT").getAsInt());
		assertEquals(2, testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").size());
		this.assertBridgePort(testBundle, modbusId, 1502);
		this.assertBridgePort(testBundle, modbusIdCp2, 1503);
		testBundle.assertNoValidationErrors();
	}

	@ParameterizedTest
	@CsvSource({ "1, 1", "1, 65534", "2, 1", "2, 65534" })
	void testValidPortBoundaries(int numberOfChargingStations, int port) throws Exception {
		final var testBundle = this.createEmptyTestBundle();
		final var instance = this.installChargingPoints(testBundle, numberOfChargingStations, port);

		this.assertBridgePort(testBundle, instance.properties.get("MODBUS_ID").getAsString(), port);
		if (numberOfChargingStations == 2) {
			this.assertBridgePort(testBundle, instance.properties.get("MODBUS_ID_CP_2").getAsString(), port + 1);
		}
		testBundle.assertNoValidationErrors();
	}

	@ParameterizedTest
	@CsvSource({ "1, 0", "2, 0", "1, 65535", "2, 65535", "1, 65536", "2, 65536" })
	void testInvalidPortsAreRejected(int numberOfChargingStations, int port) throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var error = assertThrows(OpenemsNamedException.class,
				() -> this.installChargingPoints(testBundle, numberOfChargingStations, port));
		assertTrue(error.getMessage().contains("Modbus port"));
		assertTrue(testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").isEmpty());
	}

	@Test
	void testUpdateRejectsInvalidBasePortWithoutChangingExistingInstallation() throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var single = this.installChargingPoints(testBundle, 1, 65534);
		final var vehicle2 = this.addVehicle(testBundle, "Vehicle 2");
		final var properties = single.properties.deepCopy();
		properties.addProperty("NUMBER_OF_CHARGING_STATIONS", 2);
		properties.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString());
		properties.addProperty("MODBUS_PORT", 65535);
		final var error = assertThrows(OpenemsNamedException.class,
				() -> testBundle.sut.handleUpdateAppInstanceRequest(DUMMY_ADMIN,
						new UpdateAppInstance.Request(single.instanceId, single.alias, properties)));
		assertTrue(error.getMessage().contains("Modbus port"));
		assertEquals(1, testBundle.componentManger.getEdgeConfig().getComponentsByFactory("Bridge.Modbus.Tcp").size());
		this.assertBridgePort(testBundle, single.properties.get("MODBUS_ID").getAsString(), 65534);
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 3 })
	void testInvalidNumberOfChargingStationsIsRejected(int numberOfChargingStations) throws Exception {
		final var testBundle = this.createEmptyTestBundle();

		final var error = assertThrows(OpenemsNamedException.class,
				() -> this.installChargingPoints(testBundle, numberOfChargingStations, 502));
		assertTrue(error.getMessage().contains("Number of charging stations"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "VEHICLE_ID", "CAPACITY" })
	void testBrokenVehicleDoesNotBlockTestOrDeleteConfiguration(String brokenProperty) throws Exception {
		final var testBundle = this.createEmptyTestBundle();
		final var instance = this.installChargingPoints(testBundle, 1, null);
		final var vehicleId = UUID.fromString(instance.properties.get("ELECTRIC_VEHICLE_ID").getAsString());
		final var vehicle = testBundle.appManagerUtil.findInstanceById(vehicleId).orElseThrow();
		vehicle.properties.addProperty(brokenProperty, "invalid");

		for (var target : List.of(ConfigurationTarget.ADD, ConfigurationTarget.UPDATE, ConfigurationTarget.VALIDATE)) {
			assertThrows(OpenemsNamedException.class,
					() -> this.app.getAppConfiguration(target, instance.properties, Language.DEFAULT));
		}
		for (var target : List.of(ConfigurationTarget.TEST, ConfigurationTarget.DELETE)) {
			final var configuration = this.app.getAppConfiguration(target, instance.properties, Language.DEFAULT);
			assertEquals(3, configuration.getComponents().size());
		}
	}

	@Test
	void testDeleteWithMissingVehicleComponent() throws Exception {
		final var testBundle = this.createEmptyTestBundle();
		final var instance = this.installChargingPoints(testBundle, 1, null);
		final var vehicleId = UUID.fromString(instance.properties.get("ELECTRIC_VEHICLE_ID").getAsString());
		final var vehicle = testBundle.appManagerUtil.findInstanceById(vehicleId).orElseThrow();
		vehicle.properties.addProperty("VEHICLE_ID", "invalid");

		testBundle.sut.handleDeleteAppInstanceRequest(DUMMY_ADMIN, new DeleteAppInstance.Request(instance.instanceId));
		assertTrue(testBundle.appManagerUtil.findInstanceById(instance.instanceId).isEmpty());
		assertTrue(testBundle.componentManger.getEdgeConfig().getComponent("evcs0").isEmpty());
		assertTrue(testBundle.componentManger.getEdgeConfig().getComponent("ctrlEvseSingle0").isEmpty());
		assertTrue(testBundle.componentManger.getEdgeConfig().getComponent("modbus0").isEmpty());
	}

	private OpenemsAppInstance installChargingPoints(AppManagerTestBundle testBundle, int numberOfChargingStations,
			Integer modbusPort) throws Exception {
		final var vehicle1 = this.addVehicle(testBundle, "Vehicle 1");
		final var properties = JsonUtils.buildJsonObject() //
				.addProperty("NUMBER_OF_CHARGING_STATIONS", numberOfChargingStations) //
				.addProperty("IP", "192.168.25.11") //
				.addProperty("ELECTRIC_VEHICLE_ID", vehicle1.instanceId.toString()) //
				.onlyIf(modbusPort != null, b -> b.addProperty("MODBUS_PORT", modbusPort)) //
				.build();
		if (numberOfChargingStations == 2) {
			final var vehicle2 = this.addVehicle(testBundle, "Vehicle 2");
			properties.addProperty("ELECTRIC_VEHICLE_ID_CP_2", vehicle2.instanceId.toString());
		}
		return testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN,
						new AddAppInstance.Request(AppMennekesEvse.APP_EVSE_MENNEKES, "key", "Mennekes", properties))
				.instance();
	}

	private OpenemsAppInstance addVehicle(AppManagerTestBundle testBundle, String alias) throws Exception {
		return testBundle.sut
				.handleAddAppInstanceRequest(DUMMY_ADMIN, new AddAppInstance.Request("App.Evse.ElectricVehicle.Generic",
						"key", alias, JsonUtils.buildJsonObject().build()))
				.instance();
	}

	private AppManagerTestBundle createEmptyTestBundle() throws Exception {
		final var testBundle = new AppManagerTestBundle(null, null, t -> List.of(//
				this.app = Apps.mennekesEvse(t), //
				Apps.genericVehicle(t), //
				Apps.clusterEvse(t) //
		), null, new AppManagerTestBundle.PseudoComponentManagerFactory());
		final var componentTask = testBundle.addComponentAggregateTask();
		testBundle.addSchedulerByCentralOrderAggregateTask(componentTask);
		testBundle.addEvseAggregateTask();
		return testBundle;
	}

}
