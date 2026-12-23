package io.openems.edge.io.shelly.shellyplugmgen3;

import static io.openems.common.types.MeterType.PRODUCTION;
import static io.openems.edge.common.type.Phase.SinglePhase.L1;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Inet4Address;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpBundle;
import io.openems.common.test.DummyConfigurationAdmin;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleServiceDefinition;
import io.openems.edge.bridge.http.cycle.dummy.DummyCycleSubscriber;
import io.openems.edge.common.mdns.MDnsDiscovery;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.io.shelly.common.HttpBridgeShellyService;
import io.openems.edge.io.shelly.common.gen2.IoGen2ShellyBase;
import io.openems.edge.meter.api.ElectricityMeter;
import io.openems.edge.timedata.test.DummyTimedata;

public class IoShellyPlugMGen3ImplMdnsFallbackTest {

	private static final String MDNS_NAME = "shellyplugmg3-XYZ";
	private static final String STATUS_URL_10 = "http://192.168.1.10/rpc/Shelly.GetStatus";
	private static final String STATUS_URL_20 = "http://192.168.1.20/rpc/Shelly.GetStatus";

	private static final String STATUS_JSON = """
			{
			  "sys": {
			    "available_updates": {}
			  },
			  "switch:0": {
			    "current": 1.234,
			    "voltage": 231.5,
			    "output": false,
			    "apower": 789.1
			  }
			}
			""";

	/**
	 * Startup fallback, same-IP resolve (no config write) and mDNS loss in one
	 * flow.
	 */
	@Test
	void testMdnsFallbackFlow() throws Exception {
		final var http = DummyBridgeHttpBundle.of();
		final var cycle = new DummyCycleSubscriber();
		final var mdns = new FakeMdnsDiscovery();
		final var cm = new DummyConfigurationAdmin();
		final var sut = new IoShellyPlugMGen3Impl();

		this.newTest(sut, http, cycle, mdns, cm, "192.168.1.10") //

				// no mDNS event at all (dead device-mDNS after Edge restart):
				// connected immediately via the configured IP
				.next(new TestCase("Startup fallback without mDNS event") //
						.onBeforeProcessImage(() -> this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_10)) //
						.output(IoGen2ShellyBase.ChannelId.SLAVE_COMMUNICATION_FAILED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 789)) //

				// mDNS resolves to the same IP -> connection works, no config write
				.next(new TestCase("mDNS resolves to same IP -> no config write") //
						.onBeforeProcessImage(() -> {
							mdns.fireResolved("192.168.1.10");
							this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_10);
						}) //
						.onAfterProcessImage(() -> assertEquals(0, this.changeCount(cm)))) //

				// mDNS lost -> fallback to the last known IP
				.next(new TestCase("mDNS lost -> fallback via last known IP") //
						.onBeforeProcessImage(() -> {
							mdns.fireRemoved();
							this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_10);
						}) //
						.output(IoGen2ShellyBase.ChannelId.SLAVE_COMMUNICATION_FAILED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 789));
	}

	/**
	 * Changed device IP: persisted only; fallback then uses the new IP.
	 */
	@Test
	void testChangedDeviceIpIsPersistedOnResolve() throws Exception {
		final var http = DummyBridgeHttpBundle.of();
		final var cycle = new DummyCycleSubscriber();
		final var mdns = new FakeMdnsDiscovery();
		final var cm = new DummyConfigurationAdmin();
		final var sut = new IoShellyPlugMGen3Impl();

		this.newTest(sut, http, cycle, mdns, cm, "192.168.1.10") //

				// initial cycle still polls the configured (old) IP
				.next(new TestCase("Initial request to old configured IP") //
						.onBeforeProcessImage(() -> {
							final var oldIpCall = http.expect(STATUS_URL_10).toBeCalled();
							http.forceNextSuccessfulResult(HttpResponse.ok(STATUS_JSON));
							cycle.triggerNextCycle();
							assertTrue(oldIpCall.get(), "Expected initial status call to old IP " + STATUS_URL_10);
						}) //
						.output(IoGen2ShellyBase.ChannelId.SLAVE_COMMUNICATION_FAILED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 789)) //

				// device IP changed -> persisted, no direct subscribe (DS re-activates)
				.next(new TestCase("Changed device IP is persisted") //
						.onBeforeProcessImage(() -> {
							mdns.fireResolved("192.168.1.20");
							final var statusCall = http.expect(STATUS_URL_20).toBeCalled();
							final var oldIpCall = http.expect(STATUS_URL_10).toBeCalled();
							cycle.triggerNextCycle();
							assertFalse(statusCall.get());
							assertTrue(oldIpCall.get(), "Request still goes to old IP before switch to new mDNS IP");
						}) //
						.onAfterProcessImage(() -> {
							final var config = (DummyConfigurationAdmin.DummyConfiguration) cm.getConfiguration("io0",
									"?");
							final var props = config.getProperties();
							assertEquals(1, config.getChangeCount()); // exactly one write
							assertEquals("192.168.1.20", props.get("ip")); // only 'ip' changed
							assertEquals(MDNS_NAME, props.get("mdnsName")); // others preserved
							assertTrue(props.get("phase") != null);
							assertTrue(props.get("type") != null);
						})) //

				// mDNS lost -> fallback to the NEW IP
				.next(new TestCase("mDNS lost -> fallback to new IP") //
						.onBeforeProcessImage(() -> {
							mdns.fireRemoved();
							this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_20);
						}) //
						.output(IoGen2ShellyBase.ChannelId.SLAVE_COMMUNICATION_FAILED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, 789));
	}

	private ComponentTest newTest(IoShellyPlugMGen3Impl sut, DummyBridgeHttpBundle http, DummyCycleSubscriber cycle,
			FakeMdnsDiscovery mdns, DummyConfigurationAdmin cm, String ip) throws Exception {
		return new ComponentTest(sut) //
				.addReference("httpBridgeFactory", http.factory()) //
				.addReference("httpBridgeCycleServiceDefinition", new HttpBridgeCycleServiceDefinition(cycle)) //
				.addReference("httpBridgeShellyServiceDefinition",
						new HttpBridgeShellyService.HttpBridgeShellyServiceDefinition()) //
				.addReference("timedata", new DummyTimedata("timedata0")) //
				.addReference("mDnsDiscovery", mdns) //
				.addReference("configurationAdmin", cm) //
				.activate(MyConfig.create() //
						.setId("io0") //
						.setPhase(L1) //
						.setMdnsName(MDNS_NAME) //
						.setIp(ip) //
						.setType(PRODUCTION) //
						.setInvert(false) //
						.build());
	}

	private void assertSuccessfulStatusCall(DummyBridgeHttpBundle http, DummyCycleSubscriber cycle, String url) {
		final var statusCall = http.expect(url).toBeCalled();
		http.forceNextSuccessfulResult(HttpResponse.ok(STATUS_JSON));
		cycle.triggerNextCycle();
		assertTrue(statusCall.get(), "Expected successful status call to " + url);
	}

	private long changeCount(DummyConfigurationAdmin cm) throws Exception {
		return ((DummyConfigurationAdmin.DummyConfiguration) cm.getConfiguration("io0", "?")).getChangeCount();
	}

	private static class FakeMdnsDiscovery implements MDnsDiscovery {
		private Consumer<MDnsEvent> callback;

		@Override
		public AutoCloseable subscribeService(String serviceType, Consumer<MDnsEvent> onChange) {
			this.callback = onChange;
			return () -> {
			};
		}

		@Override
		public AutoCloseable subscribeService(String serviceType, String serviceName, Consumer<MDnsEvent> onChange) {
			this.callback = onChange;
			return () -> {
			};
		}

		void fireResolved(String ip) throws Exception {
			this.callback.accept(new MDnsEvent.ServiceResolved(MDNS_NAME, Instant.now(),
					List.of((Inet4Address) Inet4Address.getByName(ip)), Map.of()));
		}

		void fireRemoved() {
			this.callback.accept(new MDnsEvent.ServiceRemoved(MDNS_NAME, Instant.now()));
		}
	}
}
