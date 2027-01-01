package io.openems.edge.timeofusetariff.rabotcharge;

import static io.openems.edge.timeofusetariff.api.utils.TimeOfUseTariffUtils.generateDebugLog;

import java.time.Instant;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableSortedMap;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.RabotCustomerLinkRequest;
import io.openems.common.jsonrpc.request.RabotRegisterCustomerRequest;
import io.openems.common.jsonrpc.response.RabotCustomerLinkResponse;
import io.openems.common.jsonrpc.response.RabotRegisterCustomerResponse;
import io.openems.common.jsonrpc.syncable.SyncableEntry;
import io.openems.common.jsonrpc.syncable.SyncableKey;
import io.openems.common.jsonrpc.syncable.types.SyncableRabotPriceData;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.oauth.ConnectionState;
import io.openems.edge.common.oauth.OAuthBackend;
import io.openems.edge.common.oauth.OAuthCore;
import io.openems.edge.common.oauth.OAuthProvider;
import io.openems.edge.common.oauth.jsonrpc.InitiateOAuthConnect;
import io.openems.edge.common.services.syncable.SyncableRepository;
import io.openems.edge.common.services.syncable.SyncableSubscription;
import io.openems.edge.controller.api.backend.api.ControllerApiBackend;
import io.openems.edge.controller.api.backend.services.BackendConnectionState;
import io.openems.edge.controller.api.backend.services.BackendConnectionStateListener;
import io.openems.edge.timeofusetariff.api.TimeOfUsePrices;
import io.openems.edge.timeofusetariff.api.TimeOfUseTariff;

/**
 * Time-Of-Use Tariff for rabot.energy. The rabot partner token is managed by
 * the OpenEMS Backend only; this Edge registers its customer number at the
 * Backend and receives raw price data (zone prices + contract cost components)
 * via {@link SyncableKey.RabotPrices}. The final price is calculated locally,
 * so individual price components can be displayed later.
 */
@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "TimeOfUseTariff.RabotCharge", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
public class TimeOfUseTariffRabotChargeImpl extends AbstractOpenemsComponent
		implements TimeOfUseTariff, OpenemsComponent, TimeOfUseTariffRabotCharge, OAuthProvider {

	private static final double VAT_GERMANY = 1.19;
	// 1 ct/kWh = 10 EUR/MWh
	private static final double CENT_PER_KWH_TO_EUR_PER_MWH = 10.0;

	private final Logger log = LoggerFactory.getLogger(TimeOfUseTariffRabotChargeImpl.class);
	private final AtomicReference<TimeOfUsePrices> prices = new AtomicReference<>(TimeOfUsePrices.EMPTY_PRICES);

	@Reference
	private Meta meta;

	@Reference
	private ComponentManager componentManager;

	@Reference
	private ConfigurationAdmin configurationAdmin;

	@Reference
	private OAuthBackend authBackend;

	@Reference
	private ControllerApiBackend controllerApiBackend;

	@Reference
	private SyncableRepository syncableRepository;

	@Reference
	private BackendConnectionStateListener backendConnectionStateListener;

	// accessed from JSON-RPC, backend-answer and connection-listener threads
	private volatile String customerNumber;
	private volatile String customerToken;
	private volatile OAuthBackend.OAuthClientBackendRegistration oAuthClientBackendRegistration;
	private volatile InitiatedConnectState lastConnectionStateInitiator;

	// guards the subscription and the deactivated flag; resubscribe runs on the
	// OSGi thread and on the backend-answer thread
	private final Object rabotPricesLock = new Object();
	private SyncableSubscription<SyncableRabotPriceData> rabotPricesSubscription;
	private boolean deactivated;

	// incremented on disconnect; in-flight registrations of the previous epoch are
	// dropped when they complete
	private final AtomicLong registrationEpoch = new AtomicLong();

	private final Consumer<BackendConnectionState> onBackendConnectionStateFunc = this::handleBackendConnectionState;
	private final Consumer<SyncableEntry<SyncableRabotPriceData>> onRabotPricesFunc = this::handleRabotPrices;

	private record InitiatedConnectState(String state) {
	}

	public TimeOfUseTariffRabotChargeImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				OAuthProvider.ChannelId.values(), //
				TimeOfUseTariffRabotCharge.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());

		// the OAuth provider has to stay usable when the component is disabled,
		// otherwise initiateConnect() fails on the missing registration
		this.oAuthClientBackendRegistration = new OAuthBackend.OAuthClientBackendRegistration(
				config.backendOAuthClientIdentifier(), List.of("openid", "profile"));

		if (!config.enabled()) {
			this._setOAuthConnectionState(ConnectionState.NOT_CONNECTED);
			return;
		}

		this.customerToken = config.customerToken();
		this.backendConnectionStateListener.getConnectionState().subscribe(this.onBackendConnectionStateFunc);
		synchronized (this.rabotPricesLock) {
			this.deactivated = false;
		}
		this.resubscribeRabotPrices();

		if (this.customerToken == null || this.customerToken.isBlank()) {
			this.log.info("No customer configured yet. Waiting for OAuth customer-link flow.");
			this._setOAuthConnectionState(ConnectionState.NOT_CONNECTED);
		}
		// registration happens in handleBackendConnectionState once the backend is
		// connected
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();
		this.backendConnectionStateListener.getConnectionState().unsubscribe(this.onBackendConnectionStateFunc);
		synchronized (this.rabotPricesLock) {
			this.deactivated = true;
			this.disposeRabotPricesSubscription();
		}
	}

	@Override
	public OAuthCore.OAuthMetaInfo getMetaInfo() {
		return new OAuthCore.OAuthMetaInfo(this.id(), this.alias(), "Connect to Rabot Charge");
	}

	@Override
	public CompletableFuture<InitiateOAuthConnect.Response> initiateConnect() {
		final var state = UUID.randomUUID().toString();
		this.lastConnectionStateInitiator = new InitiatedConnectState(state);

		return this.authBackend.getInitMetadata(this.oAuthClientBackendRegistration.identifier()) //
				.thenCompose(metadata -> {
					final var redirectUrl = metadata.redirectUrl();
					// include the state in the redirect url, so rabot returns it on the callback
					// and the UI can verify it against its cookie state
					final var redirectUrlWithState = redirectUrl + (redirectUrl.contains("?") ? "&" : "?") + "state="
							+ state;
					// the customer link is created by the backend, which holds the partner
					// credentials
					return this.controllerApiBackend //
							.sendRequest(null, new RabotCustomerLinkRequest(redirectUrlWithState)) //
							.thenApply(r -> {
								try {
									return RabotCustomerLinkResponse.from(r).getAuthorizationUrl();
								} catch (OpenemsNamedException e) {
									throw new CompletionException(e);
								}
							}) //
							.thenApply(authUrl -> new InitiateOAuthConnect.Response(//
									authUrl, //
									"", // ClientID not used here
									metadata.redirectUrl(), //
									this.oAuthClientBackendRegistration.scopes(), //
									state, //
									null, //
									null //
					));
				});
	}

	@Override
	public CompletableFuture<Void> connectCode(String state, String code) {
		final var lastConnectionStateInitiator = this.lastConnectionStateInitiator;
		if (lastConnectionStateInitiator == null) {
			throw new RuntimeException("No ongoing connection");
		}
		if (!lastConnectionStateInitiator.state().equals(state)) {
			throw new RuntimeException("States do not match");
		}
		if (code == null || code.isBlank()) {
			throw new RuntimeException("Code must not be empty");
		}
		// state is single-use
		this.lastConnectionStateInitiator = null;

		// the 'code' here IS the customerNumber ('customerNumberQueryParameterName':
		// 'code');
		// kept in memory only until the backend answers with a customer token
		this.customerNumber = code;
		// CONNECTED is set once the backend confirms the registration
		this._setOAuthConnectionState(ConnectionState.VALIDATING);
		this.sendRegistration();

		return CompletableFuture.completedFuture(null);
	}

	@Override
	public void disconnect() {
		this.registrationEpoch.incrementAndGet();
		this.controllerApiBackend //
				.sendRequest(null, new RabotRegisterCustomerRequest("")) //
				.whenComplete((_, error) -> {
					if (error != null) {
						this.log.warn("Unable to unregister rabot customer at backend", error);
					}
				});
		this.customerNumber = null;
		this.customerToken = null;
		// invalidate a pending initiateConnect flow, so a late OAuth callback cannot
		// reconnect
		this.lastConnectionStateInitiator = null;
		OpenemsComponent.updateConfigurationProperty(this.configurationAdmin, this.servicePid(), "customerToken", "");
		this._setOAuthConnectionState(ConnectionState.NOT_CONNECTED);
		this.prices.set(TimeOfUsePrices.EMPTY_PRICES);
		this._setPriceSource(null);
	}

	private void handleBackendConnectionState(BackendConnectionState state) {
		if (state instanceof BackendConnectionState.Connected) {
			// always send the current registration, so a stale mapping at the backend is
			// cleared
			this.sendRegistration();
		}
	}

	private void resubscribeRabotPrices() {
		synchronized (this.rabotPricesLock) {
			if (this.deactivated) {
				return;
			}
			this.disposeRabotPricesSubscription();
			this.rabotPricesSubscription = this.syncableRepository.subscribe(new SyncableKey.RabotPrices());
			this.rabotPricesSubscription.getEntry().subscribe(this.onRabotPricesFunc);
		}
	}

	// must be called while holding rabotPricesLock
	private void disposeRabotPricesSubscription() {
		if (this.rabotPricesSubscription != null) {
			this.rabotPricesSubscription.getEntry().unsubscribe(this.onRabotPricesFunc);
			this.rabotPricesSubscription.dispose();
			this.rabotPricesSubscription = null;
		}
	}

	// pushed raw prices are converted locally: (net ct/kWh * VAT + fees gross
	// ct/kWh) * 10 = EUR/MWh
	private void handleRabotPrices(SyncableEntry<SyncableRabotPriceData> entry) {
		if (entry == null || entry.value() == null) {
			// no prices -> last prices are intentionally kept until they age out
			this._setPriceSource(null);
			return;
		}
		final var data = entry.value();
		if (data.zonePrices() == null || data.costComponents() == null) {
			// not expected from the wire format -> treat like no prices
			this._setPriceSource(null);
			return;
		}
		this._setPriceSource(data.source());

		var feesGross = data.variableFeesGross();
		// duplicate instants (e.g. a DST label sent more than twice) must not throw;
		// the first slot wins
		var result = new TreeMap<Instant, Double>();
		for (var slot : data.zonePrices()) {
			var grossCtPerKwh = slot.netCtPerKwh() * VAT_GERMANY + feesGross;
			result.putIfAbsent(slot.at(), grossCtPerKwh * CENT_PER_KWH_TO_EUR_PER_MWH);
		}
		this.prices.set(TimeOfUsePrices.from(ImmutableSortedMap.copyOf(result)));
	}

	private void sendRegistration() {
		// a token replaces the plain customer number; both blank means unregister
		final var customerToken = this.customerToken == null ? "" : this.customerToken;
		final var customerNumber = customerToken.isBlank() && this.customerNumber != null ? this.customerNumber : "";
		final var hasCustomer = !customerNumber.isBlank() || !customerToken.isBlank();
		final var epoch = this.registrationEpoch.get();
		this.controllerApiBackend //
				.sendRequest(null, new RabotRegisterCustomerRequest(customerNumber, customerToken)) //
				.whenComplete((response, error) -> {
					if (epoch != this.registrationEpoch.get()) {
						// a disconnect happened while the request was in flight
						return;
					}
					if (error != null) {
						this.log.warn("Unable to send rabot customer registration to backend", error);
						var permanent = false;
						if (!customerToken.isBlank() && error instanceof OpenemsNamedException ne
								&& ne.getError() == OpenemsError.COMMON_AUTHENTICATION_FAILED) {
							// stored token rejected (e.g. after a secret rotation): drop it, so a
							// new OAuth customer-link flow can start
							this.customerToken = null;
							OpenemsComponent.updateConfigurationProperty(this.configurationAdmin, this.servicePid(),
									"customerToken", "");
							permanent = true;
						} else if (customerToken.isBlank() && !customerNumber.isBlank()
								&& error instanceof OpenemsNamedException ne
								&& (ne.getError() == OpenemsError.BACKEND_RABOT_NO_PENDING_LINK_FLOW
										|| ne.getError() == OpenemsError.BACKEND_RABOT_CUSTOMER_ALREADY_BOUND)) {
							// link window at the backend was consumed or expired, or the customer
							// number is bound to another edge: drop the stale customer number, so
							// reconnects do not re-send a doomed registration
							this.customerNumber = null;
							permanent = true;
						}
						// transient errors stay VALIDATING; the registration is re-sent on the
						// next backend reconnect
						this._setOAuthConnectionState(
								permanent || !hasCustomer ? ConnectionState.NOT_CONNECTED : ConnectionState.VALIDATING);
						return;
					}
					this.handleRegistrationResponse(response);
					this._setOAuthConnectionState(hasCustomer //
							? ConnectionState.CONNECTED //
							: ConnectionState.NOT_CONNECTED);
					this.resubscribeRabotPrices();
				});
	}

	// migrates the plain customer number to the backend-issued token; the plain
	// number is never persisted
	private void handleRegistrationResponse(JsonrpcResponseSuccess response) {
		final String newToken;
		try {
			newToken = RabotRegisterCustomerResponse.from(response).getToken();
		} catch (OpenemsNamedException e) {
			// backend without token support
			return;
		}
		if (newToken == null || newToken.isBlank()) {
			return;
		}
		if (newToken.equals(this.customerToken)) {
			return;
		}
		this.customerToken = newToken;
		OpenemsComponent.updateConfigurationProperty(this.configurationAdmin, this.servicePid(), "customerToken",
				newToken);
		this.customerNumber = null;
	}

	@Override
	public TimeOfUsePrices getPrices() {
		return TimeOfUsePrices.from(Instant.now(this.componentManager.getClock()), this.prices.get());
	}

	@Override
	public String debugLog() {
		return generateDebugLog(this, this.meta.getCurrency());
	}

}
