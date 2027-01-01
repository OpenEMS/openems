package io.openems.edge.controller.api.websocket;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;
import io.openems.edge.common.component.OpenemsComponent;

public class OnClose implements io.openems.common.websocket.OnClose {

	private final Logger log;

	public OnClose(ControllerApiWebsocketImpl parent) {
		this.log = OpenemsComponent.getComponentLogger(OnClose.class, parent);
	}

	@Override
	public void accept(WebSocket ws, int code, String reason, boolean remote) {
		// get websocket attachment
		WsData wsData = ws.getAttachment();
		var user = wsData.getUser();

		// print log message
		String logMessage;
		if (user.isPresent()) {
			logMessage = "User [" + user.get() + "] closed websocket connection.";
		} else {
			logMessage = "Unknown User [" + wsData.getSessionToken() + "] closed websocket connection.";
		}
		this.log.info(logMessage);
	}

}
