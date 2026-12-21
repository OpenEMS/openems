package io.openems.common.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class UnitTest {

	@Test
	void testFromSymbolOrElse() {
		assertEquals(Unit.AMPERE, Unit.fromSymbolOrElse("A", Unit.NONE));
		assertEquals(Unit.NONE, Unit.fromSymbolOrElse("FOOBAR", Unit.NONE));
		assertEquals(Unit.DEGREE_CELSIUS, Unit.fromSymbolOrElse("C", Unit.NONE));
		assertEquals(Unit.DEGREE_CELSIUS, Unit.fromSymbolOrElse("°C", Unit.NONE));
	}

}
