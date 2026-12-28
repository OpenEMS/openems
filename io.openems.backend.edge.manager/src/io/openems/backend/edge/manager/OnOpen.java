package io.openems.backend.edge.manager;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.Handshakedata;
import org.slf4j.Logger;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.notification.AllSyncableEntriesNotification;
import io.openems.common.logger.ContextLogger;

public class OnOpen implements io.openems.common.websocket.OnOpen {

	private final Logger log;
	private final EdgeManagerImpl parent;

	public OnOpen(String name, EdgeManagerImpl parent) {
		this.log = new ContextLogger(OnOpen.class, name);
		this.parent = parent;
	}

	@Override
	public OpenemsError apply(WebSocket ws, Handshakedata handshakedata) {
		final WsData wsData = ws.getAttachment();

		this.log.info("Backend.Edge.Client [{}] connected", wsData.getId());

		// Send a UpdateMetadataCache.Notification
		wsData.send(this.parent.metadata.generateUpdateMetadataCacheNotification());
		wsData.send(new AllSyncableEntriesNotification(this.parent.syncableRepository.getAllStaticEntries()));

		return null; // No error
	}
}
