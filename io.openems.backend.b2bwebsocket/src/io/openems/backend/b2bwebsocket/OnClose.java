package io.openems.backend.b2bwebsocket;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;

import io.openems.backend.common.component.AbstractOpenemsBackendComponent;

public class OnClose implements io.openems.common.websocket.OnClose {

	private final Logger log;

	public OnClose(Backend2BackendWebsocket parent) {
		this.log = AbstractOpenemsBackendComponent.getComponentLogger(this.getClass(), parent);
	}

	@Override
	public void accept(WebSocket ws, int code, String reason, boolean remote) {
		WsData wsData = ws.getAttachment();
		var user = wsData.getUserOpt();
		if (user.isPresent()) {
			this.log.info("User [" + user.get().getName() + "] closed connection");
		} else {
			this.log.info("Connection closed");
		}
	}

}
