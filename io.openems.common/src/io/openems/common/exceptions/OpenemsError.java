package io.openems.common.exceptions;

import java.io.Serial;
import java.util.Arrays;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.base.CharMatcher;

import io.openems.common.session.Language;
import io.openems.common.utils.TextProvider;

/**
 * Holds named OpenEMS Errors.
 */
public enum OpenemsError {
	/*
	 * Generic error.
	 */
	GENERIC(1, "%s"), //
	INTERNAL_SERVER_ERROR(2, "An internal server error occurred"), //
	/*
	 * Common errors. 1000-1999
	 */
	COMMON_NO_VALID_CHANNEL_ADDRESS(1000, "This [%s] is not a valid channel address"), //
	COMMON_USER_NOT_AUTHENTICATED(1001, "User is not authenticated. [%s]"), //
	COMMON_ROLE_ACCESS_DENIED(1002, "Access to this resource [%s] is denied for User with Role [%s]"), //
	COMMON_AUTHENTICATION_FAILED(1003, "Authentication failed"), //
	COMMON_USER_UNDEFINED(1004, "User [%s] is not defined"), //
	COMMON_ROLE_UNDEFINED(1005, "Access to this resource [%s] is denied. Role for User [%s] is not defined"), //
	COMMON_SERVICE_NOT_AVAILABLE(1006, "This service is currently not available. Please try again later"), //
	COMMON_ENTITY_NOT_FOUND(1007, "Entity [%s] with ID [%s] not found"), //
	/*
	 * Edge errors. 2000-2999
	 */
	EDGE_NO_COMPONENT_WITH_ID(2000, "Unable to find OpenEMS Component with ID [%s]"), //
	EDGE_MULTIPLE_COMPONENTS_WITH_ID(2001, "Found more than one OpenEMS Component with ID [%s]"), //
	EDGE_UNABLE_TO_APPLY_CONFIG(2002, "Unable to apply configuration to Component [%s]: [%s]"), //
	EDGE_UNABLE_TO_CREATE_CONFIG(2003, "Unable to create configuration for Factory [%s]: [%s]"), //
	EDGE_UNABLE_TO_DELETE_CONFIG(2004, "Unable to delete configuration for Component [%s]: [%s]"), //
	EDGE_CHANNEL_NO_OPTION(2005, "Channel has no Option [%s]. Existing options: %s"), //
	EDGE_APP_INSTANCE_NOT_FOUND(2006, "Unable to find App instance with ID [%s]"), //
	/*
	 * Edge Validation errors. 2100-2199
	 */
	EDGE_APP_VALIDATION_APPS_NOT_INSTALLED(2100), //
	EDGE_APP_VALIDATION_CHECK_CARDINALITY_SINGLE(2101), //
	EDGE_APP_VALIDATION_CHECK_CARDINALITY_SINGLE_IN_CATEGORY(2102), //
	EDGE_APP_VALIDATION_CHECK_HOME(2103), //
	EDGE_APP_VALIDATION_CHECK_HOME_INVERTED(2104), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL50GEN3(2105), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL50GEN3_INVERTED(2106), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL92(2107), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL92_INVERTED(2108), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL92_MASTER(2109), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL92_MASTER_INVERTED(2110), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL100(2111), //
	EDGE_APP_VALIDATION_CHECK_COMMERCIAL100_INVERTED(2112), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL_L(2113), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL_L_INVERTED(2114), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL_XL(2115), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL_XL_INVERTED(2116), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL(2117), //
	EDGE_APP_VALIDATION_CHECK_INDUSTRIAL_INVERTED(2118), //
	EDGE_APP_VALIDATION_CHECK_HOST_NOT_REACHABLE(2119), //
	EDGE_APP_VALIDATION_CHECK_HOST_WRONG_IP(2120), //
	EDGE_APP_VALIDATION_CHECK_NO_COMPONENT_INSTALLED_OF_FACTORY_ID(2121), //
	EDGE_APP_VALIDATION_CHECK_OR(2122), //
	EDGE_APP_VALIDATION_CHECK_3RD_PARTY_ACCESS_ACCEPTED(2123), //
	EDGE_APP_VALIDATION_CHECK_COORDINATES_SET(2124), //
	EDGE_APP_VALIDATION_CHECK_EVSE_NOT_INSTALLED(2125), //
	EDGE_APP_VALIDATION_CHECK_EVSE_NOT_INSTALLED_INVERTED(2126), //
	EDGE_APP_VALIDATION_CHECK_EVCS_NOT_INSTALLED(2127), //
	EDGE_APP_VALIDATION_CHECK_EVCS_NOT_INSTALLED_INVERTED(2128), //
	EDGE_APP_VALIDATION_CHECK_COUNTRY(2129), //
	EDGE_APP_VALIDATION_CHECK_RELAY_COUNT(2132), //
	EDGE_APP_VALIDATION_CHECK_RELAY_COUNT_ADDITIONAL_RELAY(2133), //

	/*
	 * Backend errors. 3000-3999
	 */
	BACKEND_EDGE_NOT_CONNECTED(3000, "Edge [%s] is not connected"), //
	BACKEND_UI_TOKEN_MISSING(3001, "Token for UI connection is missing"), //
	BACKEND_NO_UI_WITH_TOKEN(3002, "No open connection with Token [%s]"), //
	BACKEND_ODOO_ERROR(3003, "An error occurred while communicating with Odoo"), //
	BACKEND_AUTH_SERVICE_ERROR(3004, "An error occurred while authenticating with Auth Service"), //
	BACKEND_RABOT_NO_PENDING_LINK_FLOW(3005, "No pending rabot customer link flow for edge [%s]"), //
	BACKEND_RABOT_CUSTOMER_ALREADY_BOUND(3006, "Rabot customer [%s] is already bound to another edge"), //
	BACKEND_RABOT_LINK_FLOW_NOT_VERIFIED(3007, "Rabot customer link flow of edge [%s] is not verified"), //

	/*
	 * LUOX errors. 3100-3199
	 */
	LUOX_TOKEN_VALIDATION_FAILED(3100, "LUOX token validation failed"), //

	/*
	 * JSON-RPC Request/Response/Notification. 4000-4999
	 */
	JSONRPC_ID_NOT_UNIQUE(4000, "A Request with this ID [%s] had already been existing"), //
	JSONRPC_UNHANDLED_METHOD(4001, "Unhandled JSON-RPC method [%s]"), //
	JSONRPC_INVALID_MESSAGE(4002, "JSON-RPC Message is not a valid Request, Result or Notification: %s"), //
	JSONRPC_RESPONSE_WITHOUT_REQUEST(4003, "Got Response without Request: %s"), //
	JSONRPC_SEND_FAILED(4004, "Send failed"), //
	JSONRPC_TOO_MANY_REQUESTS(4005, "Too Many Requests! Request discarded by Rate-Limiter."), //

	/*
	 * JSON Errors. 5000-5999
	 */
	JSON_HAS_NO_MEMBER(5000, "JSON [%s] is not a member of [%s]"), //
	JSON_NO_INTEGER(5019, "JSON [%s] is not an Integer"), //
	JSON_NO_INTEGER_MEMBER(5001, "JSON [%s:%s] is not an Integer"), //
	JSON_NO_OBJECT(5002, "JSON [%s] is not a JSON-Object"), //
	JSON_NO_OBJECT_MEMBER(5003, "JSON [%s] ist not a member of JSON-Object [%s]"), //
	JSON_NO_PRIMITIVE(5004, "JSON [%s] is not a JSON-Primitive"), //
	JSON_NO_PRIMITIVE_MEMBER(5005, "JSON [%s] is not a JSON-Primitive member of JSON-Object [%s]"), //
	JSON_NO_ARRAY(5006, "JSON [%s] is not JSON-Array"), //
	JSON_NO_ARRAY_MEMBER(5007, "JSON [%s:%s] is not JSON-Array"), //
	JSON_NO_DATE_MEMBER(5008, "JONS [%s:%s] is not a Date. Error: %s"), //
	JSON_NO_STRING(5009, "JSON [%s] is not a String"), //
	JSON_NO_STRING_MEMBER(5010, "JSON [%s:%s] is not a String member"), //
	JSON_NO_BOOLEAN(5011, "JSON [%s] is not a Boolean"), //
	JSON_NO_BOOLEAN_MEMBER(5012, "JSON [%s:%s] is not a Boolean member"), //
	JSON_NO_NUMBER(5013, "JSON [%s] is not a Number"), //
	JSON_NO_NUMBER_MEMBER(5014, "JSON [%s:%s] is not a Number member"), //
	JSON_PARSE_ELEMENT_FAILED(5015, "JSON failed to parse [%s]. %s: %s"), //
	JSON_PARSE_FAILED(5016, "JSON failed to parse [%s]: %s"), //
	JSON_NO_ENUM_MEMBER(5018, "JSON [%s:%s] is not an Enum member"), //
	JSON_NO_INET4ADDRESS(5020, "JSON [%s] is not an IPv4 address"), //
	JSON_NO_ENUM(5021, "JSON [%s] is not an Enum"), //
	JSON_NO_FLOAT(5022, "JSON [%s] is not a Float"), //
	JSON_NO_FLOAT_MEMBER(5030, "JSON [%s:%s] is not a Float member"), //
	JSON_NO_SHORT(5023, "JSON [%s] is not a Short"), //
	JSON_NO_SHORT_MEMBER(5024, "JSON [%s:%s] is not a Short member"), //
	JSON_NO_LONG(5025, "JSON [%s] is not a Short"), //
	JSON_NO_LONG_MEMBER(5026, "JSON [%s:%s] is not a Short member"), //
	JSON_NO_DOUBLE(5027, "JSON [%s] is not a Short"), //
	JSON_NO_DOUBLE_MEMBER(5028, "JSON [%s:%s] is not a Short member"), //
	JSON_NO_STRING_ARRAY(5029, "JSON [%s] is not a String Array"), //
	JSON_NO_INET4ADDRESS_MEMBER(5031, "JSON [%s:%s] is not a IPv4 address member"), //
	JSON_NO_UUID(5032, "JSON [%s] is not a UUID"), //
	JSON_NO_UUID_MEMBER(5033, "JSON [%s:%s] is not a UUID member"), //
	/*
	 * XML Errors. 6000-6999
	 */
	XML_HAS_NO_MEMBER(6000, "XML [%s] has no member [%s]"), //
	XML_NO_ELEMENT_MEMBER(6001, "XML [%s:%s] is not a element"),
	XML_NO_STRING_MEMBER(6010, "XML [%s:%s] is not a String member"), //
	XML_NO_INT(6020, "XML [%s] (Value '%s') is not a Int"), //
	XML_NO_DOUBLE(6021, "XML [%s] (Value '%s') is not a Double"), //
	;

	/**
	 * Gets an OpenEMS-Error from its code.
	 *
	 * @param code the error code
	 * @return the OpenEMS-Error
	 * @throws OpenemsException if no standard exception with this error code
	 *                          exists.
	 */
	public static OpenemsError fromCode(int code) throws OpenemsException {
		var error = OpenemsError.ALL_ERRORS.get(code);
		if (error == null) {
			throw new OpenemsException("OpenEMS-Error with code [" + code + "] does not exist");
		}
		return error;
	}

	private static final Logger log = LoggerFactory.getLogger(OpenemsError.class);

	private static final TreeMap<Integer, OpenemsError> ALL_ERRORS = new TreeMap<>();

	private final int code;
	private final String message;
	private final int noOfParams;
	private final String translationKey;

	private OpenemsError(int code, String message) {
		this.code = code;
		this.message = message;
		this.noOfParams = CharMatcher.is('%').countIn(message);
		this.translationKey = null;
	}

	private OpenemsError(int code) {
		this.code = code;
		this.message = null;
		this.translationKey = this.getTranslationKeyFromName();
		final var defaultMessage = TextProvider.byTranslation(OpenemsError.class, this.translationKey)
				.getText(Language.DEFAULT);
		this.noOfParams = CharMatcher.is('{').countIn(defaultMessage);
	}

	public int getCode() {
		return this.code;
	}

	public String getRawMessage() {
		return this.message;
	}

	/**
	 * Gets the formatted Error message. Use this method only if the error message
	 * is set for this error.
	 *
	 * @param params the error parameters
	 * @return the error message as String
	 */
	public String getMessage(Object... params) {
		this.checkNumberOfParams(params);
		if (this.message != null) {
			return String.format(this.message, params);
		}
		if (this.translationKey != null) {
			return getTranslation(Language.DEFAULT, this.translationKey, params);
		}
		return "";
	}

	/**
	 * Gets the formatted, translated Error message. Use this method only if the
	 * translation key is set for this error.
	 *
	 * @param lang   the {@link Language}
	 * @param params the error parameters
	 * @return the error message as String
	 */
	public String getMessage(Language lang, Object... params) {
		this.checkNumberOfParams(params);
		if (this.translationKey != null) {
			return getTranslation(lang, this.translationKey, params);
		}
		if (this.message != null) {
			return String.format(this.message, params);
		}
		return "";
	}

	/*
	 * Fill ALL_ERRORS map and check for duplicate Error codes.
	 */
	static {
		for (OpenemsError error : OpenemsError.values()) {
			var duplicate = OpenemsError.ALL_ERRORS.putIfAbsent(error.code, error);
			if (duplicate != null) {
				OpenemsError.log.warn("Duplicate OpenEMS-Error with code [{}]", error.code);
			}
		}
	}

	/**
	 * Creates a OpenEMS Named Exception from this Error.
	 * 
	 * <p>
	 * Use like: `throw OpenemsError.GENERIC.exception(...)`
	 *
	 * @param params the params for the Error message
	 * @return OpenemsNamedException
	 */
	public OpenemsNamedException exception(Object... params) {
		return new OpenemsNamedException(this, params);
	}

	/**
	 * Creates a OpenEMS Named Exception from this Error.
	 *
	 * <p>
	 * Use like: `throw OpenemsError.GENERIC.exception(...)`
	 *
	 * @param language the {@link Language}
	 * @param params   the params for the Error message
	 * @return OpenemsNamedException
	 */
	public OpenemsNamedException exception(Language language, Object... params) {
		return new OpenemsNamedException(this, language, params);
	}

	/**
	 * Creates a OpenEMS Named Runtime Exception from this Error.
	 *
	 * <p>
	 * Use like: `throw OpenemsError.GENERIC.runtimeException(...)`
	 *
	 * @param params the params for the Error message
	 * @return OpenemsNamedRuntimeException
	 */
	public OpenemsNamedRuntimeException runtimeException(Object... params) {
		return new OpenemsNamedRuntimeException(this, params);
	}

	public static class OpenemsNamedException extends Exception {

		private static final long serialVersionUID = 1L;

		private final OpenemsError error;
		private final Object[] params;

		public OpenemsNamedException(OpenemsError error, Object... params) {
			super(error.getMessage(params));
			this.error = error;
			this.params = params;
		}

		public OpenemsNamedException(OpenemsError error, Language language, Object... params) {
			super(error.getMessage(language, params));
			this.error = error;
			this.params = params;
		}

		public OpenemsError getError() {
			return this.error;
		}

		public int getCode() {
			return this.error.getCode();
		}

		public Object[] getParams() {
			return this.params;
		}
	}

	public static class OpenemsNamedRuntimeException extends OpenemsRuntimeException {

		@Serial
		private static final long serialVersionUID = 1L;

		private final OpenemsError error;
		private final Object[] params;

		public OpenemsNamedRuntimeException(OpenemsError error, Object... params) {
			super(error.getMessage(params));
			this.error = error;
			this.params = params;
		}

		public OpenemsError getError() {
			return this.error;
		}

		public int getCode() {
			return this.error.getCode();
		}

		public Object[] getParams() {
			return this.params;
		}
	}

	private static String getTranslation(Language language, String key, Object... params) {
		final var availableLanguage = switch (language) {
		case null -> Language.DEFAULT;
		// Translations are not available -> fall back to ENGLISH
		case CS, ES, FR, NL, JA, LT, SV -> Language.EN;
		case DE, EN -> language;
		};

		var textProvider = TextProvider //
				.byTranslation(OpenemsError.class, key) //
				.formatWithArguments(params);

		return textProvider.getText(availableLanguage);
	}

	private void checkNumberOfParams(Object... params) {
		if (params.length != this.noOfParams) {
			OpenemsError.log.warn("OpenEMS-Error [{}] expects [{}] params, got [{}]", this.name(), this.noOfParams,
					params.length);
		}
	}

	private String getTranslationKeyFromName() {
		final var name = this.name();
		final var parts = name//
				.replace("_", ".") //
				.toLowerCase() //
				.split("\\.");

		return Arrays.stream(parts)
				.map(part -> part.isEmpty() ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1))
				.collect(Collectors.joining(".")) //
				.concat(".Message");
	}
}
