package io.openems.edge.core.appmanager;

import static io.openems.edge.common.test.DummyUser.DUMMY_ADMIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.osgi.service.event.Event;

import com.google.common.collect.ImmutableList;

import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.ess.AppEssSingle;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;
import io.openems.edge.core.appmanager.validator.CheckCommercial50Gen3;
import io.openems.edge.core.appmanager.validator.CheckHome;
import io.openems.edge.core.appmanager.validator.Checkable;
import io.openems.edge.ess.test.DummyManagedSymmetricEss;

class ResolveEssSingleControllerTest {

	private AppManagerTestBundle appManagerTestBundle;
	private AppEssSingle appEssSingle;

	@BeforeEach
	void setUp() throws Exception {
		this.appManagerTestBundle = new AppManagerTestBundle(null, null, t -> {
			return ImmutableList.of(//
					this.appEssSingle = Apps.essSingle(t) //
			);
		}, null, new AppManagerTestBundle.PseudoComponentManagerFactory());
		final var componentTask = this.appManagerTestBundle.addComponentAggregateTask();
		this.appManagerTestBundle.addSchedulerByCentralOrderAggregateTask(componentTask);
	}

	@Test
	void testInstallsWhenHomeBetaEss0AndAppBound() throws Exception {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();

		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
		final var instance = this.appManagerTestBundle.sut.getInstantiatedApps().getFirst();
		assertEquals(AppEssSingle.APP_ID, instance.appId);
		assertEquals("ess0", instance.properties.get(AppEssSingle.Property.ESS_ID.name()).getAsString());

		final var component = this.appManagerTestBundle.componentManger.getEdgeConfig()
				.getComponent("ctrlEssSingle0");
		assertTrue(component.isPresent());
		assertEquals("ess0", component.get().getProperty("ess.id").orElseThrow().getAsString());
		assertTrue(this.appManagerTestBundle.componentUtil.getSchedulerIds().contains("ctrlEssSingle0"));
	}

	@Test
	void testInstallsWhenCommercialBetaEss0AndAppBound() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, false);
		this.registerCheckable(CheckCommercial50Gen3.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();

		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testDoesNotInstallWhenNotBeta() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.STABLE);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();

		assertEquals(0, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testDoesNotInstallWhenNeitherHomeNorCommercial() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, false);
		this.registerCheckable(CheckCommercial50Gen3.COMPONENT_NAME, false);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();

		assertEquals(0, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testDoesNotInstallWithoutEss0() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		testExecutor.runAll();

		assertEquals(0, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testDoesNotInstallTwiceWhenAlreadyInstalled() throws Exception {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		this.appManagerTestBundle.sut.handleAddAppInstanceRequest(DUMMY_ADMIN,
				new AddAppInstance.Request(AppEssSingle.APP_ID, "key", "ESS Single", JsonUtils.buildJsonObject() //
						.addProperty(AppEssSingle.Property.ESS_ID.name(), "ess0") //
						.build()));

		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();

		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testInstallsWhenSwitchingToBeta() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.STABLE);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();
		assertEquals(0, this.appManagerTestBundle.sut.getInstantiatedApps().size());

		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		resolver.handleEvent(new Event(EdgeEventConstants.TOPIC_CONFIG_UPDATE, Map.of()));
		testExecutor.runAll();
		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	@Test
	void testInstallsWhenEss0BoundLater() {
		this.appManagerTestBundle.meta.withEnvironment(Environment.BETA);
		this.registerCheckable(CheckHome.COMPONENT_NAME, true);
		final var testExecutor = new TestExecutor();
		final var resolver = new ResolveEssSingleController(this.appManagerTestBundle.sut,
				this.appManagerTestBundle.meta, this.appManagerTestBundle.getCheckableFactory(), testExecutor);

		resolver.bindApp(this.appEssSingle);
		testExecutor.runAll();
		assertEquals(0, this.appManagerTestBundle.sut.getInstantiatedApps().size());

		resolver.bindEss(new DummyManagedSymmetricEss("ess0"));
		testExecutor.runAll();
		assertEquals(1, this.appManagerTestBundle.sut.getInstantiatedApps().size());
	}

	private void registerCheckable(String componentName, boolean result) {
		this.appManagerTestBundle.addCheckable(componentName, _ -> {
			final var checkable = new DummyValidator.TestCheckable();
			checkable.setProperties(DummyValidator.testCheckable(() -> result).properties());
			return (Checkable) checkable;
		});
	}

	private static class TestExecutor implements Executor {

		private final List<Runnable> tasks = new ArrayList<>();

		@Override
		public void execute(Runnable command) {
			this.tasks.add(command);
		}

		public void runAll() {
			this.tasks.forEach(Runnable::run);
			this.tasks.clear();
		}

	}

}
