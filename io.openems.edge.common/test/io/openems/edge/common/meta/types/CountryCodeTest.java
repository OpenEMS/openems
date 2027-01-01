package io.openems.edge.common.meta.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class CountryCodeTest {

	@Test
	void testCountryCode_ShouldFollowNamingConvention() {
		var pattern = Pattern.compile("^[A-Z]{2}$");
		for (var country : CountryCode.values()) {
			if (country == CountryCode.UNDEFINED) {
				continue;
			}
			assertTrue(pattern.matcher(country.name()).matches());
		}
	}

	@Test
	void testGetCode_ShouldReturnEnumName() {
		assertEquals("DE", CountryCode.DE.getCode());
	}

	@Test
	void testGetCountryName_ShouldReturnReadableName() {
		assertEquals("Germany", CountryCode.DE.getCountryName());
	}

	@Test
	void testFromCode_ShouldReturnCorrectCountry() {
		assertEquals(CountryCode.DE, CountryCode.fromCode("DE"));
		assertEquals(CountryCode.DE, CountryCode.fromCode("de"));
		assertEquals(CountryCode.DE, CountryCode.fromCode(" De "));
	}

	@Test
	void testFromCode_ShouldReturnUndefinedForInvalidInput() {
		assertEquals(CountryCode.UNDEFINED, CountryCode.fromCode("XX"));
		assertEquals(CountryCode.UNDEFINED, CountryCode.fromCode(""));
		assertEquals(CountryCode.UNDEFINED, CountryCode.fromCode(null));
	}
}
