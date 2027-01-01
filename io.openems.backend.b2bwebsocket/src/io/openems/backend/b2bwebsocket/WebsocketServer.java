package io.openems.backend.b2bwebsocket;

import org.slf4j.Logger;

import io.openems.backend.common.component.AbstractOpenemsBackendComponent;
import io.openems.common.websocket.AbstractWebsocketServer;
import io.openems.common.websocket.OnHandshake;

public class WebsocketServer extends AbstractWebsocketServer<WsData> {

	private final Backend2BackendWebsocket parent;
	private final Logger log;
	private final OnOpen onOpen;
	private final OnRequest onRequest;
	private final OnNotification onNotification;
	private final OnError onError;
	private final OnClose onClose;

	public WebsocketServer(Backend2BackendWebsocket parent, String name, int port, int poolSize) {
		super(name, port, poolSize);
		this.parent = parent;
		this.log = AbstractOpenemsBackendComponent.getComponentLogger(this.getClass(), parent);
		this.onOpen = new OnOpen(//
				() -> parent.metadata, //
				() -> parent.userAuthService, //
				parent);
		this.onRequest = new OnRequest(parent);
		this.onNotification = new OnNotification(parent);
		this.onError = new OnError(parent);
		this.onClose = new OnClose(parent);
	}

	@Override
	protected OnHandshake<WsData> getOnHandshake() {
		return (ws, _, _) -> new WsData(ws, this.parent);
	}

	@Override
	protected OnOpen getOnOpen() {
		return this.onOpen;
	}

	@Override
	protected OnRequest getOnRequest() {
		return this.onRequest;
	}

	@Override
	public OnNotification getOnNotification() {
		return this.onNotification;
	}

	@Override
	protected OnError getOnError() {
		return this.onError;
	}

	@Override
	protected OnClose getOnClose() {
		return this.onClose;
	}

	@Override
	protected void logInfo(Logger log, String message) {
		this.log.info(message);
	}

	@Override
	protected void logWarn(Logger log, String message) {
		this.log.warn(message);
	}

	@Override
	protected void logError(Logger log, String message) {
		this.log.error(message);
	}
}
