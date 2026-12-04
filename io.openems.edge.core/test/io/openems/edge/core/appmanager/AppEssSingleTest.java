package io.openems.edge.core.appmanager;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;

import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.ess.AppEssSingle;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;

class AppEssSingleTest {

	private AppManagerTestBundle appManagerTestBundle;
	@SuppressWarnings("unused")
	private AppEssSingle appEssSingle;

	@BeforeEach
	void setUp() throws Exception {
		this.appManagerTestBundle = new AppManagerTestBundle(null, null, //
				t -> {
					return ImmutableList.of(//
							this.appEssSingle = Apps.essSingle(t) //
					);
				}, null, new AppManagerTestBundle.PseudoComponentManagerFactory());
		final var componentTask = this.appManagerTestBundle.addComponentAggregateTask();
		this.appManagerTestBundle.addSchedulerByCentralOrderAggregateTask(componentTask);
	}

	@Test
	void testInstallAndValidate() throws Exception {
		final var response = this.appManagerTestBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request(AppEssSingle.APP_ID, "key", "ESS Single", JsonUtils.buildJsonObject() //
						.addProperty(AppEssSingle.Property.ESS_ID.name(), "ess0") //
						.build()));

		assertNotNull(response.instance());
		assertEquals(0, response.warnings().size());
		this.appManagerTestBundle.assertInstalledApps(1);

		final var component = this.appManagerTestBundle.componentManger.getEdgeConfig().getComponent("ctrlEssSingle0");
		assertTrue(component.isPresent());
		assertEquals(AppEssSingle.CTRL_ESS_SINGLE_FACTORY_ID, component.get().getFactoryId());
		assertEquals("ess0", component.get().getProperty("ess.id").orElseThrow().getAsString());
		assertTrue(component.get().getProperty("enabled").orElseThrow().getAsBoolean());

		final var schedulerIds = this.appManagerTestBundle.componentUtil.getSchedulerIds();
		assertTrue(schedulerIds.contains("ctrlEssSingle0"));

		this.appManagerTestBundle.assertNoValidationErrors();
	}

}
