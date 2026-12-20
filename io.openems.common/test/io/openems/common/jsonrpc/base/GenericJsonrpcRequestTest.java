package io.openems.common.jsonrpc.base;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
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

		Assertions.assertEquals(
				"{\"jsonrpc\":\"2.0\",\"method\":\"dummyMethod\",\"params\":{\"hello\":\"world\",\"foo\":\"bar\"},\"id\":\""
						+ id.toString() + "\",\"timeout\":10}",
				json);

		// Test from()
		sut = GenericJsonrpcRequest.from(json);
		Assertions.assertEquals(id, sut.getId());
		Assertions.assertEquals(method, sut.getMethod());
		Assertions.assertEquals(Optional.of(timeout), sut.getTimeout());
		Assertions.assertEquals("{\"hello\":\"world\",\"foo\":\"bar\"}", sut.getParams().toString());

	}

}
