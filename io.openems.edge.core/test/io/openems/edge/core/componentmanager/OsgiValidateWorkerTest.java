package io.openems.edge.core.componentmanager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.osgi.framework.Bundle;
import org.osgi.service.component.runtime.dto.ComponentConfigurationDTO;
import org.osgi.service.component.runtime.dto.ComponentDescriptionDTO;

import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyServiceComponentRuntime;
import io.openems.edge.core.componentmanager.tracker.TrackedComponents;

class OsgiValidateWorkerTest {

	@Test
	void testConfigurationWithoutId() throws Exception {
		final var parent = new ComponentManagerImpl();
		// not activated, to avoid interference with its background workers
		new ComponentTest(parent) //
				.addReference("cm", new DummyConfigurationAdmin()) //
				.addReference("components", new TrackedComponents()) //
				.addReference("serviceComponentRuntime", new DummyServiceComponentRuntime() {

					@Override
					public Collection<ComponentDescriptionDTO> getComponentDescriptionDTOs(Bundle... bundles) {
						final var description = new ComponentDescriptionDTO();
						description.serviceInterfaces = new String[] { OpenemsComponent.class.getName() };
						return List.of(description);
					}

					@Override
					public Collection<ComponentConfigurationDTO> getComponentConfigurationDTOs(
							ComponentDescriptionDTO description) {
						return List.of(//
								unsatisfiedConfiguration(Map.of()), //
								unsatisfiedConfiguration(Map.of("id", "ess0")));
					}
				});

		final var sut = new OsgiValidateWorker(parent);
		sut.forever();

		assertEquals("Defective:ess0[Missing required configuration]", sut.debugLog());
		assertTrue(parent.getConfigNotActivatedChannel().getNextValue().get());
	}

	private static ComponentConfigurationDTO unsatisfiedConfiguration(Map<String, Object> properties) {
		final var configuration = new ComponentConfigurationDTO();
		configuration.properties = properties;
		configuration.state = ComponentConfigurationDTO.UNSATISFIED_CONFIGURATION;
		return configuration;
	}

}
