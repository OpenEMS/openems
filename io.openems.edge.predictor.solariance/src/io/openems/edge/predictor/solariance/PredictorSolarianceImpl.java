package io.openems.edge.predictor.solariance;

import static io.openems.common.utils.DateUtils.roundDownToQuarter;
import static io.openems.edge.common.channel.ChannelUtils.setValue;
import static io.openems.edge.predictor.api.prediction.Prediction.EMPTY_PREDICTION;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.event.propertytypes.EventTopics;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.bridge.http.api.BridgeHttp;
import io.openems.common.bridge.http.api.BridgeHttpFactory;
import io.openems.common.bridge.http.api.HttpError;
import io.openems.common.bridge.http.api.HttpResponse;
import io.openems.common.bridge.http.time.HttpBridgeTimeService;
import io.openems.common.bridge.http.time.HttpBridgeTimeServiceDefinition;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.types.ChannelAddress;
import io.openems.common.types.HttpStatus;
import io.openems.edge.common.component.ClockProvider;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.meta.ThirdPartyUsageAcceptance;
import io.openems.edge.common.sum.Sum;
import io.openems.edge.predictor.api.prediction.AbstractPredictor;
import io.openems.edge.predictor.api.prediction.Prediction;
import io.openems.edge.predictor.api.prediction.Predictor;
import io.openems.edge.predictor.solariance.SystemForecast.Status;

@Designate(ocd = Config.class, factory = true)
@Component(//
		name = "Predictor.Solariance", //
		immediate = true, //
		configurationPolicy = ConfigurationPolicy.REQUIRE //
)
@EventTopics({ //
		EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
})
public class PredictorSolarianceImpl extends AbstractPredictor
		implements PredictorSolariance, Predictor, OpenemsComponent, EventHandler {

	/** A forecast received longer ago than this is not used any more. */
	static final Duration MAX_FORECAST_AGE = Duration.ofHours(6);
	/** The maximum length of a prediction: 48 hours. */
	static final int MAX_QUARTERS = 192;
	/** The measured production of this period is uploaded every hour. */
	static final Duration UPLOAD_WINDOW = Duration.ofHours(2);
	/** The upload runs every hour at this minute, plus jitter. */
	static final int UPLOAD_MINUTE = 7;
	static final int UPLOAD_JITTER_SECONDS = 300;

	private static final Duration QUARTER = Duration.ofMinutes(ForecastParser.MINUTES_PER_QUARTER);

	private final Logger log = LoggerFactory.getLogger(PredictorSolarianceImpl.class);
	private final Map<String, SystemForecast> forecasts = new ConcurrentHashMap<>();
	private final ProductionRecorder productionRecorder = new ProductionRecorder();

	@Reference
	private ComponentManager componentManager;

	@Reference
	private Meta meta;

	@Reference
	private Sum sum;

	@Reference
	private BridgeHttpFactory httpBridgeFactory;
	private BridgeHttp httpBridge;
	private HttpBridgeTimeService timeService;

	private String apiBase = SolarianceApi.DEFAULT_API_BASE;
	private String accessToken = "";
	private List<String> systemIds = List.of();
	private boolean uploadEnabled;
	private Instant nextUpload = Instant.MAX;

	public PredictorSolarianceImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				PredictorSolariance.ChannelId.values() //
		);
	}

	@Activate
	private void activate(ComponentContext context, Config config) throws OpenemsNamedException {
		super.activate(context, config.id(), config.alias(), config.enabled(), config.logVerbosity(),
				config.channelAddresses());

		this.apiBase = SolarianceApi.normaliseApiBase(config.apiBase());
		this.accessToken = SolarianceApi.normaliseToken(config.accessToken());
		this.systemIds = Stream.of(Objects.requireNonNullElse(config.systemIds(), new String[0])) //
				.filter(Objects::nonNull) //
				.map(String::strip) //
				.filter(systemId -> !systemId.isEmpty()) //
				.distinct() //
				.toList();
		this.uploadEnabled = config.uploadEnabled();

		if (!config.enabled()) {
			return;
		}
		if (this.accessToken.isEmpty() || this.systemIds.isEmpty()) {
			this.logWarn(this.log, "Solariance needs an Access Token and at least one System-ID");
			return;
		}

		this.httpBridge = this.httpBridgeFactory.get();
		this.timeService = this.httpBridge.createService(HttpBridgeTimeServiceDefinition.INSTANCE);
		for (var systemId : this.systemIds) {
			this.forecasts.put(systemId, SystemForecast.PENDING);
			this.timeService.subscribeTime(//
					new ForecastDelayTimeProvider(), //
					SolarianceApi.forecastEndpoint(this.apiBase, this.accessToken, systemId), //
					response -> this.handleForecastResponse(systemId, response), //
					error -> this.handleForecastError(systemId, error));
		}
		this.nextUpload = nextUploadTime(Instant.now(this.componentManager.getClock()));
	}

	@Deactivate
	protected void deactivate() {
		if (this.timeService != null) {
			this.timeService.removeAllTimeEndpoints();
			this.timeService = null;
		}
		if (this.httpBridge != null) {
			this.httpBridgeFactory.unget(this.httpBridge);
			this.httpBridge = null;
		}
		this.forecasts.clear();
		super.deactivate();
	}

	@Override
	public void handleEvent(Event event) {
		if (!this.isEnabled() || this.httpBridge == null) {
			return;
		}
		switch (event.getTopic()) {
		case EdgeEventConstants.TOPIC_CYCLE_AFTER_PROCESS_IMAGE //
			-> this.recordAndUploadProduction();
		}
	}

	@Override
	protected Prediction createNewPrediction(ChannelAddress channelAddress) {
		final var now = Instant.now(this.componentManager.getClock());
		final var forecastsToSum = new ArrayList<SortedMap<Instant, Integer>>();
		for (var systemId : this.systemIds) {
			final var forecast = this.forecasts.get(systemId);
			if (forecast == null || !forecast.isUsable(now, MAX_FORECAST_AGE)) {
				// A sum without one of the systems would understate the production
				return EMPTY_PREDICTION;
			}
			forecastsToSum.add(forecast.quarters());
		}
		if (forecastsToSum.isEmpty()) {
			return EMPTY_PREDICTION;
		}
		final var start = roundDownToQuarter(now);
		return Prediction.from(this.sum, channelAddress, start, sumQuarters(forecastsToSum, start, MAX_QUARTERS));
	}

	@Override
	protected ClockProvider getClockProvider() {
		return this.componentManager;
	}

	/**
	 * Sums the forecasts per quarter hour, from {@code start} on, until the first
	 * quarter that one of the forecasts does not cover.
	 *
	 * @param forecasts   the forecasts in W per quarter hour
	 * @param start       the start of the first quarter
	 * @param maxQuarters the maximum number of quarters
	 * @return the sums in W, one per quarter hour
	 */
	static Integer[] sumQuarters(List<? extends SortedMap<Instant, Integer>> forecasts, Instant start,
			int maxQuarters) {
		final var result = new ArrayList<Integer>(maxQuarters);
		for (var i = 0; i < maxQuarters; i++) {
			final var total = sumAt(forecasts, start.plus(QUARTER.multipliedBy(i)));
			if (total == null) {
				break;
			}
			result.add(total);
		}
		return result.toArray(Integer[]::new);
	}

	/**
	 * Gets the time of the next upload: the next full hour plus
	 * {@link #UPLOAD_MINUTE} minutes, plus up to {@link #UPLOAD_JITTER_SECONDS}.
	 *
	 * @param now the current time
	 * @return the time of the next upload
	 */
	static Instant nextUploadTime(Instant now) {
		var next = now.truncatedTo(ChronoUnit.HOURS).plus(Duration.ofMinutes(UPLOAD_MINUTE));
		if (!next.isAfter(now)) {
			next = next.plus(Duration.ofHours(1));
		}
		return next.plusSeconds(ThreadLocalRandom.current().nextInt(UPLOAD_JITTER_SECONDS));
	}

	private static Integer sumAt(List<? extends SortedMap<Instant, Integer>> forecasts, Instant quarter) {
		var total = 0;
		for (var forecast : forecasts) {
			final var value = forecast.get(quarter);
			if (value == null) {
				return null;
			}
			total += value;
		}
		return total;
	}

	private void handleForecastResponse(String systemId, HttpResponse<String> response) {
		final var now = Instant.now(this.componentManager.getClock());
		final var statusCode = response.status().code();
		if (statusCode == HttpStatus.NO_CONTENT.code()) {
			this.updateForecast(systemId, _ -> SystemForecast.noForecastYet(now), statusCode);
			return;
		}
		try {
			final var quarters = ForecastParser.parse(response.data());
			this.updateForecast(systemId, _ -> SystemForecast.received(quarters, now), statusCode);
		} catch (OpenemsNamedException | RuntimeException e) {
			this.updateForecast(systemId, f -> f.withStatus(Status.SERVER_ERROR, null), statusCode);
			this.logWarn(this.log, "Unable to read the Solariance forecast of [" + systemId + "]: " + e.getMessage());
		}
	}

	private void handleForecastError(String systemId, HttpError error) {
		final var statusCode = SolarianceApi.statusCode(error);
		final var status = toStatus(statusCode);
		final var reason = status == Status.REFUSED //
				? SolarianceApi.refusedReason(SolarianceApi.errorBody(error)).orElse(null) //
				: null;
		this.updateForecast(systemId, f -> f.withStatus(status, reason), statusCode);
		this.logWarn(this.log, "Unable to get the Solariance forecast of [" + systemId + "]: " + status
				+ (reason != null ? " (" + reason + ")" : "") + ", HTTP " + statusCode);
	}

	private static Status toStatus(int statusCode) {
		if (statusCode == HttpStatus.UNAUTHORIZED.code()) {
			return Status.AUTHENTICATION_FAILED;
		}
		if (statusCode == HttpStatus.FORBIDDEN.code()) {
			return Status.REFUSED;
		}
		if (statusCode == HttpStatus.TOO_MANY_REQUESTS.code()) {
			return Status.RATE_LIMITED;
		}
		return Status.SERVER_ERROR;
	}

	private synchronized void updateForecast(String systemId, UnaryOperator<SystemForecast> update,
			int httpStatusCode) {
		this.forecasts.compute(systemId,
				(_, forecast) -> update.apply(forecast != null ? forecast : SystemForecast.PENDING));

		final var statuses = this.forecasts.values().stream() //
				.map(SystemForecast::status) //
				.toList();
		setValue(this, PredictorSolariance.ChannelId.HTTP_STATUS_CODE, httpStatusCode);
		setValue(this, PredictorSolariance.ChannelId.STATUS_AUTHENTICATION_FAILED,
				statuses.contains(Status.AUTHENTICATION_FAILED));
		setValue(this, PredictorSolariance.ChannelId.STATUS_REFUSED, statuses.contains(Status.REFUSED));
		setValue(this, PredictorSolariance.ChannelId.REFUSED_REASON, this.forecasts.values().stream() //
				.filter(forecast -> forecast.status() == Status.REFUSED) //
				.map(SystemForecast::reason) //
				.filter(Objects::nonNull) //
				.findFirst() //
				.orElse(null));
		setValue(this, PredictorSolariance.ChannelId.STATUS_RATE_LIMITED, statuses.contains(Status.RATE_LIMITED));
		setValue(this, PredictorSolariance.ChannelId.STATUS_SERVER_ERROR, statuses.contains(Status.SERVER_ERROR));
		setValue(this, PredictorSolariance.ChannelId.STATUS_NO_FORECAST_YET, statuses.contains(Status.NO_FORECAST_YET));
	}

	private void recordAndUploadProduction() {
		// Nothing is recorded or sent unless third-party usage is accepted in Meta
		final var isAccepted = this.meta.getThirdPartyUsageAcceptance() == ThirdPartyUsageAcceptance.ACCEPTED;
		setValue(this, PredictorSolariance.ChannelId.THIRD_PARTY_USAGE_NOT_ACCEPTED, this.uploadEnabled && !isAccepted);
		if (!this.uploadEnabled || !isAccepted) {
			return;
		}
		final var now = Instant.now(this.componentManager.getClock());
		this.productionRecorder.record(now, this.sum.getProductionActiveEnergy().get());
		if (now.isBefore(this.nextUpload)) {
			return;
		}
		this.nextUpload = nextUploadTime(now);

		final var end = roundDownToQuarter(now);
		final var energyPerQuarter = this.productionRecorder.energyPerQuarter(end.minus(UPLOAD_WINDOW), end);
		if (energyPerQuarter.isEmpty()) {
			return;
		}
		// Splitting one meter across several systems is not possible
		final var endpoint = SolarianceApi.uploadEndpoint(this.apiBase, this.accessToken, this.systemIds.get(0),
				energyPerQuarter);
		this.httpBridge.request(endpoint) //
				.whenComplete(this::handleUploadResult);
	}

	private void handleUploadResult(HttpResponse<String> response, Throwable throwable) {
		if (throwable != null) {
			final var cause = throwable instanceof CompletionException && throwable.getCause() != null //
					? throwable.getCause() //
					: throwable;
			final var error = cause instanceof HttpError httpError ? httpError : new HttpError.UnknownError(cause);
			final var reason = SolarianceApi.refusedReason(SolarianceApi.errorBody(error)).orElse("no reason given");
			setValue(this, PredictorSolariance.ChannelId.STATUS_UPLOAD_FAILED, true);
			this.logWarn(this.log, "Unable to upload the measured production to Solariance: HTTP "
					+ SolarianceApi.statusCode(error) + " (" + reason + ")");
			return;
		}
		final var rejection = SolarianceApi.uploadRejection(response.data());
		setValue(this, PredictorSolariance.ChannelId.STATUS_UPLOAD_FAILED, rejection.isPresent());
		rejection.ifPresent(reason -> this.logWarn(this.log, "Solariance rejected the measured production: " + reason));
	}
}
