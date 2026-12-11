package io.openems.edge.io.shelly.common.gen2;

import static io.openems.edge.common.channel.ChannelUtils.setValue;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.BridgeHttpFactory;
import io.openems.common.bridge.http.logging.HttpBridgeLoggingServiceConfiguration;
import io.openems.common.bridge.http.logging.HttpBridgeLoggingServiceDefinition;
import io.openems.common.bridge.http.metric.HttpBridgeMetricService;
import io.openems.common.bridge.http.metric.HttpBridgeMetricServiceDefinition;
import io.openems.common.types.DebugMode;
import io.openems.common.types.Result;
import io.openems.common.utils.StringUtils;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleService;
import io.openems.edge.bridge.http.cycle.HttpBridgeCycleServiceDefinition;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.mdns.MDnsDiscovery;
import io.openems.edge.io.shelly.common.HttpBridgeShellyService;
import io.openems.edge.io.shelly.common.ShellyMdnsResolver;

public abstract class IoGen2ShellyBaseImpl extends AbstractOpenemsComponent
		implements IoGen2ShellyBase, OpenemsComponent {
	private final Logger log = LoggerFactory.getLogger(IoGen2ShellyBaseImpl.class);

	@Reference
	protected volatile ConfigurationAdmin configurationAdmin;

	protected String baseUrl;
	protected boolean enableDeviceValidation;
	protected HttpBridgeShellyService shellyService;
	protected ShellyMdnsResolver mdnsResolver;
	protected BridgeHttp httpBridge;
	protected HttpBridgeCycleService cycleService;
	protected HttpBridgeMetricService<String> metricService;

	private String lastKnownIp;
	private volatile boolean activated;

	protected IoGen2ShellyBaseImpl(//
			io.openems.edge.common.channel.ChannelId[] firstInitialChannelIds, //
			io.openems.edge.common.channel.ChannelId[]... furtherInitialChannelIds //
	) {
		super(//
				firstInitialChannelIds, //
				furtherInitialChannelIds //
		);
	}

	protected synchronized void activate(ComponentContext context, String id, String alias, boolean enabled, String ip,
			String mdnsName, DebugMode debugMode, boolean enableDeviceValidation) {
		super.activate(context, id, alias, enabled);
		this.activated = true;
		this.httpBridge = this.getHttpBridgeFactory().get();
		this.httpBridge.setDebugMode(debugMode);
		if (debugMode == DebugMode.DETAILED) {
			this.metricService = this.httpBridge.createService(HttpBridgeMetricServiceDefinition.byUrl());
		}
		this.httpBridge.createService(new HttpBridgeLoggingServiceDefinition(
				HttpBridgeLoggingServiceConfiguration.DEFAULT.withContextId(id)));

		this.cycleService = this.httpBridge.createService(this.getHttpBridgeCycleServiceDefinition());

		if (!enabled) {
			return;
		}

		this.enableDeviceValidation = enableDeviceValidation && this.getSupportedShellyDeviceTypes() != null;
		this.shellyService = this.getHttpBridgeShellyServiceDefinition().create(this.httpBridge, null, null);

		if (!StringUtils.isNullOrBlank(mdnsName)) {
			// defaults to ip if mdns is unavailable
			if (!StringUtils.isNullOrBlank(ip)) {
				this.lastKnownIp = ip;
				this.subscribe(ip);
			}
			this.mdnsResolver = new ShellyMdnsResolver(mdnsName, this.getMDnsDiscovery(), this::onIpAddressResolved);
			this.mdnsResolver.subscribe();

		} else if (!StringUtils.isNullOrBlank(ip)) {
			this.subscribe(ip);

		} else {
			this.logWarn(this.log, "No valid IP or MDNS Name configured.");
			setValue(this, IoGen2ShellyBase.ChannelId.SLAVE_COMMUNICATION_FAILED, true);
		}
	}

	@Override
	@Deactivate
	protected synchronized void deactivate() {
		this.unsubscribe();
		this.activated = false;
		if (this.mdnsResolver != null) {
			this.mdnsResolver.unsubscribe();
			this.mdnsResolver = null;
		}

		this.getHttpBridgeFactory().unget(this.httpBridge);
		this.httpBridge = null;

		super.deactivate();
	}

	protected synchronized void onIpAddressResolved(String ipAddress) {
		if (!StringUtils.isNullOrBlank(ipAddress)) {
			if (ipAddress.equals(this.lastKnownIp)) {
				this.subscribe(ipAddress);

			} else {
				this.lastKnownIp = ipAddress;
				if (OpenemsComponent.updateConfigurationProperty(this.configurationAdmin, this.servicePid(), "ip",
						ipAddress)) {
					this.logInfo(this.log, "Persisted last valid IP [" + ipAddress + "] for [" + this.id()
							+ "]. Component will be re-activated.");
				} else {
					this.subscribe(ipAddress);
				}
			}

		} else if (this.lastKnownIp != null) {
			this.logInfo(this.log, "MDNS connection lost. Falling back to last known IP [" + this.lastKnownIp + "]");
			this.subscribe(this.lastKnownIp);
		}
	}

	protected abstract void subscribeDataCalls();

	private synchronized void subscribe(String ip) {
		if (!this.activated) {
			return;
		}

		final var newBaseUrl = "http://" + ip;
		if (newBaseUrl.equals(this.baseUrl)) {
			return; // already subscribed to this IP
		}
		this.unsubscribe();

		this.log.info("Subscribing to Shelly at IP {}", ip);

		this.baseUrl = newBaseUrl;
		this.shellyService.setBaseUrl(this.baseUrl);

		if (this.enableDeviceValidation) {
			this.shellyService.subscribeToGen2DeviceInfo(this::onDeviceTypeValidationResult);
		} else {
			setValue(this, IoGen2ShellyBase.ChannelId.WRONG_DEVICE_TYPE, false);
		}

		this.subscribeDataCalls();
	}

	private synchronized void unsubscribe() {
		this.baseUrl = null;
		try {
			this.shellyService.close();
		} catch (Exception ex) {
			this.logWarn(this.log, "Can't close shelly service: " + ex.getMessage());
		}
		this.cycleService.removeAllCycleEndpoints();
	}

	private void onDeviceTypeValidationResult(Result<Gen2RpcDeviceInfo> result) {
		switch (result) {
		case Result.Ok(var deviceInfo) -> {
			setValue(this, IoGen2ShellyBase.ChannelId.SHELLY_MODEL_NAME, deviceInfo.app());
			setValue(this, IoGen2ShellyBase.ChannelId.WRONG_DEVICE_TYPE,
					!deviceInfo.isDeviceType(this.getSupportedShellyDeviceTypes()));
		}
		case Result.Error(var exception) -> {
			this.logWarn(this.log, "Can't read shelly device type: " + exception.getMessage());
		}
		}
	}

	protected abstract BridgeHttpFactory getHttpBridgeFactory();

	protected abstract HttpBridgeCycleServiceDefinition getHttpBridgeCycleServiceDefinition();

	protected abstract HttpBridgeShellyService.HttpBridgeShellyServiceDefinition getHttpBridgeShellyServiceDefinition();

	protected abstract MDnsDiscovery getMDnsDiscovery();

}
