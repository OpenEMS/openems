package io.openems.edge.evse.bridge.ocpp;

import static org.osgi.service.component.annotations.ConfigurationPolicy.REQUIRE;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

import eu.chargetime.ocpp.NotConnectedException;
import eu.chargetime.ocpp.OccurenceConstraintException;
import eu.chargetime.ocpp.UnsupportedFeatureException;
import eu.chargetime.ocpp.model.Confirmation;
import eu.chargetime.ocpp.model.Request;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.evse.bridge.ocpp.api.BridgeOcpp;
import io.openems.edge.evse.bridge.ocpp.api.OcppEventListener;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Bridge.Ocpp", //
		immediate = true, //
		configurationPolicy = REQUIRE //
)
public class BridgeOcppImpl extends AbstractOpenemsComponent implements BridgeOcpp, OpenemsComponent {

	private final Map<String, UUID> sessionsByChargeBoxId = new ConcurrentHashMap<>();
	private final Map<UUID, String> chargeBoxIdsBySession = new ConcurrentHashMap<>();
	private final Map<String, List<OcppEventListener>> listenersByChargeBoxId = new ConcurrentHashMap<>();
	private final AtomicInteger transactionIdCounter = new AtomicInteger();

	@Reference
	protected ComponentManager componentManager;

	private Config config;
	private OcppJsonServer server;

	public BridgeOcppImpl() {
		super(//
				OpenemsComponent.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), "", config.enabled());
		this.config = config;
		this.server = new OcppJsonServer(this);
		this.server.activate(config.port());
	}

	@Modified
	private void modified(ComponentContext context, Config config) {
		if (this.config != null && this.config.port() != config.port()) {
			this.server.deactivate();
			this.server = new OcppJsonServer(this);
			this.server.activate(config.port());
		}
		this.config = config;
		super.modified(context, config.id(), "", config.enabled());
	}

	@Override
	@Deactivate
	protected void deactivate() {
		if (this.server != null) {
			this.server.deactivate();
		}
		super.deactivate();
	}

	@Override
	public CompletionStage<Confirmation> send(String chargeBoxId, Request request)
			throws NotConnectedException, UnsupportedFeatureException, OccurenceConstraintException {
		var session = this.sessionsByChargeBoxId.get(chargeBoxId);
		if (session == null) {
			throw new NotConnectedException();
		}
		return this.server.send(session, request);
	}

	@Override
	public void addChargePointListener(String chargeBoxId, OcppEventListener listener) {
		this.listenersByChargeBoxId //
				.computeIfAbsent(chargeBoxId, _ -> new CopyOnWriteArrayList<>()) //
				.add(listener);
	}

	@Override
	public void removeChargePointListener(String chargeBoxId, OcppEventListener listener) {
		var listeners = this.listenersByChargeBoxId.get(chargeBoxId);
		if (listeners != null) {
			listeners.remove(listener);
		}
	}

	@Override
	public boolean isConnected(String chargeBoxId) {
		return this.sessionsByChargeBoxId.containsKey(chargeBoxId);
	}

	void putSession(String chargeBoxId, UUID session) {
		this.sessionsByChargeBoxId.put(chargeBoxId, session);
		this.chargeBoxIdsBySession.put(session, chargeBoxId);
	}

	String removeSession(UUID session) {
		var chargeBoxId = this.chargeBoxIdsBySession.remove(session);
		if (chargeBoxId != null) {
			this.sessionsByChargeBoxId.remove(chargeBoxId, session);
		}
		return chargeBoxId;
	}

	String getChargeBoxId(UUID session) {
		return this.chargeBoxIdsBySession.get(session);
	}

	int nextTransactionId() {
		return this.transactionIdCounter.incrementAndGet();
	}

	void notifyListeners(UUID session, Consumer<OcppEventListener> notification) {
		var chargeBoxId = this.getChargeBoxId(session);
		if (chargeBoxId == null) {
			return;
		}
		this.notifyChargeBoxId(chargeBoxId, notification);
	}

	void notifyChargeBoxId(String chargeBoxId, Consumer<OcppEventListener> notification) {
		var listeners = this.listenersByChargeBoxId.get(chargeBoxId);
		if (listeners == null) {
			return;
		}
		for (var listener : listeners) {
			notification.accept(listener);
		}
	}

	Set<String> getConnectedChargeBoxIds() {
		return this.sessionsByChargeBoxId.keySet();
	}

}
