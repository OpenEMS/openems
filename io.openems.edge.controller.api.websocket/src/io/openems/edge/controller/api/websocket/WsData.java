package io.openems.edge.controller.api.websocket;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;

import org.java_websocket.WebSocket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.notification.CurrentDataNotification;
import io.openems.common.jsonrpc.notification.EdgeRpcNotification;
import io.openems.common.jsonrpc.request.SubscribeChannelsRequest;
import io.openems.common.types.ChannelAddress;
import io.openems.edge.common.channel.Channel;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.common.user.User;

public class WsData extends io.openems.common.websocket.WsData {

	private static class SubscribedChannels {

		private final Logger log = LoggerFactory.getLogger(SubscribedChannels.class);

		private int lastRequestCount = Integer.MIN_VALUE;
		private final SortedSet<ChannelAddress> subscribedChannels = new TreeSet<>();

		/**
		 * Applies a SubscribeChannelsRequest.
		 *
		 * @param request the SubscribeChannelsRequest
		 * @throws OpenemsNamedException on error
		 */
		public synchronized void handleSubscribeChannelsRequest(SubscribeChannelsRequest request)
				throws OpenemsNamedException {
			if (this.lastRequestCount < request.getCount()) {
				this.lastRequestCount = request.getCount();
				this.subscribedChannels.clear();
				for (var channel : request.getChannels()) {
					this.subscribedChannels.add(ChannelAddress.fromString(channel));
				}
			}
		}

		public synchronized Map<String, JsonElement> getChannelValues(ComponentManager componentManager) {
			var subscribedChannels = this.subscribedChannels;
			if (subscribedChannels.isEmpty()) {
				return Collections.emptyMap();
			}

			var result = new HashMap<String, JsonElement>(subscribedChannels.size());
			for (var channel : subscribedChannels) {
				JsonElement value;
				try {
					Channel<?> c = componentManager.getChannel(channel);
					value = c.value().asJson();
				} catch (IllegalArgumentException | OpenemsNamedException e) {
					this.log.warn("Unable to read value for Channel [" + channel + "]");
					value = JsonNull.INSTANCE;
				}
				result.put(channel.toString(), value);
			}
			return result;
		}

		protected synchronized void dispose() {
			this.subscribedChannels.clear();
		}
	}

	private final ControllerApiWebsocketImpl parent;
	private final SubscribedChannels subscribedChannels = new SubscribedChannels();
	private volatile boolean channelChangesSubscribed = false;

	/**
	 * The token that is stored in the Browser Cookie. Be aware that this can be
	 * 'null' for a short period of time on open of the websocket.
	 */
	private String sessionToken = null;

	private volatile User user;
	private final User externallyAuthenticatedUser;

	public WsData(WebSocket ws, ControllerApiWebsocketImpl parent) {
		this(ws, parent, null);
	}

	public WsData(WebSocket ws, ControllerApiWebsocketImpl parent, User externallyAuthenticatedUser) {
		super(ws);
		this.parent = parent;
		this.externallyAuthenticatedUser = externallyAuthenticatedUser;
	}

	/**
	 * Logout and invalidate Session.
	 */
	public void logout() {
		this.unsetUser();
		this.subscribedChannels.dispose();
	}

	/**
	 * Sets the Session Token.
	 *
	 * @param sessionToken the Session Token
	 */
	public void setSessionToken(String sessionToken) {
		this.sessionToken = sessionToken;
	}

	/**
	 * Gets the Session Token.
	 *
	 * @return the Session Token
	 */
	public String getSessionToken() {
		return this.sessionToken;
	}

	/**
	 * Sets the {@link User}.
	 *
	 * @param user the {@link User}
	 */
	public void setUser(User user) {
		this.user = user;
	}

	/**
	 * Unsets the {@link User}.
	 */
	public void unsetUser() {
		this.user = null;
	}

	/**
	 * Gets the {@link User}.
	 *
	 * @return the {@link Optional} {@link User}
	 */
	public Optional<User> getUser() {
		return Optional.ofNullable(this.user);
	}

	/**
	 * Gets the externally authenticated user resolved during the WebSocket
	 * handshake.
	 *
	 * @return the externally authenticated user
	 */
	public Optional<User> getExternallyAuthenticatedUser() {
		return Optional.ofNullable(this.externallyAuthenticatedUser);
	}

	@Override
	public String toLogString() {
		final var remoteIp = this.getWebsocket() != null ? this.getWebsocket().getRemoteSocketAddress() : null;

		return new StringBuilder("WebsocketApi.WsData [") //
				.append("user=").append(this.user) //
				.append(", ip=").append(remoteIp != null ? remoteIp.getHostString() : "UNKNOWN") //
				.append("]") //
				.toString();
	}

	/**
	 * Applies a SubscribeChannelsRequest.
	 *
	 * @param request the {@link SubscribeChannelsRequest}
	 * @throws OpenemsNamedException on error
	 */
	public synchronized void handleSubscribeChannelsRequest(SubscribeChannelsRequest request)
			throws OpenemsNamedException {
		this.subscribedChannels.handleSubscribeChannelsRequest(request);
	}

	/**
	 * Sends the subscribed Channels to the UI session.
	 */
	public void sendSubscribedChannels() {
		var values = this.subscribedChannels.getChannelValues(this.parent.componentManager);
		if (values.isEmpty()) {
			return;
		}
		this.parent.server.execute(() -> {
			this.send(//
					new EdgeRpcNotification(ControllerApiWebsocket.EDGE_ID, //
							new CurrentDataNotification(values)));
		});
	}

	/**
	 * Sets if this connection is subscribed to channel changes.
	 * 
	 * @param subscribed true if subscribed; false if not subscribed
	 * @see EdgeEventConstants#TOPIC_CHANNEL_UPDATE
	 */
	public void setChannelChangesSubscribed(boolean subscribed) {
		this.channelChangesSubscribed = subscribed;
	}

	/**
	 * Gets the current subscribe state to channel changes.
	 * 
	 * @return if subscribed true; else false
	 */
	public boolean isChannelChangesSubscribed() {
		return this.channelChangesSubscribed;
	}
}
