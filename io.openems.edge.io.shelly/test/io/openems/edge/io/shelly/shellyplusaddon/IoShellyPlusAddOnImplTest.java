package io.openems.edge.io.shelly.shellyplusaddon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.dummy.DummyBridgeHttpBundle;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleServiceDefinition;
import io.openems.edge.bridge.http.cycle.dummy.DummyCycleSubscriber;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;

public class IoShellyPlusAddOnImplTest {

	/** A Shelly.GetStatus response of an AddOn with several sensors attached. */
	private static final String STATUS = """
			{
			   "ble":{},
			   "cloud":{"connected":true},
			   "temperature:100":{"id":100,"tC":22.5,"tF":72.5},
			   "temperature:101":{"id":101,"tC":-5.0,"tF":23.0},
			   "humidity:100":{"id":100,"rh":48.3},
			   "voltmeter:100":{"id":100,"voltage":3.21},
			   "input:100":{"id":100,"state":true},
			   "input:0":{"id":0,"state":false},
			   "sys":{"mac":"80646FE34998","restart_required":false},
			   "wifi":{"sta_ip":"192.168.178.169","status":"got ip"}
			}
			""";

	@Test
	public void testAutoDetect() throws Exception {
		final var sut = new IoShellyPlusAddOnImpl();
		final var httpTestBundle = DummyBridgeHttpBundle.of();
		final var dummyCycleSubscriber = new DummyCycleSubscriber();
		new ComponentTest(sut) //
				.addReference("httpBridgeFactory", httpTestBundle.factory()) //
				.addReference("httpBridgeCycleServiceDefinition",
						new HttpBridgeCycleServiceDefinition(dummyCycleSubscriber)) //
				.activate(MyConfig.create() //
						.setId("io0") //
						.setIp("127.0.0.1") //
						.setAutoDetect(true) //
						.build()) //

				.next(new TestCase("All sensors auto-detected") //
						.onBeforeProcessImage(() -> {
							httpTestBundle.forceNextSuccessfulResult(HttpResponse.ok(STATUS));
							triggerFetch(dummyCycleSubscriber);
						}) //
						.onAfterProcessImage(() -> {
							assertEquals(225, value(sut, "Temperature100")); // 22.5 °C -> 225 d°C
							assertEquals(-50, value(sut, "Temperature101")); // -5.0 °C -> -50 d°C
							assertEquals(48, value(sut, "Humidity100")); // 48.3 % -> 48 %
							assertEquals(3210, value(sut, "Voltmeter100")); // 3.21 V -> 3210 mV
							assertEquals(true, value(sut, "Input100")); // AddOn digital input (id 100)
							assertEquals("NO_CHANNEL", value(sut, "Input0")); // Shelly's own input (id 0) not auto-detected
							assertEquals(false, sut.getSlaveCommunicationFailed().get());
						})) //

				.next(new TestCase("Invalid read response") //
						.onBeforeProcessImage(() -> {
							httpTestBundle.forceNextFailedResult(HttpError.ResponseError.notFound());
							triggerFetch(dummyCycleSubscriber);
						}) //
						.onAfterProcessImage(() -> {
							assertEquals(null, value(sut, "Temperature100"));
							assertEquals(null, value(sut, "Voltmeter100"));
							assertEquals(null, value(sut, "Input100"));
							assertEquals(true, sut.getSlaveCommunicationFailed().get());
						})) //

				.deactivate();
	}

	@Test
	public void testManualOverride() throws Exception {
		final var sut = new IoShellyPlusAddOnImpl();
		final var httpTestBundle = DummyBridgeHttpBundle.of();
		final var dummyCycleSubscriber = new DummyCycleSubscriber();
		new ComponentTest(sut) //
				.addReference("httpBridgeFactory", httpTestBundle.factory()) //
				.addReference("httpBridgeCycleServiceDefinition",
						new HttpBridgeCycleServiceDefinition(dummyCycleSubscriber)) //
				.activate(MyConfig.create() //
						.setId("io0") //
						.setIp("127.0.0.1") //
						// auto-detection off: only the listed sensor is read ...
						.setAutoDetect(false) //
						.setAdditionalSensors("voltmeter:100", "temperature:100", "input:0") //
						// ... and this one stays off even though it is listed above
						.setExcludedSensors("temperature:100") //
						.build()) //

				.next(new TestCase("Only manually selected, non-excluded sensors are read") //
						.onBeforeProcessImage(() -> {
							httpTestBundle.forceNextSuccessfulResult(HttpResponse.ok(STATUS));
							triggerFetch(dummyCycleSubscriber);
						}) //
						.onAfterProcessImage(() -> {
							assertEquals(3210, value(sut, "Voltmeter100")); // read
							assertEquals("NO_CHANNEL", value(sut, "Temperature100")); // excluded
							assertEquals("NO_CHANNEL", value(sut, "Humidity100")); // auto-detect off
							assertEquals(false, value(sut, "Input0")); // Shelly's own input forced via additionalSensors
							assertEquals(false, sut.getSlaveCommunicationFailed().get());
						})) //

				.deactivate();
	}

	/**
	 * Advances the dummy cycle so that one HTTP request is executed. The component
	 * subscribes every 2 cycles, so two cycle events are needed per fetch.
	 *
	 * @param cycle the dummy cycle subscriber
	 */
	private static void triggerFetch(DummyCycleSubscriber cycle) {
		cycle.triggerNextCycle();
		cycle.triggerNextCycle();
	}

	/**
	 * Reads a channel's value by its address, or returns the marker
	 * {@code "NO_CHANNEL"} if the (dynamic) channel was never created.
	 *
	 * @param component the component under test
	 * @param address   the channel address, e.g. "Temperature100"
	 * @return the value, {@code null}, or {@code "NO_CHANNEL"}
	 */
	private static Object value(OpenemsComponent component, String address) {
		try {
			return component.channel(address).value().get();
		} catch (IllegalArgumentException e) {
			return "NO_CHANNEL";
		}
	}
}
