package io.openems.edge.controller.evse.single;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.openems.edge.common.userevent.ScheduledUserEvent;

public class ChargeSession {
	private int chargedWh = 0;

	private final Instant startTime;
	private final List<ChargeSessionEvent> events = new ArrayList<>();
	private final Set<ScheduledUserEvent.Key> completedUserEvents;

	private ChargeSession(Instant startTime, int chargedWh, Set<ScheduledUserEvent.Key> completedUserEvents) {
		this.startTime = startTime;
		this.chargedWh = chargedWh;
		this.completedUserEvents = completedUserEvents;
	}

	/**
	 * Creates a new charge session with zero charged energy.
	 *
	 * @param clock the clock to use for the session
	 * @return the created charge session
	 */
	public static ChargeSession create(Clock clock) {
		return create(clock, 0);
	}

	/**
	 * Creates a new charge session with the given charged energy.
	 *
	 * @param clock     the clock to use for the session
	 * @param chargedWh the charged energy in watt-hours to initialize the session
	 *                  with
	 * @return the created charge session
	 */
	public static ChargeSession create(Clock clock, int chargedWh) {
		return new ChargeSession(clock.instant(), chargedWh, new HashSet<>());
	}

	/**
	 * Returns the start time of this charge session.
	 *
	 * @return the start time of the session
	 */
	public Instant getStartTime() {
		return this.startTime;
	}

	/**
	 * Returns the last time this charge was resumed, or {@code null} if the session
	 * is currently paused.
	 *
	 * @return the time since the session started, or {@code null} if paused
	 */
	public Instant getTimeSinceThisChargeStarted() {
		synchronized (this.events) {
			for (var event : this.events.reversed()) {
				switch (event) {
				case ChargeSessionEvent.ChargePause(_) -> {
					// We are not charging right now
					return null;
				}
				case ChargeSessionEvent.ChargeResume(var time) -> {
					return time;
				}
				}
			}
		}
		return this.startTime;
	}

	/**
	 * Returns a copy of the list of charge session events in this session. The list
	 * is ordered by time, with the earliest event first.
	 *
	 * @return a copy of the list of charge session events
	 */
	public List<ChargeSessionEvent> getEvents() {
		synchronized (this.events) {
			return List.copyOf(this.events);
		}
	}

	/**
	 * Adds a charge session event to this session.
	 *
	 * @param event the charge session event to add
	 */
	public void addEvent(ChargeSessionEvent event) {
		synchronized (this.events) {
			final var lastEvent = this.events.isEmpty() ? null : this.events.getLast();
			this.events.add(event);

			if (lastEvent != null && event.time().isBefore(lastEvent.time())) {
				this.events.sort(Comparator.naturalOrder());
			}
		}
	}

	/**
	 * Returns the charged energy of this session in watt-hours.
	 *
	 * @return the charged energy in watt-hours
	 */
	public int getChargedWh() {
		return this.chargedWh;
	}

	/**
	 * Adds charged energy to this session.
	 *
	 * @param chargedWh the charged energy in watt-hours to add
	 */
	public void addChargedWh(int chargedWh) {
		this.chargedWh += chargedWh;
	}

	/**
	 * Returns a copy of the set of completed user events in this charge session.
	 *
	 * @return a copy of the set of completed user events
	 */
	public Set<ScheduledUserEvent.Key> getCompletedUserEvents() {
		synchronized (this.completedUserEvents) {
			return new HashSet<>(this.completedUserEvents);
		}
	}

	/**
	 * Checks if a user event has been completed in this charge session.
	 *
	 * @param userEventKey the key of the user event to check
	 * @return {@code true} if the user event has been completed, {@code false}
	 *         otherwise
	 */
	public boolean isUserEventCompleted(ScheduledUserEvent.Key userEventKey) {
		synchronized (this.completedUserEvents) {
			return this.completedUserEvents.contains(userEventKey);
		}
	}

	/**
	 * Marks a user event as completed in this charge session.
	 *
	 * @param userEventKey the key of the user event to mark as completed
	 */
	public void markUserEventAsCompleted(ScheduledUserEvent.Key userEventKey) {
		synchronized (this.completedUserEvents) {
			this.completedUserEvents.add(userEventKey);
		}
	}

	/**
	 * Creates a copy of this charge session with the same details.
	 *
	 * @return a copy of this charge session
	 */
	public ChargeSession copy() {
		return new ChargeSession(this.startTime, this.chargedWh, this.getCompletedUserEvents());
	}

	public sealed interface ChargeSessionEvent extends Comparable<ChargeSessionEvent> {

		/**
		 * Returns the time when the event occurred.
		 *
		 * @return the time of the event
		 */
		Instant time();

		@Override
		default int compareTo(ChargeSessionEvent o) {
			return this.time().compareTo(o.time());
		}

		record ChargeResume(Instant time) implements ChargeSessionEvent {
		}

		record ChargePause(Instant time) implements ChargeSessionEvent {
		}
	}
}
