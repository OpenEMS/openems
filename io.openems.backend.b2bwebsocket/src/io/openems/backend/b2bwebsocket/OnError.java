package io.openems.backend.b2bwebsocket;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;

import io.openems.backend.common.component.AbstractOpenemsBackendComponent;
import io.openems.common.exceptions.OpenemsException;

public class OnError implements io.openems.common.websocket.OnError {

	private final Logger log;

	public OnError(Backend2BackendWebsocket parent) {
		this.log = AbstractOpenemsBackendComponent.getComponentLogger(this.getClass(), parent);
	}

	@Override
	public void accept(WebSocket ws, Exception ex) throws OpenemsException {
		this.log.info("Error: " + ex.getMessage());
	}

}
