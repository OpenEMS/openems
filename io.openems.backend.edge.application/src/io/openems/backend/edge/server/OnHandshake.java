package io.openems.backend.edge.server;

import static io.openems.common.websocket.WebsocketUtils.getAsOptionalString;
import static io.openems.common.websocket.WebsocketUtils.getAsOptionalUuid;

import java.util.UUID;

import org.java_websocket.WebSocket;
import org.java_websocket.drafts.Draft;
import org.java_websocket.exceptions.InvalidDataException;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ClientHandshake;
import org.slf4j.Logger;

import io.openems.backend.edge.application.BackendEdgeServerApp;
import io.openems.common.logger.ContextLogger;
import io.openems.common.websocket.CommonHttpHeader;

/**
 * Handles the WebSocket handshake as server: verifies the Apikey and creates
 * the connection specific {@link WsData} attachment.
 */
public class OnHandshake implements io.openems.common.websocket.OnHandshake<WsData> {

	private final Logger log;
	private final BackendEdgeServerApp app;

	public OnHandshake(String name, BackendEdgeServerApp app) {
		this.log = new ContextLogger(OnHandshake.class, name);
		this.app = app;
	}

	@Override
	public WsData apply(WebSocket ws, Draft draft, ClientHandshake request) throws InvalidDataException {
		final var apikey = getAsOptionalString(request, CommonHttpHeader.APIKEY).orElse(null);
		final var instanceId = getAsOptionalUuid(request, CommonHttpHeader.INSTANCE_ID).map(UUID::toString)
				.orElse("N/A");
		final var edgeId = this.app.getCache().authenticateApikey(apikey);
		if (edgeId == null) {
			this.log.error("Handshake rejected. Invalid Apikey [InstanceID={}]", instanceId);
			throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "Handshake rejected. Invalid Apikey");
		}
		this.log.debug("Handshake accepted [InstanceID={}, EdgeID={}]", instanceId, edgeId);
		final var wsData = new WsData(ws);
		wsData.setEdgeId(edgeId);
		return wsData;
	}
}
