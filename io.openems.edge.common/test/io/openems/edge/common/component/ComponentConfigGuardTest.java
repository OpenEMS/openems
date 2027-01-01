package io.openems.edge.common.component;

import static io.openems.edge.common.test.DummyUser.DUMMY_OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.request.UpdateComponentConfigRequest.Property;
import io.openems.common.jsonrpc.type.UpdateComponentConfig;

class ComponentConfigGuardTest {

	@Test
	void ownerMayUpdateSurplusEssHasPriorityOnEvseCluster() throws Exception {
		final var request = new UpdateComponentConfig.Request("ctrlEvseCluster0", List.of(//
				new Property("surplusEssHasPriority", true)));

		final var filtered = ComponentConfigGuard.assertUpdatableAndFilter(//
				DUMMY_OWNER, "updateComponentConfig", "Evse.Controller.Cluster", request);

		assertEquals(1, filtered.properties().size());
		assertEquals("surplusEssHasPriority", filtered.properties().getFirst().name());
	}

	@Test
	void ownerCannotUpdateOtherPropertiesOnEvseCluster() throws Exception {
		final var deniedOnly = new UpdateComponentConfig.Request("ctrlEvseCluster0", List.of(//
				new Property("nonexistentProperty", true)));

		assertThrows(OpenemsNamedException.class, () -> ComponentConfigGuard.assertUpdatableAndFilter(//
				DUMMY_OWNER, "updateComponentConfig", "Evse.Controller.Cluster", deniedOnly));

		final var mixed = new UpdateComponentConfig.Request("ctrlEvseCluster0", List.of(//
				new Property("surplusEssHasPriority", true), //
				new Property("nonexistentProperty", true)));

		final var filtered = ComponentConfigGuard.assertUpdatableAndFilter(//
				DUMMY_OWNER, "updateComponentConfig", "Evse.Controller.Cluster", mixed);

		assertEquals(1, filtered.properties().size());
		assertEquals("surplusEssHasPriority", filtered.properties().getFirst().name());
	}

}
