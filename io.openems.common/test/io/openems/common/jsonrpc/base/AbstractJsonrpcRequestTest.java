package io.openems.common.jsonrpc.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.request.EdgeRpcRequest;

class AbstractJsonrpcRequestTest {

	@Test
	void testGetFullyQualifiedMethod() {
		assertEquals("foo", //
				new GenericJsonrpcRequest("foo", new JsonObject()) //
						.getFullyQualifiedMethod());

		assertEquals("edgeRpc/foo", //
				new EdgeRpcRequest("edge0", //
						new GenericJsonrpcRequest("foo", new JsonObject())) //
						.getFullyQualifiedMethod());

		assertEquals("edgeRpc/edgeRpc/foo", //
				new EdgeRpcRequest("edge0", //
						new EdgeRpcRequest("edge1", //
								new GenericJsonrpcRequest("foo", new JsonObject()))) //
						.getFullyQualifiedMethod());
	}

}
