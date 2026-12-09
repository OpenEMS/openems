package io.openems.backend.core.jsonrpcrequesthandler;

import static io.openems.common.utils.JsonUtils.getAsOptionalBoolean;
import static io.openems.common.utils.JsonUtils.getAsOptionalString;
import static io.openems.common.utils.JsonUtils.getAsString;
import static java.util.Collections.emptyMap;

import java.io.IOException;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import io.openems.backend.common.metadata.AppCenterHandler;
import io.openems.backend.common.metadata.Edge;
import io.openems.backend.common.metadata.Metadata.GenericSystemLog;
import io.openems.backend.common.metadata.User;
import io.openems.common.event.EventBuilder;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.base.JsonrpcResponseSuccess;
import io.openems.common.jsonrpc.request.AppCenterRequest;
import io.openems.common.jsonrpc.request.ComponentJsonApiRequest;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.request.GetEdgeConfigRequest;
import io.openems.common.jsonrpc.request.QueryHistoricTimeseriesDataRequest;
import io.openems.common.jsonrpc.request.QueryHistoricTimeseriesEnergyPerPeriodRequest;
import io.openems.common.jsonrpc.request.QueryHistoricTimeseriesEnergyRequest;
import io.openems.common.jsonrpc.request.QueryHistoricTimeseriesExportXlxsRequest;
import io.openems.common.jsonrpc.response.EdgeRpcResponse;
import io.openems.common.jsonrpc.response.GetEdgeConfigResponse;
import io.openems.common.jsonrpc.response.QueryHistoricTimeseriesDataResponse;
import io.openems.common.jsonrpc.response.QueryHistoricTimeseriesEnergyPerPeriodResponse;
import io.openems.common.jsonrpc.response.QueryHistoricTimeseriesEnergyResponse;
import io.openems.common.jsonrpc.response.QueryHistoricTimeseriesExportXlsxResponse;
import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.timedata.Resolution;
import io.openems.common.timedata.XlsxExportDetailData.XlsxExportDataEntry.HistoricTimedataSaveType;
import io.openems.common.timedata.XlsxExportUtil;
import io.openems.common.types.ChannelAddress;
import io.openems.common.types.EdgeConfig;

public class EdgeRpcRequestHandler {

	private final CoreJsonRpcRequestHandlerImpl parent;

	protected EdgeRpcRequestHandler(CoreJsonRpcRequestHandlerImpl parent) {
		this.parent = parent;
	}

	/**
	 * Handles an {@link EdgeRpcRequest}.
	 *
	 * @param user           the {@link User}
	 * @param edgeRpcRequest the {@link EdgeRpcRequest}
	 * @param messageId      the JSON-RPC Message-ID
	 * @return the JSON-RPC Success Response Future
	 * @throws OpenemsNamedException on error
	 */
	protected CompletableFuture<EdgeRpcResponse> handleRequest(User user, UUID messageId, EdgeRpcRequest edgeRpcRequest)
			throws OpenemsNamedException {
		var edgeId = edgeRpcRequest.getEdgeId();
		var request = edgeRpcRequest.getPayload();

		final var role = this.parent.metadata.assertRoleIsAtLeast(user, edgeId, Role.GUEST, EdgeRpcRequest.METHOD);

		var resultFuture = switch (request.getMethod()) {
		case AppCenterRequest.METHOD -> AppCenterHandler.handleUserRequest(this.parent.appCenterMetadata, //
				t -> this.handleRequest(user, messageId, t), //
				AppCenterRequest.from(request), user, role, edgeId);

		case QueryHistoricTimeseriesDataRequest.METHOD ->
			this.handleQueryHistoricDataRequest(edgeId, user, QueryHistoricTimeseriesDataRequest.from(request));

		case QueryHistoricTimeseriesEnergyRequest.METHOD ->
			this.handleQueryHistoricEnergyRequest(edgeId, user, QueryHistoricTimeseriesEnergyRequest.from(request));

		case QueryHistoricTimeseriesEnergyPerPeriodRequest.METHOD -> this.handleQueryHistoricEnergyPerPeriodRequest(
				edgeId, user, QueryHistoricTimeseriesEnergyPerPeriodRequest.from(request));

		case QueryHistoricTimeseriesExportXlxsRequest.METHOD -> this.handleQueryHistoricTimeseriesExportXlxsRequest(
				edgeId, user, QueryHistoricTimeseriesExportXlxsRequest.from(request));

		case GetEdgeConfigRequest.METHOD ->
			this.handleGetEdgeConfigRequest(edgeId, user, role, GetEdgeConfigRequest.from(request));

		case ComponentJsonApiRequest.METHOD -> {
			final var componentRequest = ComponentJsonApiRequest.from(request);
			if (!"_host".equals(componentRequest.getComponentId())) {
				yield null;
			}
			switch (componentRequest.getPayload().getMethod()) {
			case "executeSystemCommand" -> {
				final var executeSystemCommandRequest = componentRequest.getPayload();
				final var p = executeSystemCommandRequest.getParams();
				this.parent.metadata.logGenericSystemLog(new LogSystemExecuteCommend(edgeId, user, //
						getAsString(p, "command"), //
						getAsOptionalBoolean(p, "sudo").orElse(null), //
						getAsOptionalString(p, "username").orElse(null), //
						getAsOptionalString(p, "password").orElse(null), //
						getAsOptionalBoolean(p, "runInBackground").orElse(null) //
				));
			}
			case "executeSystemUpdate" -> {
				this.parent.metadata.logGenericSystemLog(new LogUpdateSystem(edgeId, user));
			}
			case "executeSystemRestart" -> {
				final var executeSystemCommandRequest = componentRequest.getPayload();
				final var p = executeSystemCommandRequest.getParams();
				this.parent.metadata.logGenericSystemLog(new LogRestartSystem(edgeId, user, //
						getAsOptionalString(p, "type").orElse(null) //
				));
			}
			}
			yield null;
		}

		default -> null;
		};

		if (resultFuture == null) {
			// Request not handled delegate to edge
			resultFuture = this.parent.edgeManager.send(edgeId, user, role, request);
		}

		// Wrap reply in EdgeRpcResponse
		var result = new CompletableFuture<EdgeRpcResponse>();
		resultFuture.whenComplete((r, ex) -> {
			if (ex != null) {
				result.completeExceptionally(ex);
			} else if (r != null) {
				result.complete(new EdgeRpcResponse(edgeRpcRequest.getId(), r));
			} else {
				result.completeExceptionally(
						new OpenemsNamedException(OpenemsError.JSONRPC_UNHANDLED_METHOD, request.getMethod()));
			}
		});
		return result;
	}

	private record LogSystemExecuteCommend(//
			String edgeId, // non-null
			User user, // non-null
			String command, // non-null
			Boolean sudo, // null-able
			String username, // null-able
			String password, // null-able
			Boolean runInBackground // null-able
	) implements GenericSystemLog {

		@Override
		public String teaser() {
			return "Systemcommand: " + this.command;
		}

		@Override
		public Map<String, String> getValues() {
			return Map.of(//
					"Sudo", Boolean.toString(Optional.ofNullable(this.sudo()).orElse(false)), //
					"Command", this.command(), //
					"Username", this.username(), //
					"Password", this.password() == null || this.password().isEmpty() ? "[NOT_SET]" : "[SET]", //
					"Run in Background", Boolean.toString(Optional.ofNullable(this.runInBackground()).orElse(false)) //
			);
		}

	}

	private record LogUpdateSystem(//
			String edgeId, // non-null
			User user // non-null
	) implements GenericSystemLog {

		@Override
		public String teaser() {
			return "Systemupdate";
		}

		@Override
		public Map<String, String> getValues() {
			return emptyMap();
		}

	}

	private record LogRestartSystem(//
			String edgeId, // non-null
			User user, // non-null
			String type // null-able
	) implements GenericSystemLog {

		@Override
		public String teaser() {
			return "Systemrestart";
		}

		@Override
		public Map<String, String> getValues() {
			if (this.type == null) {
				return emptyMap();
			}
			return Map.of(//
					"type", this.type //
			);
		}

	}

	/**
	 * Handles a {@link QueryHistoricTimeseriesDataRequest}.
	 *
	 * @param edgeId  the Edge-ID
	 * @param user    the {@link User} - no specific level required
	 * @param request the {@link QueryHistoricTimeseriesDataRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private CompletableFuture<JsonrpcResponseSuccess> handleQueryHistoricDataRequest(String edgeId, User user,
			QueryHistoricTimeseriesDataRequest request) {
		return this.parent.submitQueryRequest("handleQueryHistoricDataRequest", () -> {
			final var historicData = this.parent.timedataManager.queryHistoricData(edgeId, request);
			return new QueryHistoricTimeseriesDataResponse(request.getId(), historicData);
		});
	}

	/**
	 * Handles a {@link QueryHistoricTimeseriesEnergyRequest}.
	 *
	 * @param edgeId  the Edge-ID
	 * @param user    the {@link User} - no specific level required
	 * @param request the {@link QueryHistoricTimeseriesEnergyRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private CompletableFuture<JsonrpcResponseSuccess> handleQueryHistoricEnergyRequest(String edgeId, User user,
			QueryHistoricTimeseriesEnergyRequest request) {
		return this.parent.submitQueryRequest("handleQueryHistoricEnergyRequest", () -> {
			var data = this.parent.timedataManager.queryHistoricEnergy(//
					edgeId, request.getFromDate(), request.getToDate(), request.getChannels());
			return new QueryHistoricTimeseriesEnergyResponse(request.getId(), data);
		});
	}

	/**
	 * Handles a {@link QueryHistoricTimeseriesEnergyPerPeriodRequest}.
	 *
	 * @param edgeId  the Edge-ID
	 * @param user    the {@link User} - no specific level required
	 * @param request the {@link QueryHistoricTimeseriesEnergyPerPeriodRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private CompletableFuture<JsonrpcResponseSuccess> handleQueryHistoricEnergyPerPeriodRequest(String edgeId,
			User user, QueryHistoricTimeseriesEnergyPerPeriodRequest request) {
		return this.parent.submitQueryRequest("handleQueryHistoricEnergyPerPeriodRequest", () -> {
			var data = this.parent.timedataManager.queryHistoricEnergyPerPeriod(//
					edgeId, request.getFromDate(), request.getToDate(), request.getChannels(), request.getResolution());

			return new QueryHistoricTimeseriesEnergyPerPeriodResponse(request.getId(), data);
		});
	}

	/**
	 * Handles a {@link QueryHistoricTimeseriesExportXlxsRequest}.
	 *
	 * @param edgeId  the Edge-ID
	 * @param user    the {@link User}
	 * @param request the {@link QueryHistoricTimeseriesExportXlxsRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private CompletableFuture<JsonrpcResponseSuccess> handleQueryHistoricTimeseriesExportXlxsRequest(String edgeId,
			User user, QueryHistoricTimeseriesExportXlxsRequest request) {
		return this.parent.submitQueryRequest("handleQueryHistoricTimeseriesExportXlxsRequest", () -> {
			return this.handleQueryHistoricTimeseriesExportXlxsRequest(edgeId, request, user.getLanguage());
		});
	}

	private QueryHistoricTimeseriesExportXlsxResponse handleQueryHistoricTimeseriesExportXlxsRequest(String edgeId,
			QueryHistoricTimeseriesExportXlxsRequest request, Language language) throws OpenemsNamedException {
		final var powerChannels = new TreeSet<ChannelAddress>(QueryHistoricTimeseriesExportXlsxResponse.POWER_CHANNELS);
		final var energyChannels = new TreeSet<ChannelAddress>(
				QueryHistoricTimeseriesExportXlsxResponse.ENERGY_CHANNELS);

		final var edge = this.parent.metadata.edge().getEdgeConfig(edgeId);

		final var detailData = XlsxExportUtil.getDetailData(edge);
		final var channelsByType = detailData.getChannelsBySaveType();
		powerChannels.addAll(channelsByType.getOrDefault(HistoricTimedataSaveType.POWER, Collections.emptyList()));
		energyChannels.addAll(channelsByType.getOrDefault(HistoricTimedataSaveType.ENERGY, Collections.emptyList()));

		var powerData = this.parent.timedataManager.queryHistoricData(edgeId, request.getFromDate(),
				request.getToDate(), powerChannels, new Resolution(15, ChronoUnit.MINUTES));

		var energyData = this.parent.timedataManager.queryHistoricEnergy(edgeId, request.getFromDate(),
				request.getToDate(), energyChannels);
		if (powerData == null || energyData == null) {
			return null;
		}
		try {
			return new QueryHistoricTimeseriesExportXlsxResponse(request.getId(), edgeId, request.getFromDate(),
					request.getToDate(), powerData, energyData, language, detailData);

		} catch (IOException e) {
			throw new OpenemsException("QueryHistoricTimeseriesExportXlxsRequest failed: " + e.getMessage());
		}
	}

	/**
	 * Handles a {@link GetEdgeConfigRequest}.
	 *
	 * @param edgeId  the Edge-ID
	 * @param user    the {@link User} - no specific level required
	 * @param role    the {@link Role} of the user to this edge
	 * @param request the {@link GetEdgeConfigRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private CompletableFuture<JsonrpcResponseSuccess> handleGetEdgeConfigRequest(String edgeId, User user, Role role,
			GetEdgeConfigRequest request) throws OpenemsNamedException {
		var config = this.parent.metadata.edge().getEdgeConfig(edgeId);

		// Self-heal: if the cached config has no factories but the Edge is online, fetch
		// the live config directly from the Edge. This covers the case where the Backend
		// restarted and the Edge reconnected without re-firing onOpen (e.g. 1006/1008
		// close codes), so the config cache was never populated.
		if (config.getFactories().isEmpty()
				&& this.parent.metadata.getEdge(edgeId).map(Edge::isOnline).orElse(false)) {
			return this.parent.edgeManager.send(edgeId, user, role,
					new ComponentJsonApiRequest("_componentManager", request)) //
					.<JsonrpcResponseSuccess>thenApply(response -> {
						var liveConfig = EdgeConfig.fromJson(response.getResult().getAsJsonObject());
						this.parent.metadata.getEdge(edgeId).ifPresent(edge -> {
							EventBuilder.from(this.parent.metadata.getEventAdmin(), Edge.Events.ON_SET_CONFIG) //
									.addArg(Edge.Events.OnSetConfig.EDGE, edge) //
									.addArg(Edge.Events.OnSetConfig.CONFIG, liveConfig) //
									.send();
						});
						return new GetEdgeConfigResponse(request.getId(), liveConfig);
					}) //
					.exceptionally(e -> new GetEdgeConfigResponse(request.getId(), config));
		}

		return CompletableFuture.completedFuture(new GetEdgeConfigResponse(request.getId(), config));
	}

}
