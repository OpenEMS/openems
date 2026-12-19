package io.openems.backend.metadata.odoo.odoo;

import static io.openems.common.utils.JsonUtils.buildJsonObject;
import static java.util.Collections.emptyMap;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.io.ByteStreams;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.timroes.axmlrpc.XMLRPCClient;
import de.timroes.axmlrpc.XMLRPCException;
import de.timroes.axmlrpc.XMLRPCRuntimeException;
import de.timroes.axmlrpc.XMLRPCServerException;
import io.openems.backend.metadata.odoo.Field;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.exceptions.OpenemsRuntimeException;
import io.openems.common.types.DebugMode;
import io.openems.common.types.HttpStatus;
import io.openems.common.utils.JsonUtils;

public class OdooUtils {

	private static final Logger log = LoggerFactory.getLogger(OdooUtils.class);
	private static final String XMLRPC_PATH = "xmlrpc/2/object";

	private OdooUtils() {
	}

	/**
	 * Wrapper for the reply of a call to
	 * {@link OdooUtils#sendJsonrpcRequest(String, JsonObject)}.
	 */
	public static class SuccessResponseAndHeaders {
		public final JsonElement result;
		public final Map<String, List<String>> headers;

		public SuccessResponseAndHeaders(JsonElement result, Map<String, List<String>> headers) {
			this.result = result;
			this.headers = headers;
		}
	}

	/**
	 * Sends a JSON-RPC Request to an Odoo server - without Cookie header.
	 *
	 * @param url     the URL
	 * @param request the JSON-RPC Request as {@link JsonObject}
	 * @return the {@link JsonObject} response and HTTP connection headers on
	 *         success
	 * @throws OpenemsNamedException on error
	 */
	public static SuccessResponseAndHeaders sendJsonrpcRequest(String url, JsonObject request)
			throws OpenemsNamedException {
		return OdooUtils.sendJsonrpcRequest(url, "", request);
	}

	/**
	 * Sends a JSON-RPC Request to an Odoo server - without Cookie header.
	 *
	 * @param url     the URL
	 * @param cookie  the Cookie
	 * @param request the JSON-RPC Request as {@link JsonObject}
	 * @return the {@link JsonObject} response and HTTP connection headers on
	 *         success
	 * @throws OpenemsNamedException on error
	 */
	public static SuccessResponseAndHeaders sendJsonrpcRequest(String url, String cookie, JsonObject request)
			throws OpenemsNamedException {
		// TODO temporarly increased due to timeouts
		// should be decreased again to 5000 and requests migrated to http service
		return OdooUtils.sendJsonrpcRequest(url, cookie, request, 10000);
	}

	/**
	 * Sends a JSON-RPC Request to an Odoo server.
	 *
	 * @param url     the URL
	 * @param cookie  a Cookie string
	 * @param request the JSON-RPC Request as {@link JsonObject}
	 * @param timeout readtimeout in milliseconds
	 * @return the {@link JsonObject} response and HTTP connection headers on
	 *         success
	 * @throws OpenemsNamedException on error
	 */
	public static SuccessResponseAndHeaders sendJsonrpcRequest(String url, String cookie, JsonObject request,
			int timeout) throws OpenemsNamedException {
		final var requestDataForLogging = new OdooException.RequestData(url, JsonUtils.sanitize(request).toString());

		HttpURLConnection connection = null;
		try {
			// Open connection to Odoo
			connection = (HttpURLConnection) URI.create(url) //
					.toURL() //
					.openConnection(); //
			connection.setConnectTimeout(5000);// 5 secs
			connection.setReadTimeout(timeout);// 5 secs
			connection.setRequestProperty("Accept-Charset", "US-ASCII");
			connection.setRequestMethod("POST");
			connection.setDoOutput(true);
			connection.setRequestProperty("Content-Type", "application/json");
			if (!cookie.isEmpty()) {
				connection.setRequestProperty("Cookie", cookie);
			}

			// send JSON-RPC request
			try (var out = new OutputStreamWriter(connection.getOutputStream())) {
				out.write(request.toString());
				out.flush();
			}

			// read JSON-RPC response
			var responseText = readResponse(connection);
			if (responseText == null) {
				throw new OdooException.OdooResponseDecodeException(requestDataForLogging, connection.getResponseCode(),
						null, null);
			}

			JsonObject responseJson;
			try {
				responseJson = JsonUtils.parseToJsonObject(responseText);
			} catch (OpenemsNamedException e) {
				throw new OdooException.OdooResponseDecodeException(requestDataForLogging, connection.getResponseCode(),
						responseText, e);
			}

			// Handle Success or Error
			throwIfErrorResponse(responseJson, requestDataForLogging, connection.getResponseCode());

			if (responseJson.has("result")) {
				return new SuccessResponseAndHeaders(JsonUtils.getSubElement(responseJson, "result"),
						connection.getHeaderFields());
			} else {
				// JSON-RPC response by Odoo on /logout is {jsonrpc:2.0, id:null} - without
				// 'result' attribute
				return new SuccessResponseAndHeaders(responseJson, connection.getHeaderFields());
			}
		} catch (IOException e) {
			throw new OdooException.OdooNetworkException(requestDataForLogging, e);
		} finally {
			if (connection != null) {
				connection.disconnect();
			}
		}
	}

	/**
	 * Throws an exception if the response contains an error or if the HTTP status
	 * code is not successful.
	 *
	 * @param response           the JSON-RPC response as {@link JsonObject}
	 * @param requestData        the request data for logging
	 * @param responseStatusCode the HTTP status code of the response
	 * @throws OpenemsRuntimeException on errors that should be displayed to the
	 *                                 user
	 * @throws OdooException           if an error is found in the response
	 */
	public static void throwIfErrorResponse(JsonObject response, OdooException.RequestData requestData,
			int responseStatusCode) {
		try {
			if (response.has("error")) {
				var error = JsonUtils.getAsJsonObject(response, "error");
				// "code":200",
				var code = JsonUtils.getAsInt(error, "code");
				// "message":"Odoo Server Error",
				var message = JsonUtils.getAsString(error, "message");
				var data = JsonUtils.getAsJsonObject(error, "data");
				// "name":"odoo.exceptions.AccessDenied",
				var dataName = JsonUtils.getAsString(data, "name");
				// "debug":"Traceback (most recent call last):\n...",
				var dataDebug = JsonUtils.getAsString(data, "debug");
				// "message":"Access denied",
				var dataMessage = JsonUtils.getAsString(data, "message");
				// "arguments":["Access denied"],
				var dataArguments = JsonUtils.getAsJsonArray(data, "arguments");
				// "exception_type":"access_denied"
				var dataExceptionType = JsonUtils.getAsOptionalString(data, "exception_type");

				switch (dataName) {
				case "odoo.exceptions.AccessDenied":
					throw OpenemsError.COMMON_AUTHENTICATION_FAILED.runtimeException();

				case "odoo.http.SessionExpiredException":
					throw new OdooException.OdooSessionExpiredException(requestData);

				default:
					// for OpenemsExceptions from Odoo only throw OpenemsException with message for
					// more readability
					if (dataName.endsWith("OpenemsException")) {
						throw new OpenemsRuntimeException(dataMessage);
					}

					throw new OdooException.OdooResponseException(requestData, dataMessage, code, message, dataName,
							dataExceptionType.orElse("n/a"), dataArguments, dataDebug);
				}
			}
		} catch (OpenemsNamedException e) {
			throw new OdooException.OdooResponseDecodeException(requestData, responseStatusCode, response.toString(),
					e);
		}

		if (!HttpStatus.isStatusSuccessful(responseStatusCode)) {
			throw new OdooException.OdooStatusCodeException(requestData, responseStatusCode, response.toString());
		}
	}

	protected static SuccessResponseAndHeaders sendAdminJsonrpcRequest(Credentials credentials, String url,
			JsonObject request, int timeout) throws OpenemsNamedException {
		var session = OdooUtils.loginAdmin(credentials);
		return OdooUtils.sendJsonrpcRequest(credentials.url() + url, "session_id=" + session, request, timeout);
	}

	/**
	 * Sends a request with admin privileges.
	 *
	 * @param credentials the Odoo credentials
	 * @param url         to send the request
	 * @param request     to send
	 * @return SuccessResponseAndHeaders response
	 * @throws OpenemsNamedException on error
	 */
	protected static SuccessResponseAndHeaders sendAdminJsonrpcRequest(Credentials credentials, String url,
			JsonObject request) throws OpenemsNamedException {
		var session = OdooUtils.loginAdmin(credentials);
		return OdooUtils.sendJsonrpcRequest(credentials.url() + url, "session_id=" + session, request);
	}

	/**
	 * Sends a request with admin privileges in async.
	 *
	 * @param credentials the Odoo credentials
	 * @param url         to send the request
	 * @param request     to send
	 * @return SuccessResponseAndHeaders response as Future
	 */
	protected static CompletableFuture<SuccessResponseAndHeaders> sendAdminJsonrpcRequestAsync(Credentials credentials,
			String url, JsonObject request) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return sendAdminJsonrpcRequest(credentials, url, request);
			} catch (OpenemsNamedException e) {
				throw new CompletionException(e);
			}
		});
	}

	protected static String loginAdmin(Credentials credentials) throws OpenemsNamedException {
		return OdooUtils.login(credentials, credentials.login(), credentials.password());
	}

	/**
	 * Authenticates a user using Login and Password.
	 *
	 * @param credentials used to get Odoo url
	 * @param login       the login (normally username)
	 * @param password    the Password
	 * @return the session_id
	 * @throws OpenemsNamedException on login error
	 */
	public static String login(Credentials credentials, String login, String password) throws OpenemsNamedException {
		if (login.isBlank() || password.isBlank()) {
			// Do not even send request if username or password are blank
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception();
		}
		var request = buildJsonObject() //
				.addProperty("jsonrpc", "2.0") //
				.addProperty("method", "call") //
				.add("params", buildJsonObject() //
						.addProperty("db", credentials.database()) //
						.addProperty("login", login.toLowerCase()) //
						.addProperty("password", password) //
						.build()) //
				.build();
		var response = OdooUtils.sendJsonrpcRequest(credentials.url() + "/web/session/authenticate", request);
		var sessionIdOpt = getFieldFromSetCookieHeader(response.headers, "session_id");
		if (!sessionIdOpt.isPresent()) {
			throw OpenemsError.COMMON_AUTHENTICATION_FAILED.exception();
		}
		return sessionIdOpt.get();
	}

	private static Object executeKw(Credentials creds, String model, String action, Object[] arg) {
		return executeKw(creds, model, action, arg, null);
	}

	private static Object executeKw(Credentials creds, String model, String action, Object[] arg, Map<String, ?> kw) {
		try {
			var params = new Object[] { creds.database(), creds.uid(), creds.password(), model, action, arg, kw };
			var uri = URI.create(String.format("%s/%s", creds.url(), XMLRPC_PATH));

			var client = new XMLRPCClient(uri.toURL(), XMLRPCClient.FLAGS_NIL);
			client.setTimeout(60 /* seconds */);

			return client.call("execute_kw", params);
		} catch (XMLRPCServerException ex) {
			final var request = getRpcRequestData(model, action, arg, kw, XMLRPC_PATH, creds.debugMode());
			throw new OdooException.OdooRpcRemoteProcessingException(request, ex.getErrorNr(), ex.getMessage(), ex);
		} catch (XMLRPCException | XMLRPCRuntimeException ex) {
			final var request = getRpcRequestData(model, action, arg, kw, XMLRPC_PATH, creds.debugMode());
			throw new OdooException.OdooRpcProcessingException(request, ex);
		} catch (Exception e) {
			final var request = getRpcRequestData(model, action, arg, kw, XMLRPC_PATH, creds.debugMode());
			throw new OdooException("Failed to prepare odoo RPC request", request, e);
		}
	}

	private static OdooException.RequestData getRpcRequestData(String model, String action, Object[] arg,
			Map<String, ?> kw, String url, DebugMode debugMode) {
		var gson = new GsonBuilder().serializeNulls().create();
		var requestBodyBuilder = buildJsonObject() //
				.addProperty("model", model) //
				.addProperty("action", action);

		if (debugMode.isAtLeast(DebugMode.DETAILED)) {
			requestBodyBuilder //
					.add("arg", gson.toJsonTree(arg)) //
					.add("kw", gson.toJsonTree(kw));
		}

		return new OdooException.RequestData(url, JsonUtils.sanitize(requestBodyBuilder.build()).toString());
	}

	protected static String[] getAsStringArray(Field... fields) {
		return Arrays.stream(fields) //
				.map(Field::id) //
				.toArray(String[]::new);
	}

	protected static Object[] getAsObjectArray(Domain... domains) {
		return Arrays.stream(domains) //
				.map(filter -> new Object[] { filter.field, filter.operator, filter.value }) //
				.toArray(Object[]::new);
	}

	/**
	 * Executes a search on Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param params      the params, e.g ("limit","1")
	 * @param domains     Odoo domain filters
	 * @return Odoo object ids
	 * @throws OdooException if an odoo error occurs
	 */
	protected static Integer[] search(Credentials credentials, String model, Map<String, ?> params, Domain... domains) {
		// Add domain filter
		var domain = getAsObjectArray(domains);
		Object[] paramsDomain = { domain };
		// Execute XML request
		var resultObjs = (Object[]) OdooUtils.executeKw(credentials, model, "search", paramsDomain, params);
		return Arrays.copyOf(resultObjs, resultObjs.length, Integer[].class);
	}

	/**
	 * Executes a search on Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param domains     Odoo domain filters
	 * @return Odoo object ids
	 * @throws OdooException if an odoo error occurs
	 */
	protected static Integer[] search(Credentials credentials, String model, Domain... domains) {
		return OdooUtils.search(credentials, model, emptyMap(), domains);
	}

	/**
	 * Reads a record from Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param id          id of model to read
	 * @param fields      fields that should be read
	 * @return the record as a Map
	 * @throws OpenemsException if an catched error, in this method only
	 *                          COMMON_ENTITY_NOT_FOUND, occurs.
	 * @throws OdooException    if an odoo error occurs
	 */
	@SuppressWarnings("unchecked")
	protected static Map<String, Object> readOne(Credentials credentials, String model, int id, Field... fields)
			throws OpenemsNamedException {
		// Create request params
		// Add ids
		var paramsIds = new Object[] { id };
		// Add fields
		var fieldStrings = getAsStringArray(fields);
		var paramsFields = Map.of("fields", fieldStrings);
		// Execute XML request
		var resultObjs = (Object[]) OdooUtils.executeKw(credentials, model, "read", paramsIds, paramsFields);
		// Parse results
		if (resultObjs.length == 0) {
			throw OpenemsError.COMMON_ENTITY_NOT_FOUND.exception(model, id);
		}

		return (Map<String, Object>) resultObjs[0];
	}

	/**
	 * Reads multiple records from Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param ids         ids of model to read
	 * @param fields      fields that should be read
	 * @return the records as a Map array
	 * @throws OdooException if an odoo error occurs
	 */
	@SuppressWarnings("unchecked")
	protected static Map<String, Object>[] readMany(Credentials credentials, String model, Integer[] ids,
			Field... fields) {
		var fieldStrings = getAsStringArray(fields);
		// Execute XML request
		var result = (Object[]) OdooUtils.executeKw(credentials, model, "read", new Object[] { ids, fieldStrings });
		return Arrays.copyOf(result, result.length, Map[].class);
	}

	/**
	 * Search-Reads multiple records from Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param fields      fields that should be read
	 * @param domains     filter domains
	 * @return the records as a Map array
	 * @throws OpenemsException on error
	 */
	protected static Map<String, Object>[] searchRead(Credentials credentials, String model, Field[] fields,
			Domain... domains) throws OpenemsException {
		return OdooUtils.searchRead(credentials, model, fields, emptyMap(), domains);
	}

	/**
	 * Search-Reads multiple records from Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       Odoo model to query (e.g. 'res.partner')
	 * @param fields      fields that should be read
	 * @param params      the odoo query params
	 * @param domains     filter domains
	 * @return the records as a Map array
	 * @throws OdooException if an odoo error occurs
	 */
	@SuppressWarnings("unchecked")
	protected static Map<String, Object>[] searchRead(Credentials credentials, String model, Field[] fields,
			Map<String, ?> params, Domain... domains) {
		// Add domain filter
		var domain = getAsObjectArray(domains);
		var paramsDomain = new Object[] { domain };
		// Add fields
		var fieldStrings = getAsStringArray(fields);
		final var paramsFields = new HashMap<String, Object>();
		paramsFields.put("fields", fieldStrings);
		paramsFields.putAll(params);
		// Execute XML request
		var result = (Object[]) OdooUtils.executeKw(credentials, model, "search_read", paramsDomain, paramsFields);
		return Arrays.copyOf(result, result.length, Map[].class);
	}

	/**
	 * Executes a get object reference from Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param module      the Odoo module
	 * @param name        the external identifier
	 * @return internal id of external identifier
	 * @throws OpenemsException on error
	 * @throws OdooException    if an odoo error occurs
	 */
	protected static int getObjectReference(Credentials credentials, String module, String name)
			throws OpenemsException {
		// Execute XML request
		var resultObj = (Object[]) executeKw(credentials, "ir.model.data", "check_object_reference",
				new Object[] { module, name });
		if (resultObj == null) {
			throw new OpenemsException("No matching entry found for module [" + module + "] and name [" + name + "]");
		}
		return (int) resultObj[1];
	}

	protected static Integer[] getObjectReferences(Credentials credentials, String module, List<String> name)
			throws OpenemsException {
		final var ids = new ArrayList<Integer>();
		for (var s : name) {
			ids.add(getObjectReference(credentials, module, s));
		}
		return ids.toArray(Integer[]::new);
	}

	/**
	 * Create a record in Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       the Oddo model
	 * @param fieldValues fields and values that should be written
	 * @return Odoo id of created record
	 * @throws OpenemsException on error
	 */
	protected static int create(Credentials credentials, String model, FieldValue<?>... fieldValues)
			throws OpenemsException {
		Map<String, Object> paramsFieldValues = new HashMap<>();
		for (FieldValue<?> fieldValue : fieldValues) {
			paramsFieldValues.put(fieldValue.getField().id(), fieldValue.getValue());
		}

		return OdooUtils.create(credentials, model, paramsFieldValues);
	}

	/**
	 * Create a record in Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       the Oddo model
	 * @param fieldValues fields and values that should be written
	 * @return Odoo id of created record
	 * @throws OpenemsException on error
	 */
	protected static int create(Credentials credentials, String model, Map<String, Object> fieldValues)
			throws OpenemsException {
		var resultObj = executeKw(credentials, model, "create", new Object[] { fieldValues });
		if (resultObj == null) {
			throw new OpenemsException("Not created.");
		}
		return OdooUtils.getAsOptional(resultObj, Integer.class).orElse(null);
	}

	/**
	 * Update a record in Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       the Odoo model
	 * @param ids         ids of model to update
	 * @param fieldValues fields and values that should be written
	 * @throws OpenemsException on error
	 */
	public static void write(Credentials credentials, String model, Integer[] ids, FieldValue<?>... fieldValues)
			throws OpenemsException {
		// Add fieldValues
		var paramsFieldValues = new HashMap<String, Object>();
		for (FieldValue<?> fieldValue : fieldValues) {
			paramsFieldValues.put(fieldValue.getField().id(), fieldValue.getValue());
		}
		OdooUtils.write(credentials, model, ids, paramsFieldValues);
	}

	/**
	 * Update a record in Odoo.
	 *
	 * @param credentials the Odoo credentials
	 * @param model       the Odoo model
	 * @param ids         ids of model to update
	 * @param fieldValues fields and values that should be written
	 * @throws OpenemsException on error
	 * @throws OdooException    if an odoo error occurs
	 */
	protected static void write(Credentials credentials, String model, Integer[] ids, Map<String, Object> fieldValues)
			throws OpenemsException {
		// Execute XML request
		var resultObj = (Boolean) OdooUtils.executeKw(credentials, model, "write", new Object[] { ids, fieldValues });
		if (!resultObj) {
			throw new OpenemsException("Odoo write returned False.");
		}
	}

	/**
	 * Return the Object type-safe as a {@link Optional} of type T; or otherwise as
	 * an empty {@link Optional}.
	 *
	 * @param <T>    expected type
	 * @param object the value as object
	 * @param type   the expected type of object
	 * @return the value as {@link Optional} String
	 */
	protected static <T extends Object> Optional<T> getAsOptional(Object object, Class<T> type) {
		if (type.isInstance(object)) {
			return Optional.of(type.cast(object));
		}
		return Optional.empty();
	}

	/**
	 * Return the odoo reference id as a {@link Integer}, otherwise empty
	 * {@link Optional}.
	 *
	 * @param object the odoo reference to extract
	 * @return the odoo reference id or empty {@link Optional}
	 */
	protected static Optional<Integer> getOdooReferenceId(Object object) {
		if (object instanceof Object[] odooReference //
				&& odooReference.length > 0 //
				&& odooReference[0] instanceof Integer i) {
			return Optional.of(i);
		}

		return Optional.empty();
	}

	/**
	 * Returns a Odoo report as a byte array. Search for the given template id in
	 * combination with the concrete report id.
	 *
	 * @param credentials the Odoo credentialss
	 * @param report      the Odoo template id
	 * @param id          the Odoo report id
	 * @return the Odoo report as a byte array
	 * @throws OpenemsNamedException on error
	 * @throws OdooException         if an odoo error occurs
	 */
	protected static byte[] getOdooReport(Credentials credentials, String report, int id) throws OpenemsNamedException {
		var session = OdooUtils.loginAdmin(credentials);
		final var path = "/report/pdf/" + report + "/" + id;

		HttpURLConnection connection = null;
		try {
			connection = (HttpURLConnection) URI.create(credentials.url() + path + "?session_id=" + session).toURL()
					.openConnection();
			connection.setConnectTimeout(5000);
			connection.setReadTimeout(5000);
			connection.setRequestMethod("GET");
			connection.setRequestProperty("Cookie", "session_id=" + session);
			connection.setDoOutput(true);

			final var statusCode = connection.getResponseCode();
			if (!HttpStatus.isStatusSuccessful(statusCode)) {
				var responseText = readResponse(connection);
				final var request = new OdooException.RequestData(path, null);
				throw new OdooException.OdooStatusCodeException(request, statusCode, responseText);
			}

			return ByteStreams.toByteArray(connection.getInputStream());
		} catch (IOException ex) {
			final var request = new OdooException.RequestData(path, null);
			throw new OdooException.OdooNetworkException(request, ex);
		} finally {
			if (connection != null) {
				connection.disconnect();
			}
		}
	}

	private static String readResponse(HttpURLConnection connection) throws IOException {
		if (connection.getResponseCode() == HttpStatus.NO_CONTENT.code()) {
			return null;
		}

		if (HttpStatus.isStatusSuccessful(connection.getResponseCode())) {
			try (var reader = new InputStreamReader(connection.getInputStream())) {
				return reader.readAllAsString();
			}
		} else {
			final var errorStream = connection.getErrorStream();
			if (errorStream == null) {
				return null;
			}

			try (var reader = new InputStreamReader(errorStream)) {
				return reader.readAllAsString();
			}
		}
	}

	/**
	 * Odoo returns unset values as false. So this Method checks if the value is
	 * meant to be null.
	 *
	 * @param <T>          type to be expected
	 * @param entry        raw entry value
	 * @param expectedType class instance of expected type
	 * @return false if value is meant to be null.
	 */
	private static <T> boolean isUnset(Object entry, Class<T> expectedType) {
		var entryType = entry.getClass();
		if (entryType.isAssignableFrom(Boolean.class) && !expectedType.isAssignableFrom(Boolean.class)
				&& !Boolean.class.cast(entry)) {
			return true;
		}
		return false;
	}

	private static Object getRawValue(Field field, Map<String, ?> values) {
		if (field == null || values == null) {
			var warningMsg = new StringBuilder() //
					.append("[getAsOrElse] missing parameter (") //
					.append(field == null ? "field is null, " : "") //
					.append(values == null ? "values is null, " : "") //
					.toString();
			log.warn(warningMsg);
			return null;
		}

		if (!values.containsKey(field.id())) {
			return null;
		}

		return values.get(field.id());
	}

	/**
	 * Return Field value in values and cast it to type.
	 *
	 * @param <T>    expected type of value
	 * @param field  to search for
	 * @param values map with values to search in
	 * @param type   to cast into
	 * @return value found in map casted to type or null on error
	 */
	public static <T> T getAs(Field field, Map<String, ?> values, Class<T> type) {
		return getAsOrElse(field, values, type, null);
	}

	/**
	 * Return Field value in values and cast it to type.
	 *
	 * @param <T>       expected type of value
	 * @param field     to search for
	 * @param values    map with values to search in
	 * @param type      to cast into
	 * @param alternate value to return
	 * @return value found in map casted to type or alternate on error
	 */
	public static <T> T getAsOrElse(Field field, Map<String, ?> values, Class<T> type, T alternate) {
		var entry = getRawValue(field, values);

		if (entry == null || isUnset(entry, type)) {
			return alternate;
		}

		try {
			if (type.equals(ZonedDateTime.class)) {
				return type.cast(DateTime.stringToDateTime(entry.toString()));
			}
			return type.cast(entry);
		} catch (Throwable t) {
			log.warn(t.getMessage());
			return alternate;
		}
	}

	/**
	 * Return Field value in values and cast it to value of type 'enumType'.
	 *
	 * @param <T>       expected type of value
	 * @param field     to search for
	 * @param values    map with values to search in
	 * @param enumType  to cast into
	 * @param alternate value to return
	 * @return value found in map casted to type or alternate on error
	 */
	public static <T extends Enum<T>> T getAsEnum(Field field, Map<String, ?> values, Class<T> enumType, T alternate) {
		var entry = getRawValue(field, values);

		if (entry == null || isUnset(entry, enumType)) {
			return alternate;
		}

		try {
			return Enum.valueOf(enumType, entry.toString().toUpperCase());
		} catch (Throwable t) {
			log.warn(t.getMessage());
			return alternate;
		}
	}

	/**
	 * Get field from the 'Set-Cookie' field in HTTP headers.
	 *
	 * <p>
	 * Per <a href=
	 * "https://www.w3.org/Protocols/rfc2616/rfc2616-sec4.html#sec4.2">specification</a>
	 * all variants of 'cookie' are accepted.
	 *
	 * @param headers   the HTTP headers
	 * @param fieldname the field name
	 * @return value as optional
	 */
	public static Optional<String> getFieldFromSetCookieHeader(Map<String, List<String>> headers, String fieldname) {
		for (Entry<String, List<String>> header : headers.entrySet()) {
			var key = header.getKey();
			if (key != null && key.equalsIgnoreCase("Set-Cookie")) {
				for (String cookie : header.getValue()) {
					for (String cookieVariable : cookie.split("; ")) {
						var keyValue = cookieVariable.split("=");
						if (keyValue.length == 2) {
							if (keyValue[0].equals(fieldname)) {
								return Optional.ofNullable(keyValue[1]);
							}
						}
					}
				}
			}
		}
		return Optional.empty();
	}

	public static class DateTime {

		public static final ZoneId SERVER_TIMEZONE = ZoneId.of("UTC");
		public static final String SERVER_DATETIME_FORMAT = "yyyy-MM-dd HH:mm:ss";
		public static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern(SERVER_DATETIME_FORMAT)
				.withZone(SERVER_TIMEZONE);

		/**
		 * Convert {@link String} in {@link OdooUtils.DEFAULT_SERVER_DATETIME_FORMAT}
		 * and UTC into {@link ZonedDateTime}.
		 *
		 * @param dateTimeString string in
		 *                       {@link OdooUtils.DEFAULT_SERVER_DATETIME_FORMAT} format
		 * @return ZonedDateTime representation, or null on error.
		 */
		public static ZonedDateTime stringToDateTime(String dateTimeString) {
			if (dateTimeString == null) {
				return null;
			}
			try {
				// Cut to format length
				var formatLength = SERVER_DATETIME_FORMAT.length();
				dateTimeString = dateTimeString.substring(0,
						formatLength > dateTimeString.length() ? dateTimeString.length() : formatLength);

				return ZonedDateTime.parse(dateTimeString, DATETIME_FORMATTER);
			} catch (DateTimeParseException e) {
				log.warn("OdooUtils.DateTime: '{}' is not of format {}", dateTimeString, SERVER_DATETIME_FORMAT);
				return null;
			}
		}

		/**
		 * Convert {@link ZonedDateTime} into {@link String} in
		 * {@link OdooUtils.DEFAULT_SERVER_DATETIME_FORMAT} and UTC.
		 *
		 * @param dateTime to parse
		 * @return String in {@link OdooUtils.DEFAULT_SERVER_DATETIME_FORMAT}
		 */
		public static String dateTimeToString(ZonedDateTime dateTime) {
			if (dateTime == null) {
				return null;
			}
			return dateTime.format(DATETIME_FORMATTER);
		}
	}
}
