package io.openems.edge.victron.ess;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.channel.WriteChannel;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.type.Phase.SingleOrAllPhase;
import io.openems.edge.ess.api.SymmetricEss;
import io.openems.edge.victron.battery.VictronBattery;
import io.openems.edge.victron.battery.VictronBatteryImplTest;
import io.openems.edge.victron.batteryinverter.VictronBatteryInverter;
import io.openems.edge.victron.enums.AllowDisallow;
import io.openems.edge.victron.enums.EnableDisable;

/**
 * Tests for {@link VictronEssImpl}.
 */
class VictronEssImplTest {

	@Test
	void test() throws OpenemsException, Exception {
		new ComponentTest(new VictronEssImpl()) //
				.addReference("battery", VictronBatteryImplTest.createVictronBattery().sut) //
				.activate(MyConfig.create() //
						.setId("ess0") //
						.setAlias("Victron ESS") //
						.setEnabled(true) //
						.setModbusId("modbus0") //
						.setModbusUnitId(227) //
						.setPhase(SingleOrAllPhase.ALL) //
						.setDebugMode(false) //
						.setReadOnlyMode(false) //
						.setCapacity(10000) //
						.setMaxApparentPower(5000) //
						.build()) //
				.next(new TestCase() //
						.output(SymmetricEss.ChannelId.CAPACITY, 10000)) //
				.deactivate();
	}

	@Test
	void testChannelIdCount() {
		// Verify that all ChannelIds are defined
		var channelIds = VictronEss.ChannelId.values();
		assertNotNull(channelIds);
		// Should have many channels defined
		assertEquals(true, channelIds.length > 50);
	}

	/**
	 * Verifies the AC-in setpoint calculation through the {@code applyPower} write
	 * channels instead of calling {@code calculateAcInSetpoint} directly. The
	 * symmetric path divides the setpoint by three (rounded) and inverts the sign
	 * for the Victron convention, so the write channels show the per-phase value.
	 */
	@Test
	void testCalculateAcInSetpoint() throws Exception {
		var ess = new VictronEssImpl();
		// First cycle: BMS-allow inputs open the readiness gate in the next cycle;
		// AC-out 5000 W on L1
		createOperationalComponentTest(ess) //
				.next(new TestCase() //
						.input(VictronEss.ChannelId.VE_BUS_BMS_ALLOW_BATTERY_CHARGE, AllowDisallow.ALLOWED.getValue()) //
						.input(VictronEss.ChannelId.VE_BUS_BMS_ALLOW_BATTERY_DISCHARGE,
								AllowDisallow.ALLOWED.getValue()) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 5000)) //
				// Charge 3kW with 5kW AC-out load => AC-in 8kW => 2667 W per phase
				// (8000/3 rounded)
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(-3000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 2667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 2667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 2667)) //
				// Charge 5kW exceeds maxChargePower 3kW => clamped to 3kW, plus 2kW
				// AC-out => AC-in 5kW => 1667 W per phase
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 2000) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(-5000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 1667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 1667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 1667)) //
				// Charge 2kW, no AC-out => AC-in 2kW => 667 W per phase
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 0) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(-2000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 667)) //
				// Discharge 2kW; AC-out is not subtracted for discharge => 667 W per
				// phase, negative = discharge in Victron convention
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 1000) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(2000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) -667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) -667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) -667)) //
				// Discharge 5kW exceeds maxDischargePower 3kW => clamped to 3kW =>
				// 1000 W per phase
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 0) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(5000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) -1000) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) -1000) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) -1000)) //
				// 0 W target with 5kW AC-out => AC-in covers the load, battery stays
				// idle => 1667 W per phase
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 5000) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 1667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 1667) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 1667)) //
				.deactivate();
	}

	@Test
	void testApplyPower() throws Exception {
		var ess = new VictronEssImpl();
		// First cycle: provide BMS-allow and AC-out measurements; the readiness gate
		// opens in the following cycle
		createOperationalComponentTest(ess) //
				.next(new TestCase() //
						.input(VictronEss.ChannelId.VE_BUS_BMS_ALLOW_BATTERY_CHARGE, AllowDisallow.ALLOWED.getValue()) //
						.input(VictronEss.ChannelId.VE_BUS_BMS_ALLOW_BATTERY_DISCHARGE,
								AllowDisallow.ALLOWED.getValue()) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 150) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L2, 150) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L3, 150)) //
				// Symmetric 0 W target with AC-out load on all phases: must not set
				// DisableCharge/DisableFeedIn; AC-in covers AC-out
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0)) //
						// Victron sign convention: positive = import from AC-in
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 150) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 150) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 150) //
						.output(VictronEss.ChannelId.ESS_DISABLE_CHARGE_FLAG, EnableDisable.DISABLE) //
						.output(VictronEss.ChannelId.ESS_DISABLE_FEEDBACK_FLAG, EnableDisable.DISABLE)) //
				// Symmetric 0 W target with negative AC-out offset: must not turn into
				// an export
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, -70) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L2, 0) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L3, -10) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 0) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 0) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 0)) //
				// Asymmetric 0 W target: uses AC-out per phase, not the GX consumption
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 150) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L2, 0) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L3, -70) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0, 0, 0, 0, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 150) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 0) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 0) //
						.output(VictronEss.ChannelId.ESS_DISABLE_CHARGE_FLAG, EnableDisable.DISABLE) //
						.output(VictronEss.ChannelId.ESS_DISABLE_FEEDBACK_FLAG, EnableDisable.DISABLE)) //
				// Asymmetric charge target: compensates the signed AC-out power
				.next(new TestCase() //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L1, 150) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L2, 0) //
						.input(VictronEss.ChannelId.ACTIVE_POWER_OUTPUT_L3, -70) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(-1000, 0, -1000, 0, -1000, 0)) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L1, (short) 1150) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L2, (short) 1000) //
						.output(VictronEss.ChannelId.SET_ACTIVE_POWER_L3, (short) 930)) //
				.deactivate();
	}

	/**
	 * Regression test for the Read-Only-Mode bug: {@code applyPower} used to set
	 * the disable-charge/-discharge flags before checking Read-Only-Mode, leaking
	 * those write-values to the hardware. No overload may enqueue a hardware write
	 * in Read-Only-Mode, also not for a zero power-target.
	 */
	@Test
	void testApplyPowerDoesNotWriteInReadOnlyMode() throws Exception {
		var ess = new VictronEssImpl();
		createComponentTest(ess, true) //
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(1000, 0)) //
						.onAfterWriteCallbacks(() -> assertNoHardwareWrites(ess))) //
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(1000, 0, 1000, 0, 1000, 0)) //
						.onAfterWriteCallbacks(() -> assertNoHardwareWrites(ess))) //
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0)) //
						.onExecuteControllersCallbacks(() -> ess.applyPower(0, 0, 0, 0, 0, 0)) //
						.onAfterWriteCallbacks(() -> assertNoHardwareWrites(ess))) //
				.deactivate();
	}

	/**
	 * With Read-Only-Mode off but the readiness gate closed (no
	 * battery/battery-inverter), {@code applyPower} must fall through the
	 * Read-Only-Mode guard and stop at the readiness gate without enqueueing a
	 * hardware write.
	 */
	@Test
	void testApplyPowerDoesNotWriteWhenNotReady() throws Exception {
		var ess = new VictronEssImpl();
		createComponentTest(ess, false) //
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(1000, 0)) //
						.onAfterWriteCallbacks(() -> assertNoHardwareWrites(ess))) //
				.next(new TestCase() //
						.onExecuteControllersCallbacks(() -> ess.applyPower(1000, 0, 1000, 0, 1000, 0)) //
						.onAfterWriteCallbacks(() -> assertNoHardwareWrites(ess))) //
				.deactivate();
	}

	// Activates an operational three-phase ESS; the readiness gate is opened by the
	// first cycle via the BMS-allow inputs of the test cases
	private static ComponentTest createOperationalComponentTest(VictronEssImpl ess) throws Exception {
		var batteryInverter = mock(VictronBatteryInverter.class);
		when(batteryInverter.calculateHardwareLimits()).thenReturn(true);
		when(batteryInverter.getMaxApparentPower()).thenReturn(new Value<>(null, 5000));
		when(batteryInverter.getMaxChargePower()).thenReturn(3000);
		when(batteryInverter.getMaxDischargePower()).thenReturn(3000);
		when(batteryInverter.getActivePower()).thenReturn(new Value<>(null, 0));

		var battery = mock(VictronBattery.class);
		when(battery.getCapacity()).thenReturn(new Value<>(null, 10000));
		when(battery.getDcChargeEnergy()).thenReturn(new Value<>(null, 0L));
		when(battery.getDcDischargeEnergy()).thenReturn(new Value<>(null, 0L));

		return new ComponentTest(ess) //
				.addReference("setModbus", new DummyModbusBridge("modbus0")) //
				.addReference("batteryInverter", batteryInverter) //
				.addReference("battery", battery) //
				.activate(MyConfig.create() //
						.setId("ess0") //
						.setAlias("Victron ESS") //
						.setEnabled(true) //
						.setModbusId("modbus0") //
						.setModbusUnitId(227) //
						.setPhase(SingleOrAllPhase.ALL) //
						.setReadOnlyMode(false) //
						.setCapacity(10000) //
						.setMaxApparentPower(5000) //
						.build());
	}

	// Activates an ESS without battery/battery-inverter references, so the
	// readiness gate stays closed
	private static ComponentTest createComponentTest(VictronEssImpl ess, boolean readOnlyMode) throws Exception {
		return new ComponentTest(ess) //
				.addReference("setModbus", new DummyModbusBridge("modbus0")) //
				.activate(MyConfig.create() //
						.setId("ess0") //
						.setAlias("Victron ESS") //
						.setEnabled(true) //
						.setModbusId("modbus0") //
						.setModbusUnitId(227) //
						.setPhase(SingleOrAllPhase.ALL) //
						.setReadOnlyMode(readOnlyMode) //
						.setCapacity(10000) //
						.setMaxApparentPower(5000) //
						.build());
	}

	private static void assertNoHardwareWrites(VictronEssImpl ess) {
		// Write-channels that are mapped to the Victron hardware; none may ever get
		// a next-write-value while the ESS is in Read-Only-Mode
		var hardwareWriteChannels = new VictronEss.ChannelId[] { //
				VictronEss.ChannelId.SET_ACTIVE_POWER_L1, //
				VictronEss.ChannelId.SET_ACTIVE_POWER_L2, //
				VictronEss.ChannelId.SET_ACTIVE_POWER_L3, //
				VictronEss.ChannelId.ESS_DISABLE_CHARGE_FLAG, //
				VictronEss.ChannelId.ESS_DISABLE_FEEDBACK_FLAG, //
		};
		for (var channelId : hardwareWriteChannels) {
			WriteChannel<?> channel = ess.channel(channelId);
			assertTrue(channel.getNextWriteValue().isEmpty(), "Unexpected hardware write to " + channelId.name());
		}
	}

}
