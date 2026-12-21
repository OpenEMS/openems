package io.openems.edge.predictor.api.prediction;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.predictor.api.prediction.Prediction.ValueRange;

class PredictionTest {

	@Test
	void testOf() {
		var now = Instant.now();
		var sum = new DummySum();

		assertArrayEquals(new Integer[] { 1, 5, 7, 0 /* ValueRange positive */, 9, null, null }, //
				Arrays.copyOfRange(//
						Prediction.from(sum, //
								new ChannelAddress("_sum", "ProductionActivePower"), now, //
								1, 5, 7, -1, 9 //
						).asArray(), 0, 7));

		assertArrayEquals(new Integer[] { 1, 5, 7, -1 /* NONE */, 9, null, null }, //
				Arrays.copyOfRange(//
						Prediction.from(sum, //
								new ChannelAddress("foo", "bar"), now, //
								1, 5, 7, -1, 9 //
						).asArray(), 0, 7));
	}

	@Test
	void testValueRange() {
		{
			var vr = new ValueRange(null, null);
			assertNull(vr.fitWithin(null));
			assertEquals(100, vr.fitWithin(100).intValue());
		}
		{
			var vr = new ValueRange(-100, null);
			assertNull(vr.fitWithin(null));
			assertEquals(-100, vr.fitWithin(-150).intValue());
			assertEquals(150, vr.fitWithin(150).intValue());
		}
		{
			var vr = new ValueRange(null, 100);
			assertNull(vr.fitWithin(null));
			assertEquals(-150, vr.fitWithin(-150).intValue());
			assertEquals(100, vr.fitWithin(150).intValue());
		}
		{
			var vr = new ValueRange(-100, 100);
			assertNull(vr.fitWithin(null));
			assertEquals(-100, vr.fitWithin(-150).intValue());
			assertEquals(100, vr.fitWithin(150).intValue());
		}
	}
}
