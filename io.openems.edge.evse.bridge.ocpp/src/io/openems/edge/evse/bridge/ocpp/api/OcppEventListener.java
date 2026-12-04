package io.openems.edge.evse.bridge.ocpp.api;

import eu.chargetime.ocpp.model.core.BootNotificationRequest;
import eu.chargetime.ocpp.model.core.HeartbeatRequest;
import eu.chargetime.ocpp.model.core.MeterValuesRequest;
import eu.chargetime.ocpp.model.core.StartTransactionRequest;
import eu.chargetime.ocpp.model.core.StatusNotificationRequest;
import eu.chargetime.ocpp.model.core.StopTransactionRequest;

/**
 * Listener for incoming OCPP requests of a charge point. All methods have empty
 * default implementations, so implementations only override what they need.
 */
public interface OcppEventListener {

	/**
	 * Called when a charge point with this chargeBoxId opened a WebSocket session.
	 *
	 * @param chargeBoxId the chargeBoxId
	 */
	default void onConnected(String chargeBoxId) {
	}

	/**
	 * Called when the session of a charge point with this chargeBoxId was lost.
	 *
	 * @param chargeBoxId the chargeBoxId
	 */
	default void onDisconnected(String chargeBoxId) {
	}

	/**
	 * Called on BootNotification request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onBootNotification(String chargeBoxId, BootNotificationRequest request) {
	}

	/**
	 * Called on Heartbeat request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onHeartbeat(String chargeBoxId, HeartbeatRequest request) {
	}

	/**
	 * Called on StatusNotification request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onStatusNotification(String chargeBoxId, StatusNotificationRequest request) {
	}

	/**
	 * Called on MeterValues request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onMeterValues(String chargeBoxId, MeterValuesRequest request) {
	}

	/**
	 * Called on StartTransaction request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onStartTransaction(String chargeBoxId, StartTransactionRequest request) {
	}

	/**
	 * Called on StopTransaction request.
	 *
	 * @param chargeBoxId the chargeBoxId
	 * @param request     the request
	 */
	default void onStopTransaction(String chargeBoxId, StopTransactionRequest request) {
	}

}
