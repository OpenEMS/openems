package io.openems.common.jsonrpc.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.utils.JsonUtils;

class GenericJsonrpcRequestTest {

	@Test
	void test() throws OpenemsNamedException {
		var id = UUID.randomUUID();
		var method = "dummyMethod";
		var params = JsonUtils.buildJsonObject() //
				.addProperty("hello", "world") //
				.addProperty("foo", "bar") //
				.build();
		var timeout = 10;

		// Test toString()
		var sut = new GenericJsonrpcRequest(id, method, params, timeout);
		var json = sut.toString();

		assertEquals(
				"{\"jsonrpc\":\"2.0\",\"method\":\"dummyMethod\",\"params\":{\"hello\":\"world\",\"foo\":\"bar\"},\"id\":\""
						+ id.toString() + "\",\"timeout\":10}",
				json);

		// Test from()
		sut = GenericJsonrpcRequest.from(json);
		assertEquals(id, sut.getId());
		assertEquals(method, sut.getMethod());
		assertEquals(Optional.of(timeout), sut.getTimeout());
		assertEquals("{\"hello\":\"world\",\"foo\":\"bar\"}", sut.getParams().toString());

	}

}
