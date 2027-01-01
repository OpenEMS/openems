package io.openems.backend.b2bwebsocket;

import static io.openems.common.websocket.WebsocketUtils.getAsStringOrNull;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.Handshakedata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.backend.authentication.api.AuthUserPasswordAuthenticationService;
import io.openems.backend.common.metadata.Metadata;
import io.openems.backend.common.metadata.User;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.utils.ErrorUtils;

public class OnOpen implements io.openems.common.websocket.OnOpen {

	private final Logger log = LoggerFactory.getLogger(OnOpen.class);
	private final Supplier<Metadata> metadata;
	private final Supplier<AuthUserPasswordAuthenticationService> userAuthService;
	private final BiConsumer<Logger, String> logInfo;

	public OnOpen(//
			Supplier<Metadata> metadata, //
			Supplier<AuthUserPasswordAuthenticationService> userAuthService, //
			BiConsumer<Logger, String> logInfo) {
		this.metadata = metadata;
		this.userAuthService = userAuthService;
		this.logInfo = logInfo;
	}

	@Override
	public OpenemsError apply(WebSocket ws, Handshakedata handshakedata) {
		var error = this.doApply(ws, handshakedata);
		if (error != null) {
			ws.close();
		}
		return error;
	}

	private OpenemsError doApply(WebSocket ws, Handshakedata handshakedata) {
		// Read "Authorization" header for Simple HTTP authentication. Source:
		// https://stackoverflow.com/questions/16000517/how-to-get-password-from-http-basic-authentication
		final var authorization = getAsStringOrNull(handshakedata, "authorization");
		if (authorization == null || !authorization.toLowerCase().startsWith("basic")) {
			return OpenemsError.COMMON_AUTHENTICATION_FAILED;
		}

		var base64Credentials = authorization.substring("Basic".length()).trim();
		var credDecoded = Base64.getDecoder().decode(base64Credentials);
		var credentials = new String(credDecoded, StandardCharsets.UTF_8);
		// credentials = username:password
		final var values = credentials.split(":", 2);
		if (values.length != 2) {
			return OpenemsError.COMMON_AUTHENTICATION_FAILED;
		}
		var username = values[0];
		var password = values[1];
		final var metadata = this.metadata.get();
		if (metadata == null) {
			return OpenemsError.COMMON_SERVICE_NOT_AVAILABLE;
		}
		User user;
		try {
			final var authResult = this.userAuthService.get().authenticateWithPassword(username, password).get(30,
					TimeUnit.SECONDS);
			user = this.metadata.get().getUserByExternalId(authResult.userId()).get(30, TimeUnit.SECONDS);
		} catch (InterruptedException _) {
			Thread.currentThread().interrupt();
			return OpenemsError.COMMON_AUTHENTICATION_FAILED;
		} catch (Exception ex) {
			var unpacked = ErrorUtils.unpackException(ex);
			if (unpacked instanceof OpenemsError.OpenemsNamedRuntimeException e) {
				return e.getError();
			} else if (unpacked instanceof OpenemsError.OpenemsNamedException e) {
				return e.getError();
			} else {
				this.log.error("Error authenticating user " + username, unpacked);
				return OpenemsError.INTERNAL_SERVER_ERROR;
			}
		}

		WsData wsData = ws.getAttachment();
		wsData.setUser(user);
		this.logInfo.accept(this.log, "User [" + user.getName() + "] logged in");

		return null; // No error
	}

}
