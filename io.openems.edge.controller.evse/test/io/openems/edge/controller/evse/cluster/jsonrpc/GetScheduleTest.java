package io.openems.edge.controller.evse.cluster.jsonrpc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;

import io.openems.common.test.TestUtils;

class GetScheduleTest {

	@Test
	void test() {
		var now = TestUtils.createDummyClock().now();
		var serializer = new GetSchedule().getResponseSerializer();
		var p0 = new GetSchedule.Response.Period(now, 0.1234, 5, 6, 7, 8, 9);
		var r = new GetSchedule.Response(ImmutableList.of(p0));
		var json = serializer.serialize(r);
		assertEquals(r, serializer.deserialize(json));
	}

}
