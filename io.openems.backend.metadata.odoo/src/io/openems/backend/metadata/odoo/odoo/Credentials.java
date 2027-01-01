package io.openems.backend.metadata.odoo.odoo;

import io.openems.backend.metadata.odoo.Config;
import io.openems.common.types.DebugMode;

/**
 * Holds credentials for access to Odoo and PostgreSQL.
 *
 * @param url      the connection URL
 * @param uid      the user uid
 * @param login    the user login
 * @param password the user password
 * @param database the database name
 */
public record Credentials(String url, int uid, String login, String password, String database, DebugMode debugMode) {

	/**
	 * Creates {@link Credentials} from a {@link Config}uration.
	 *
	 * @param config the configuration
	 * @return a new {@link Credentials} object
	 */
	public static Credentials fromConfig(Config config) {
		return new Credentials(//
				config.odooProtocol(), config.odooHost(), config.odooPort(), config.odooUid(), config.odooLogin(),
				config.odooPassword(), config.database(), config.debugMode());
	}

	public Credentials(Protocol protocol, String host, int port, int uid, String login, String password,
			String database, DebugMode debugMode) {
		this(protocol.expression + "://" + host + ":" + port, uid, login, password, database, debugMode);
	}
}
