package io.openems.backend.core.timedatamanager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;

import io.openems.backend.common.timedata.TimedataManager;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.types.ChannelAddress;

class QueryHistoricEnergyTest {

	private TimedataManager timedataManager;

	private static final ChannelAddress CHANNEL_1 = new ChannelAddress("comp1", "Channel1");
	private static final ChannelAddress CHANNEL_2 = new ChannelAddress("comp1", "Channel2");
	private static final ChannelAddress CHANNEL_UNDEFINED = new ChannelAddress("some0", "RandomChannel");

	@BeforeEach
	void before() {
		final var timedata0 = DummyTimedata.create() //
				.setId("timedata0") //
				.setQueryHistoricEnergyFromPredefinedData(Map.of(//
						ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC")),
						Map.<ChannelAddress, JsonElement>of(CHANNEL_1, new JsonPrimitive(50)) //
				)) //
				.build();

		final var timedata1 = DummyTimedata.create() //
				.setId("timedata1") //
				.setQueryHistoricEnergyFromPredefinedData(Map.of(//
						ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC")), Map.<ChannelAddress, JsonElement>of(//
								CHANNEL_1, new JsonPrimitive(100), //
								CHANNEL_2, new JsonPrimitive(200)) //
				)) //
				.build();

		var timedataManager = new TimedataManagerImpl();
		timedataManager.activate(MyConfig.create() //
				.setTimedataIds(timedata0.id(), timedata1.id()) //
				.build());

		timedataManager.addTimedata(timedata0);
		timedataManager.addTimedata(timedata1);

		this.timedataManager = timedataManager;
	}

	@Test
	void testFirstResult() throws Exception {
		final var from = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
		final var to = ZonedDateTime.of(2000, 1, 1, 0, 5, 0, 0, ZoneId.of("UTC"));
		final var result = this.timedataManager.queryHistoricEnergy("edge0", from, to, Set.of(CHANNEL_1));

		assertEquals(1, result.size());
		assertEquals(new JsonPrimitive(50), result.get(CHANNEL_1));
	}

	@Test
	void testNoneAreAvailable() throws Exception {
		final var from = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
		final var to = ZonedDateTime.of(2000, 1, 1, 0, 5, 0, 0, ZoneId.of("UTC"));
		assertThrows(OpenemsNamedException.class,
				() -> this.timedataManager.queryHistoricEnergy("edge0", from, to, Set.of(CHANNEL_UNDEFINED)));
	}

	@Test
	void testFirstPossibleResult() throws Exception {
		final var from = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
		final var to = ZonedDateTime.of(2000, 1, 1, 0, 5, 0, 0, ZoneId.of("UTC"));
		final var result = this.timedataManager.queryHistoricEnergy("edge0", from, to, Set.of(CHANNEL_1, CHANNEL_2));

		assertEquals(2, result.size());
		assertEquals(new JsonPrimitive(50), result.get(CHANNEL_1));
		assertEquals(new JsonPrimitive(200), result.get(CHANNEL_2));
	}

	@Test
	void testOnlySecondAvailable() throws Exception {
		final var from = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
		final var to = ZonedDateTime.of(2000, 1, 1, 0, 5, 0, 0, ZoneId.of("UTC"));
		final var result = this.timedataManager.queryHistoricEnergy("edge0", from, to, Set.of(CHANNEL_2));

		assertEquals(1, result.size());
		assertEquals(new JsonPrimitive(200), result.get(CHANNEL_2));
	}

	@Test
	void testSomeChannelsAreAvailable() throws Exception {
		final var from = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
		final var to = ZonedDateTime.of(2000, 1, 1, 0, 5, 0, 0, ZoneId.of("UTC"));
		final var result = this.timedataManager.queryHistoricEnergy("edge0", from, to,
				Set.of(CHANNEL_1, CHANNEL_UNDEFINED));

		assertEquals(2, result.size());
		assertEquals(new JsonPrimitive(50), result.get(CHANNEL_1));
		assertEquals(JsonNull.INSTANCE, result.get(CHANNEL_UNDEFINED));
	}

}
