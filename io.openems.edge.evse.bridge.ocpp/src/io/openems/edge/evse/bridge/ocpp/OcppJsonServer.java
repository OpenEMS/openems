package io.openems.edge.evse.bridge.ocpp;

import java.util.UUID;
import java.util.concurrent.CompletionStage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import eu.chargetime.ocpp.AuthenticationException;
import eu.chargetime.ocpp.JSONServer;
import eu.chargetime.ocpp.NotConnectedException;
import eu.chargetime.ocpp.OccurenceConstraintException;
import eu.chargetime.ocpp.ServerEvents;
import eu.chargetime.ocpp.UnsupportedFeatureException;
import eu.chargetime.ocpp.feature.profile.ServerCoreProfile;
import eu.chargetime.ocpp.feature.profile.ServerSmartChargingProfile;
import eu.chargetime.ocpp.model.Confirmation;
import eu.chargetime.ocpp.model.Request;
import eu.chargetime.ocpp.model.SessionInformation;

/**
 * The JSON OCPP server; responsible for sending and receiving OCPP-J messages
 * and for mapping WebSocket sessions to chargeBoxIds.
 */
public class OcppJsonServer {

	private final Logger log = LoggerFactory.getLogger(OcppJsonServer.class);

	private final BridgeOcppImpl parent;

	/**
	 * The JSON OCPP server.
	 */
	private final JSONServer server;

	public OcppJsonServer(BridgeOcppImpl parent) {
		this.parent = parent;

		var coreProfile = new ServerCoreProfile(new CoreEventHandlerImpl(parent));
		this.server = new JSONServer(coreProfile);
		this.server.addFeatureProfile(new ServerSmartChargingProfile());
	}

	/**
	 * Starts the OCPP server.
	 *
	 * @param port the WebSocket port
	 */
	protected void activate(int port) {
		this.server.open("0.0.0.0", port, new ServerEvents() {

			@Override
			public void newSession(UUID sessionIndex, SessionInformation information) {
				var chargeBoxId = information.getIdentifier().replace("/", "");
				OcppJsonServer.this.log.info("New OCPP session [{}] for chargeBoxId [{}] from {}", sessionIndex,
						chargeBoxId, information.getAddress());
				OcppJsonServer.this.parent.putSession(chargeBoxId, sessionIndex);
				OcppJsonServer.this.parent.notifyChargeBoxId(chargeBoxId, l -> l.onConnected(chargeBoxId));
			}

			@Override
			public void lostSession(UUID sessionIndex) {
				var chargeBoxId = OcppJsonServer.this.parent.removeSession(sessionIndex);
				if (chargeBoxId != null) {
					OcppJsonServer.this.log.info("Lost OCPP session [{}] for chargeBoxId [{}]", sessionIndex,
							chargeBoxId);
					OcppJsonServer.this.parent.notifyChargeBoxId(chargeBoxId, l -> l.onDisconnected(chargeBoxId));
				}
			}

			@Override
			public void authenticateSession(SessionInformation information, String ocppVersion, byte[] password)
					throws AuthenticationException {
				// no authentication
			}
		});
	}

	protected void deactivate() {
		this.server.close();
	}

	/**
	 * Sends a request to the charge point of the given session.
	 *
	 * @param session the session id
	 * @param request the request
	 * @return the confirmation
	 */
	public CompletionStage<Confirmation> send(UUID session, Request request)
			throws OccurenceConstraintException, UnsupportedFeatureException, NotConnectedException {
		return this.server.send(session, request);
	}

}
