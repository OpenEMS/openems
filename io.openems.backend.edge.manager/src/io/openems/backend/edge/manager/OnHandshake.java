package io.openems.backend.edge.manager;

import static io.openems.common.utils.StringUtils.isNullOrBlank;
import static io.openems.common.websocket.WebsocketUtils.getAsStringOrNull;
import static io.openems.common.websocket.WebsocketUtils.parseRemoteIdentifier;

import org.java_websocket.WebSocket;
import org.java_websocket.drafts.Draft;
import org.java_websocket.exceptions.InvalidDataException;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ClientHandshake;
import org.slf4j.Logger;

import io.openems.common.bridge.http.api.HttpAuthorization;
import io.openems.common.bridge.http.api.HttpHeader;
import io.openems.common.logger.ContextLogger;

/**
 * Handles the WebSocket handshake as server: verifies the secret token and
 * creates the connection specific {@link WsData} attachment.
 *
 * <p>
 * The verification must not be postponed to {@link OnOpen}: OnOpen and all
 * messages are executed as independent tasks, so messages sent together with
 * the handshake would be handled even if the connection is refused.
 */
public class OnHandshake implements io.openems.common.websocket.OnHandshake<WsData> {

	private final Logger log;
	private final EdgeManagerImpl parent;

	public OnHandshake(String name, EdgeManagerImpl parent) {
		this.log = new ContextLogger(OnHandshake.class, name);
		this.parent = parent;
	}

	@Override
	public WsData apply(WebSocket ws, Draft draft, ClientHandshake request) throws InvalidDataException {
		final var authorization = getAsStringOrNull(request, HttpHeader.HEADER_AUTHORIZATION);
		final var id = this.parent.tokenVerifier.verify(HttpAuthorization.extractBearerToken(authorization));
		if (isNullOrBlank(id)) {
			this.log.warn("Handshake rejected. Invalid secret token [Remote={}]", parseRemoteIdentifier(ws, request));
			throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "Handshake rejected. Invalid secret token");
		}
		final var wsData = new WsData(ws);
		wsData.setId(id);
		return wsData;
	}
}
