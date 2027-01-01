package io.openems.edge.victron.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/**
 * Tests for Victron Enums.
 */
class VictronEnumsTest {

	@Test
	void testAlarmValues() {
		var values = Alarm.values();
		assertNotNull(values);
		assertEquals(4, values.length);

		assertEquals(0, Alarm.NO_ALARM.getValue());
		assertEquals(1, Alarm.WARNING.getValue());
		assertEquals(2, Alarm.ALARM.getValue());
	}

	@Test
	void testAllowDisallowValues() {
		var values = AllowDisallow.values();
		assertNotNull(values);
		assertEquals(3, values.length);

		assertEquals(0, AllowDisallow.DISALLOWED.getValue());
		assertEquals(1, AllowDisallow.ALLOWED.getValue());
	}

	@Test
	void testEnableDisableValues() {
		var values = EnableDisable.values();
		assertNotNull(values);
		assertEquals(3, values.length);

		assertEquals(0, EnableDisable.DISABLE.getValue());
		assertEquals(1, EnableDisable.ENABLE.getValue());
	}

	@Test
	void testVeBusStateValues() {
		var values = VeBusState.values();
		assertNotNull(values);

		// Check some known states
		assertEquals(0, VeBusState.OFF.getValue());
		assertEquals(3, VeBusState.BULK.getValue());
		assertEquals(4, VeBusState.Absorption.getValue());
		assertEquals(5, VeBusState.FLOAT.getValue());
		assertEquals(9, VeBusState.INVERTING.getValue());
	}

	@Test
	void testVeBusErrorValues() {
		var values = VeBusError.values();
		assertNotNull(values);

		assertEquals(0, VeBusError.NO_ERROR.getValue());
	}

	@Test
	void testSwitchPositionValues() {
		var values = SwitchPosition.values();
		assertNotNull(values);

		assertEquals(1, SwitchPosition.CHARGER_ONLY.getValue());
		assertEquals(2, SwitchPosition.INVERTER_ONLY.getValue());
		assertEquals(3, SwitchPosition.ON.getValue());
		assertEquals(4, SwitchPosition.OFF.getValue());
	}

	@Test
	void testActiveInputSourceValues() {
		var values = ActiveInputSource.values();
		assertNotNull(values);
	}

	@Test
	void testActiveInactiveValues() {
		var values = ActiveInactive.values();
		assertNotNull(values);

		assertEquals(0, ActiveInactive.INACTIVE.getValue());
		assertEquals(1, ActiveInactive.ACTIVE.getValue());
	}

	@Test
	void testChargeStateEssValues() {
		var values = ChargeStateEss.values();
		assertNotNull(values);
	}

	@Test
	void testBatteryStateValues() {
		var values = BatteryState.values();
		assertNotNull(values);
	}

	@Test
	void testChargeStateValues() {
		var values = ChargeState.values();
		assertNotNull(values);
	}

	@Test
	void testErrorYesNoValues() {
		var values = ErrorYesNo.values();
		assertNotNull(values);

		assertEquals(0, ErrorYesNo.NO_ERROR.getValue());
		assertEquals(1, ErrorYesNo.FAULT.getValue());
	}

	@Test
	void testDeviceTypeValues() {
		var values = DeviceType.values();
		assertNotNull(values);
	}

	@Test
	void testMppOperationModeValues() {
		var values = MppOperationMode.values();
		assertNotNull(values);
	}

	@Test
	void testOnOffValues() {
		var values = OnOff.values();
		assertNotNull(values);

		assertEquals(4, OnOff.OFF.getValue());
		assertEquals(1, OnOff.ON.getValue());
	}

	@Test
	void testOpenClosedValues() {
		var values = OpenClosed.values();
		assertNotNull(values);
	}

	@Test
	void testPositionValues() {
		var values = Position.values();
		assertNotNull(values);
	}

	@Test
	void testSystemSwitchValues() {
		var values = SystemSwitch.values();
		assertNotNull(values);
	}

	@Test
	void testVictronStateValues() {
		var values = VictronState.values();
		assertNotNull(values);
	}

	@Test
	void testVeBusBmsErrorValues() {
		var values = VeBusBmsError.values();
		assertNotNull(values);
	}

}
