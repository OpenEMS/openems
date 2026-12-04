package io.openems.edge.evse.bridge.ocpp.api;

import java.util.concurrent.CompletionStage;

import eu.chargetime.ocpp.NotConnectedException;
import eu.chargetime.ocpp.OccurenceConstraintException;
import eu.chargetime.ocpp.UnsupportedFeatureException;
import eu.chargetime.ocpp.model.Confirmation;
import eu.chargetime.ocpp.model.Request;
import io.openems.edge.common.component.OpenemsComponent;

/**
 * Provides an OCPP 1.6J (JSON over WebSocket) server ("CSMS") to communicate
 * with OCPP charge points, addressed by their chargeBoxId.
 */
public interface BridgeOcpp extends OpenemsComponent {

	/**
	 * Sends an OCPP request to the charge point with the given chargeBoxId.
	 *
	 * @param chargeBoxId the chargeBoxId of the charge point, as used in the
	 *                    WebSocket path, e.g. ws://host:port/{chargeBoxId}
	 * @param request     the OCPP request
	 * @return the confirmation of the charge point
	 * @throws NotConnectedException        if no session for the chargeBoxId is
	 *                                      connected
	 * @throws UnsupportedFeatureException  if the feature is not supported
	 * @throws OccurenceConstraintException if the request violates a constraint
	 */
	CompletionStage<Confirmation> send(String chargeBoxId, Request request)
			throws NotConnectedException, UnsupportedFeatureException, OccurenceConstraintException;

	/**
	 * Registers a listener for OCPP events of the charge point with the given
	 * chargeBoxId.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param listener    the listener
	 */
	void addChargePointListener(String chargeBoxId, OcppEventListener listener);

	/**
	 * Removes a listener.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param listener    the listener
	 */
	void removeChargePointListener(String chargeBoxId, OcppEventListener listener);

	/**
	 * Checks if a charge point with the given chargeBoxId is currently connected.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @return true if connected
	 */
	boolean isConnected(String chargeBoxId);

}
