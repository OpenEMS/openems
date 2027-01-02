package io.openems.edge.controller.api.websocket;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.common.component.OpenemsComponent;

public class OnError implements io.openems.common.websocket.OnError {

	private final Logger log;

	public OnError(ControllerApiWebsocketImpl parent) {
		this.log = OpenemsComponent.getComponentLogger(OnError.class, parent);
	}

	@Override
	public void accept(WebSocket ws, Exception ex) throws OpenemsException {
		// get websocket attachment
		WsData wsData = ws.getAttachment();
		var user = wsData.getUser();

		final String logMessage;
		if (user.isPresent()) {
			logMessage = "User [" + user.get().getName() + "] error: ";
		} else {
			logMessage = "Unknown User [" + wsData.getSessionToken() + "] error: ";
		}

		this.log.warn(logMessage + ex.getMessage());
	}

}
