package io.openems.edge.io.shelly.shellyplusaddon;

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

public class IoShellyPlusAddOnImplMdnsTest {

	private static final String MDNS_NAME = "shellyplusaddon-XYZ";
	private static final String STATUS_URL_10 = "http://192.168.1.10/rpc/Shelly.GetStatus";
	private static final String STATUS_URL_20 = "http://192.168.1.20/rpc/Shelly.GetStatus";

	private static final String STATUS_JSON = """
			{
			   "temperature:100":{"id":100,"tC":22.5,"tF":72.5},
			   "sys":{"mac":"80646FE34998"},
			   "wifi":{"sta_ip":"192.168.1.10","status":"got ip"}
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
		final var sut = new IoShellyPlusAddOnImpl();

		this.newTest(sut, http, cycle, mdns, cm, "192.168.1.10") //

				// no mDNS event at all: connected immediately via the configured IP
				.next(new TestCase("Startup fallback without mDNS event") //
						.onBeforeProcessImage(() -> this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_10)) //
						.onAfterProcessImage(() -> {
							assertEquals(225, value(sut, "Temperature100"));
							assertEquals(false, sut.getSlaveCommunicationFailed().get());
						})) //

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
						.onAfterProcessImage(() -> {
							assertEquals(225, value(sut, "Temperature100"));
							assertEquals(false, sut.getSlaveCommunicationFailed().get());
						})) //

				.deactivate();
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
		final var sut = new IoShellyPlusAddOnImpl();

		this.newTest(sut, http, cycle, mdns, cm, "192.168.1.10") //

				// initial cycles still poll the configured (old) IP
				.next(new TestCase("Initial request to old configured IP") //
						.onBeforeProcessImage(() -> this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_10)) //
						.onAfterProcessImage(() -> assertEquals(225, value(sut, "Temperature100")))) //

				// device IP changed -> persisted, no direct subscribe (DS re-activates)
				.next(new TestCase("Changed device IP is persisted") //
						.onBeforeProcessImage(() -> {
							mdns.fireResolved("192.168.1.20");
							final var statusCall = http.expect(STATUS_URL_20).toBeCalled();
							final var oldIpCall = http.expect(STATUS_URL_10).toBeCalled();
							this.triggerFetch(cycle);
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
						})) //

				// mDNS lost -> fallback to the NEW IP
				.next(new TestCase("mDNS lost -> fallback to new IP") //
						.onBeforeProcessImage(() -> {
							mdns.fireRemoved();
							this.assertSuccessfulStatusCall(http, cycle, STATUS_URL_20);
						}) //
						.onAfterProcessImage(() -> {
							assertEquals(225, value(sut, "Temperature100"));
							assertEquals(false, sut.getSlaveCommunicationFailed().get());
						})) //

				.deactivate();
	}

	private ComponentTest newTest(IoShellyPlusAddOnImpl sut, DummyBridgeHttpBundle http, DummyCycleSubscriber cycle,
			FakeMdnsDiscovery mdns, DummyConfigurationAdmin cm, String ip) throws Exception {
		return new ComponentTest(sut) //
				.addReference("httpBridgeFactory", http.factory()) //
				.addReference("httpBridgeCycleServiceDefinition", new HttpBridgeCycleServiceDefinition(cycle)) //
				.addReference("mDnsDiscovery", mdns) //
				.addReference("configurationAdmin", cm) //
				.activate(MyConfig.create() //
						.setId("io0") //
						.setMdnsName(MDNS_NAME) //
						.setIp(ip) //
						.setAutoDetect(true) //
						.build());
	}

	/**
	 * Advances the dummy cycle so that one HTTP request is executed. The component
	 * subscribes every 2 cycles, so two cycle events are needed per fetch.
	 *
	 * @param cycle the dummy cycle subscriber
	 */
	private void triggerFetch(DummyCycleSubscriber cycle) {
		cycle.triggerNextCycle();
		cycle.triggerNextCycle();
	}

	private void assertSuccessfulStatusCall(DummyBridgeHttpBundle http, DummyCycleSubscriber cycle, String url) {
		final var statusCall = http.expect(url).toBeCalled();
		http.forceNextSuccessfulResult(HttpResponse.ok(STATUS_JSON));
		this.triggerFetch(cycle);
		assertTrue(statusCall.get(), "Expected successful status call to " + url);
	}

	private long changeCount(DummyConfigurationAdmin cm) throws Exception {
		return ((DummyConfigurationAdmin.DummyConfiguration) cm.getConfiguration("io0", "?")).getChangeCount();
	}

	private static Object value(io.openems.edge.common.component.OpenemsComponent component, String address) {
		try {
			return component.channel(address).value().get();
		} catch (IllegalArgumentException e) {
			return "NO_CHANNEL";
		}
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
