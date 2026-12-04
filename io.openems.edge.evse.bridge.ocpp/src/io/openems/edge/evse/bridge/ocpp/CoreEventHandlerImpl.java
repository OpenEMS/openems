package io.openems.edge.evse.bridge.ocpp;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import eu.chargetime.ocpp.feature.profile.ServerCoreEventHandler;
import eu.chargetime.ocpp.model.core.AuthorizationStatus;
import eu.chargetime.ocpp.model.core.AuthorizeConfirmation;
import eu.chargetime.ocpp.model.core.AuthorizeRequest;
import eu.chargetime.ocpp.model.core.BootNotificationConfirmation;
import eu.chargetime.ocpp.model.core.BootNotificationRequest;
import eu.chargetime.ocpp.model.core.DataTransferConfirmation;
import eu.chargetime.ocpp.model.core.DataTransferRequest;
import eu.chargetime.ocpp.model.core.DataTransferStatus;
import eu.chargetime.ocpp.model.core.HeartbeatConfirmation;
import eu.chargetime.ocpp.model.core.HeartbeatRequest;
import eu.chargetime.ocpp.model.core.IdTagInfo;
import eu.chargetime.ocpp.model.core.MeterValuesConfirmation;
import eu.chargetime.ocpp.model.core.MeterValuesRequest;
import eu.chargetime.ocpp.model.core.RegistrationStatus;
import eu.chargetime.ocpp.model.core.StartTransactionConfirmation;
import eu.chargetime.ocpp.model.core.StartTransactionRequest;
import eu.chargetime.ocpp.model.core.StatusNotificationConfirmation;
import eu.chargetime.ocpp.model.core.StatusNotificationRequest;
import eu.chargetime.ocpp.model.core.StopTransactionConfirmation;
import eu.chargetime.ocpp.model.core.StopTransactionRequest;

/**
 * Handles incoming OCPP Core requests and routes them to the registered
 * {@link io.openems.edge.evse.bridge.ocpp.api.OcppEventListener}s of the
 * charge point. All requests are accepted.
 */
public class CoreEventHandlerImpl implements ServerCoreEventHandler {

	private final BridgeOcppImpl parent;

	public CoreEventHandlerImpl(BridgeOcppImpl parent) {
		this.parent = parent;
	}

	@Override
	public BootNotificationConfirmation handleBootNotificationRequest(UUID sessionIndex,
			BootNotificationRequest request) {
		this.parent.notifyListeners(sessionIndex, l -> l.onBootNotification(this.parent.getChargeBoxId(sessionIndex),
				request));
		return new BootNotificationConfirmation(Instant.now().atZone(ZoneOffset.UTC), 100,
				RegistrationStatus.Accepted);
	}

	@Override
	public AuthorizeConfirmation handleAuthorizeRequest(UUID sessionIndex, AuthorizeRequest request) {
		var tag = new IdTagInfo(AuthorizationStatus.Accepted);
		tag.setParentIdTag(request.getIdTag());
		return new AuthorizeConfirmation(tag);
	}

	@Override
	public DataTransferConfirmation handleDataTransferRequest(UUID sessionIndex, DataTransferRequest request) {
		return new DataTransferConfirmation(DataTransferStatus.Accepted);
	}

	@Override
	public HeartbeatConfirmation handleHeartbeatRequest(UUID sessionIndex, HeartbeatRequest request) {
		this.parent.notifyListeners(sessionIndex,
				l -> l.onHeartbeat(this.parent.getChargeBoxId(sessionIndex), request));
		return new HeartbeatConfirmation(Instant.now().atZone(ZoneOffset.UTC));
	}

	@Override
	public MeterValuesConfirmation handleMeterValuesRequest(UUID sessionIndex, MeterValuesRequest request) {
		this.parent.notifyListeners(sessionIndex,
				l -> l.onMeterValues(this.parent.getChargeBoxId(sessionIndex), request));
		return new MeterValuesConfirmation();
	}

	@Override
	public StartTransactionConfirmation handleStartTransactionRequest(UUID sessionIndex,
			StartTransactionRequest request) {
		this.parent.notifyListeners(sessionIndex,
				l -> l.onStartTransaction(this.parent.getChargeBoxId(sessionIndex), request));
		return new StartTransactionConfirmation(new IdTagInfo(AuthorizationStatus.Accepted),
				this.parent.nextTransactionId());
	}

	@Override
	public StatusNotificationConfirmation handleStatusNotificationRequest(UUID sessionIndex,
			StatusNotificationRequest request) {
		this.parent.notifyListeners(sessionIndex,
				l -> l.onStatusNotification(this.parent.getChargeBoxId(sessionIndex), request));
		return new StatusNotificationConfirmation();
	}

	@Override
	public StopTransactionConfirmation handleStopTransactionRequest(UUID sessionIndex, StopTransactionRequest request) {
		this.parent.notifyListeners(sessionIndex,
				l -> l.onStopTransaction(this.parent.getChargeBoxId(sessionIndex), request));
		return new StopTransactionConfirmation();
	}

}
