package io.openems.backend.metadata.odoo.odoo;

import java.io.Serial;
import java.io.Serializable;

import com.google.gson.JsonArray;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.SensitiveRuntimeException;

public class OdooException extends SensitiveRuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	public final RequestData request;

	public OdooException(String message, RequestData request) {
		super(message);
		this.request = request;
	}

	public OdooException(String message, RequestData request, Exception innerException) {
		super(message, innerException);
		this.request = request;
	}

	@Override
	public OpenemsError.OpenemsNamedException getSanitizedException() {
		return OpenemsError.BACKEND_ODOO_ERROR.exception();
	}

	public static record RequestData(String url, String requestBody) implements Serializable {

		@Override
		public String toString() {
			return new StringBuilder() //
					.append("[").append(this.requestBody).append("]") //
					.append(" to URL [").append(this.url).append("]") //
					.toString();
		}
	}

	public static class OdooResponseException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public final String dataMessage;
		public final int code;
		public final String message;
		public final String dataName;
		public final String dataExceptionType;
		public final JsonArray dataArguments;
		public final String dataDebug;

		public OdooResponseException(RequestData request, String dataMessage, int code, String message, String dataName,
				String dataExceptionType, JsonArray dataArguments, String dataDebug) {
			super(buildMessage(request, dataMessage, code, message, dataName, dataExceptionType, dataArguments,
					dataDebug), request);
			this.dataMessage = dataMessage;
			this.code = code;
			this.message = message;
			this.dataName = dataName;
			this.dataExceptionType = dataExceptionType;
			this.dataArguments = dataArguments;
			this.dataDebug = dataDebug;
		}

		private static String buildMessage(RequestData request, String dataMessage, int code, String message,
				String dataName, String dataExceptionType, JsonArray dataArguments, String dataDebug) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(dataMessage).append(';') //
					.append(" Code [").append(code).append(']') //
					.append(" Message [").append(message).append(']') //
					.append(" Name [").append(dataName).append(']') //
					.append(" ExceptionType [").append(dataExceptionType).append(']') //
					.append(" Arguments [").append(dataArguments).append(']') //
					.append(" Debug [").append(dataDebug).append(']') //
					.toString();
		}
	}

	public static class OdooStatusCodeException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public final int httpStatusCode;
		public final String response;

		public OdooStatusCodeException(RequestData request, int httpStatusCode, String response) {
			super(buildMessage(request, httpStatusCode, response), request);
			this.httpStatusCode = httpStatusCode;
			this.response = response;
		}

		private static String buildMessage(RequestData request, int httpStatusCode, String response) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" HTTP Status Code [").append(httpStatusCode).append(']') //
					.append(" Response [").append(response).append(']') //
					.toString();
		}

	}

	public static class OdooResponseDecodeException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public final int httpStatusCode;
		public final String response;

		public OdooResponseDecodeException(RequestData request, int httpStatusCode, String response,
				Exception innerException) {
			super(buildMessage(request, httpStatusCode, response, innerException), request, innerException);
			this.httpStatusCode = httpStatusCode;
			this.response = response;
		}

		private static String buildMessage(RequestData request, int httpStatusCode, String response,
				Exception innerException) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" HTTP Status Code [").append(httpStatusCode).append(']') //
					.append(" Failed to decode response [").append(response).append("]: ") //
					.append(innerException != null ? innerException.getMessage() : "<>") //
					.toString();
		}
	}

	public static class OdooNetworkException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public OdooNetworkException(RequestData request, Exception innerException) {
			super(buildMessage(request, innerException), request, innerException);
		}

		private static String buildMessage(RequestData request, Exception innerException) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" Network IO Error [").append(innerException.getMessage()).append(']') //
					.toString();
		}
	}

	public static class OdooSessionExpiredException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public OdooSessionExpiredException(RequestData request) {
			super(buildMessage(request), request);
		}

		private static String buildMessage(RequestData request) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" Odoo session expired") //
					.toString();
		}
	}

	public static class OdooRpcProcessingException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public OdooRpcProcessingException(RequestData request, Exception innerException) {
			super(buildMessage(request, innerException), request, innerException);
		}

		private static String buildMessage(RequestData request, Exception innerException) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" RPC Processing Error [").append(innerException.getMessage()).append(']') //
					.toString();
		}
	}

	public static class OdooRpcRemoteProcessingException extends OdooException {

		@Serial
		private static final long serialVersionUID = 1L;

		public final int code;
		public final String odooMessage;

		public OdooRpcRemoteProcessingException(RequestData request, int code, String odooMessage,
				Exception innerException) {
			super(buildMessage(request, odooMessage), request, innerException);
			this.code = code;
			this.odooMessage = odooMessage;
		}

		private static String buildMessage(RequestData request, String odooMessage) {
			return new StringBuilder("Exception for Odoo Request ").append(request).append("]: ") //
					.append(" RPC Remote Processing Error [").append(odooMessage).append(']') //
					.toString();
		}
	}

}
