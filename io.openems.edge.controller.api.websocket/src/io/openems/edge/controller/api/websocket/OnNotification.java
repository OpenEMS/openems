package io.openems.edge.controller.api.websocket;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;

import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.JsonrpcNotification;
import io.openems.edge.common.component.OpenemsComponent;

public class OnNotification implements io.openems.common.websocket.OnNotification {

	private final Logger log;

	public OnNotification(ControllerApiWebsocketImpl parent) {
		this.log = OpenemsComponent.getComponentLogger(OnNotification.class, parent);
	}

	@Override
	public void accept(WebSocket ws, JsonrpcNotification notification) throws OpenemsException {
		this.log.warn("Unhandled Notification: " + notification);
	}

}
