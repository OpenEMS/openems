package io.openems.edge.battery.fenecon.home;

enum BcuRegisterLayout {
	V1, //
	V2;

	private static final TwoPartVersion MIN_VERSION_V2 = new TwoPartVersion(0, 2);

	static BcuRegisterLayout from(BatteryFeneconHomeHardwareType hardwareType, TwoPartVersion bmsVersion) {
		if (hardwareType == BatteryFeneconHomeHardwareType.BATTERY_71 //
				&& bmsVersion != null //
				&& bmsVersion.isAtLeast(MIN_VERSION_V2)) {
			return V2;
		}
		return V1;
	}
}
