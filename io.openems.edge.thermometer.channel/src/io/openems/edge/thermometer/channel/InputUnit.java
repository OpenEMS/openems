package io.openems.edge.thermometer.channel;

/**
 * Defines how the unit of the source Channel is determined.
 */
public enum InputUnit {
	/**
	 * Read the unit from the source Channel's definition and convert automatically.
	 */
	AUTO, //
	/**
	 * The source value is in degree Celsius [°C].
	 */
	DEGREE_CELSIUS, //
	/**
	 * The source value is in deci degree Celsius [0.1 °C].
	 */
	DEZIDEGREE_CELSIUS;
}
