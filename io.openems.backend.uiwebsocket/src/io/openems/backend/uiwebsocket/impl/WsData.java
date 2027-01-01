package io.openems.backend.uiwebsocket.impl;

import static java.util.Collections.emptyMap;
import static java.util.UUID.randomUUID;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.java_websocket.WebSocket;

import com.google.common.util.concurrent.RateLimiter;
import com.google.gson.JsonElement;

import io.openems.backend.common.edge.EdgeCache;
import io.openems.backend.common.metadata.Metadata;
import io.openems.backend.common.metadata.User;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.jsonrpc.notification.CurrentDataNotification;
import io.openems.common.jsonrpc.notification.EdgeRpcNotification;
import io.openems.common.jsonrpc.notification.LogMessageNotification;
import io.openems.common.jsonrpc.request.EdgeRpcRequest;
import io.openems.common.jsonrpc.request.SubscribeChannelsRequest;

public class WsData extends io.openems.common.websocket.WsData {

	private static class SubscribedChannels {

		private int lastRequestCount = Integer.MIN_VALUE;
		private final Map<String, SortedSet<String>> subscribedChannels = new HashMap<>();

		/**
		 * Applies a SubscribeChannelsRequest.
		 *
		 * @param edgeId  the Edge-ID
		 * @param request the {@link SubscribeChannelsRequest}
		 */
		public synchronized void handleSubscribeChannelsRequest(String edgeId, SubscribeChannelsRequest request) {
			if (this.lastRequestCount < request.getCount()) {
				this.subscribedChannels.put(edgeId, request.getChannels());
			}
		}

		/**
		 * Gets the values for subscribed Channels.
		 * 
		 * @param edgeId    the Edge-ID
		 * @param edgeCache the {@link EdgeCache}
		 * @return a map of channel values
		 */
		public Map<String, JsonElement> getChannelValues(String edgeId, EdgeCache edgeCache) {
			var subscribedChannels = this.subscribedChannels.get(edgeId);
			if (subscribedChannels == null || subscribedChannels.isEmpty()) {
				return emptyMap();
			}

			var result = edgeCache.getChannelValues(subscribedChannels);
			return result.a();
		}

		protected void dispose() {
			this.subscribedChannels.clear();
		}
	}

	private final UUID id = randomUUID();
	private final SubscribedChannels subscribedChannels = new SubscribedChannels();

	private Optional<String> token = Optional.empty();
	private volatile User user;

	/* package */ final Object updateSubscriptionsLock = new Object();
	private final Set<String> subscribedEdges = ConcurrentHashMap.newKeySet();

	private final RateLimiter limiterGlobal;
	private final RateLimiter limiterLogMessages = RateLimiter.create(5);

	public WsData(WebSocket ws, int requestLimit) {
		super(ws);
		this.limiterGlobal = RateLimiter.create(requestLimit);
	}

	/**
	 * Check if the method can be called. Or if it is rate limited.
	 * 
	 * @param method to check
	 * @return true if the method can be called
	 */
	public boolean checkLimiter(String method) {
		return switch (method) {
		case EdgeRpcRequest.METHOD -> true;
		case LogMessageNotification.METHOD -> this.limiterLogMessages.tryAcquire();
		case null, default -> this.limiterGlobal.tryAcquire();
		};
	}

	/**
	 * Logout and invalidate Session.
	 */
	public void logout() {
		this.unsetToken();
		this.setUser(null);
		this.subscribedChannels.dispose();
	}

	public void setUser(User user) {
		super.setDebug(user != null && user.isBackendDebugEnabled());
		this.user = user;
	}

	/**
	 * Gets the authenticated User-ID.
	 *
	 * @return the User-ID or Optional.Empty if the User was not authenticated.
	 */
	public synchronized Optional<String> getUserId() {
		return Optional.ofNullable(this.user).map(User::getUserId);
	}

	public User getUser() {
		return this.user;
	}

	/**
	 * Gets the authenticated User.
	 *
	 * @param metadata the Metadata service
	 * @return the User or Optional.Empty if the User was not authenticated or it is
	 *         not available from Metadata service
	 */
	public synchronized Optional<User> getUser(Metadata metadata) {
		var userIdOpt = this.getUserId();
		if (userIdOpt.isPresent()) {
			return metadata.getUser(userIdOpt.get());
		}
		return Optional.empty();
	}

	public synchronized void setToken(String token) {
		this.token = Optional.ofNullable(token);
	}

	/**
	 * Gets the Login-Token.
	 *
	 * @return the Login-Token
	 */
	public Optional<String> getToken() {
		return this.token;
	}

	/**
	 * Unsets the Login-Token.
	 */
	public void unsetToken() {
		this.token = Optional.empty();
	}

	/**
	 * Gets the token or throws an error if no token was set.
	 *
	 * @return the token
	 * @throws OpenemsNamedException if no token has been set
	 */
	public String assertToken() throws OpenemsNamedException {
		var tokenOpt = this.token;
		if (tokenOpt.isPresent()) {
			return tokenOpt.get();
		}
		throw OpenemsError.BACKEND_UI_TOKEN_MISSING.exception();
	}

	@Override
	protected String toLogString() {
		final var remoteAddr = this.getWebsocket() != null ? this.getWebsocket().getRemoteSocketAddress() : null;

		return new StringBuilder("UiWebsocket.WsData [userId=") //
				.append(this.getUserId().orElse("UNKNOWN")) //
				.append(", ip=").append(remoteAddr != null ? remoteAddr.getHostString() : "UNKNOWN") //
				.append("]") //
				.toString();
	}

	/**
	 * Applies a SubscribeChannelsRequest.
	 *
	 * @param edgeId  the Edge-ID
	 * @param request the {@link SubscribeChannelsRequest}
	 */
	public synchronized void handleSubscribeChannelsRequest(String edgeId, SubscribeChannelsRequest request) {
		this.subscribedChannels.handleSubscribeChannelsRequest(edgeId, request);
	}

	/**
	 * Clears all subscribed Edges of this UI session.
	 */
	public void clearSubscribedEdges() {
		this.subscribedEdges.clear();
	}

	/**
	 * Adds the given Edge-IDs to the subscribed Edges of this UI session.
	 *
	 * @param edgeIds the Edge-IDs to add
	 */
	public void addSubscribedEdges(Set<String> edgeIds) {
		this.subscribedEdges.addAll(edgeIds);
	}

	/**
	 * Removes the given Edge-IDs from the subscribed Edges of this UI session.
	 *
	 * @param edgeIds the Edge-IDs to remove
	 */
	public void removeSubscribedEdges(Set<String> edgeIds) {
		for (var edgeId : edgeIds) {
			this.subscribedEdges.remove(edgeId);
		}
	}

	/**
	 * Sends the subscribed Channels to the UI session.
	 * 
	 * @param edgeId    the Edge-ID
	 * @param edgeCache the {@link EdgeCache} for the Edge-ID
	 */
	public void sendSubscribedChannels(String edgeId, EdgeCache edgeCache) {
		if (!this.isEdgeSubscribed(edgeId)) {
			return;
		}
		var values = this.subscribedChannels.getChannelValues(edgeId, edgeCache);
		if (values.isEmpty()) {
			return;
		}
		this.send(//
				new EdgeRpcNotification(edgeId, //
						new CurrentDataNotification(values)));
	}

	/**
	 * Is the given Edge subscribed by this UI session?.
	 *
	 * @param edgeId the Edge-ID
	 * @return true if subscribed
	 */
	public boolean isEdgeSubscribed(String edgeId) {
		return this.subscribedEdges.contains(edgeId);
	}

	/**
	 * Gets the Edge-IDs this UI session is currently subscribed to.
	 *
	 * @return the subscribed Edge-IDs (read-only)
	 */
	public Set<String> getSubscribedEdges() {
		return Set.copyOf(this.subscribedEdges);
	}

	public UUID getId() {
		return this.id;
	}

	@Override
	public void dispose() {
		super.dispose();
		this.subscribedChannels.dispose();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof WsData wsData)) {
			return false;
		}
		return Objects.equals(this.id, wsData.id);
	}

	@Override
	public int hashCode() {
		return Objects.hash(this.id);
	}
}
