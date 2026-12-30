package io.openems.edge.timedata.influxdb;

import static io.openems.common.channel.PersistencePriority.MEDIUM;
import static io.openems.shared.influxdb.QueryLanguageConfig.INFLUX_QL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.oem.DummyOpenemsEdgeOem;
import io.openems.common.timedata.Resolution;
import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyCycle;

class TimedataInfluxDbImplTest {

	@Test
	void test() throws Exception {
		new ComponentTest(new TimedataInfluxDbImpl()) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("cycle", new DummyCycle(1000)) //
				.addReference("oem", new DummyOpenemsEdgeOem()) //
				.activate(MyConfig.create() //
						.setId("influx0") //
						.setQueryLanguage(INFLUX_QL) //
						.setUrl("http://localhost:8086") //
						.setOrg("-") //
						.setApiKey("username:password") //
						.setBucket("database/retentionPolicy") //
						.setMeasurement("data") //
						.setNoOfCycles(1) //
						.setMaxQueueSize(5000) //
						.setReadOnly(false) //
						.setPersistencePriority(MEDIUM) //
						.build()) //
				.next(new TestCase()) //
		;
	}

	@Test
	void testGetLatestValueWithUnreachableDatabase() throws Exception {
		final var sut = new TimedataInfluxDbImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("cycle", new DummyCycle(1000)) //
				.addReference("oem", new DummyOpenemsEdgeOem()) //
				.activate(MyConfig.create() //
						.setId("influx0") //
						.setQueryLanguage(INFLUX_QL) //
						.setUrl("http://localhost:1") // nothing listens on this port
						.setOrg("-") //
						.setApiKey("username:password") //
						.setBucket("database/retentionPolicy") //
						.setMeasurement("data") //
						.setNoOfCycles(1) //
						.setMaxQueueSize(5000) //
						.setReadOnly(true) //
						.setPersistencePriority(MEDIUM) //
						.build());

		// Reads are refused at first; later ones are partly blocked by the RandomLimit
		for (var i = 0; i < 20; i++) {
			final var future = sut.getLatestValue(new ChannelAddress("meter0", "ActiveProductionEnergy"));
			final var exception = assertThrows(CompletionException.class, future::join);
			assertInstanceOf(OpenemsException.class, exception.getCause());
		}
	}

	@Test
	void testQueriesWhenDisabled() throws Exception {
		final var sut = new TimedataInfluxDbImpl();
		new ComponentTest(sut) //
				.addReference("componentManager", new DummyComponentManager()) //
				.addReference("cycle", new DummyCycle(1000)) //
				.addReference("oem", new DummyOpenemsEdgeOem()) //
				.activate(MyConfig.create() //
						.setId("influx0") //
						.setEnabled(false) //
						.setQueryLanguage(INFLUX_QL) //
						.setUrl("http://localhost:8086") //
						.setOrg("-") //
						.setApiKey("username:password") //
						.setBucket("database/retentionPolicy") //
						.setMeasurement("data") //
						.setNoOfCycles(1) //
						.setMaxQueueSize(5000) //
						.setReadOnly(true) //
						.setPersistencePriority(MEDIUM) //
						.build());

		final var channel = new ChannelAddress("meter0", "ActiveProductionEnergy");
		final var channels = Set.of(channel);
		final var fromDate = ZonedDateTime.parse("2026-01-01T00:00:00Z");
		final var toDate = ZonedDateTime.parse("2026-01-02T00:00:00Z");
		final var resolution = new Resolution(5, ChronoUnit.MINUTES);

		assertFalse(sut.isEnabled());
		assertThrows(OpenemsException.class, () -> sut.queryHistoricData(null, fromDate, toDate, channels, resolution));
		assertThrows(OpenemsException.class, () -> sut.queryHistoricEnergy(null, fromDate, toDate, channels));
		assertThrows(OpenemsException.class,
				() -> sut.queryHistoricEnergyPerPeriod(null, fromDate, toDate, channels, resolution));
		assertEquals(Optional.empty(), sut.getLatestValue(channel).join());
	}

}
