package io.openems.edge.evse.chargepoint.ambibox;

public class Constants {

	/*
	 * The charger drops the charging session below approx. 510 W DC, so the minimum
	 * DC power sent to the 'limitChargePower' topic is 600 W.
	 */
	public static final int MIN_DC_POWER = 600;

	/*
	 * Factor to convert an AC set-point to the DC-side limitChargePower.
	 */
	public static final float EFFICIENCY_AC_TO_DC = 0.95F;

	/*
	 * Maximum AC charging power of the ambiCHARGE Home in W (fixed hardware limit).
	 */
	public static final int MAX_HW_POWER = 11000;

	private Constants() {
	}

}
