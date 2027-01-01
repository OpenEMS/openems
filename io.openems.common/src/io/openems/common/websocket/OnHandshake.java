package io.openems.common.websocket;

import org.java_websocket.WebSocket;
import org.java_websocket.drafts.Draft;
import org.java_websocket.exceptions.InvalidDataException;
import org.java_websocket.handshake.ClientHandshake;

@FunctionalInterface
public interface OnHandshake<T extends WsData> {

	/**
	 * Handles the WebSocket handshake as server.
	 *
	 * @param ws      the current {@link WebSocket} connection
	 * @param draft   the negotiated WebSocket {@link Draft}
	 * @param request the incoming client handshake
	 * @return the {@link WsData} object that is attached to the WebSocket
	 * @throws InvalidDataException if the handshake should be rejected
	 */
	public T apply(WebSocket ws, Draft draft, ClientHandshake request) throws InvalidDataException;
}
