package io.openems.edge.controller.evse.userevent;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.google.common.base.Objects;

import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.utils.TimeSpan;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.context.UserEventScheduleContext;
import io.openems.edge.common.userevent.manager.UserEventManager;
import io.openems.edge.controller.evse.single.ChargeSession;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.evse.api.common.ApplySetPoint;

public class EvseUserEventManager extends
		UserEventManager<EvseUserEventManager.RunContext, EvseUserEventManager.EshContext, EvseUserEventManager.ScheduleContext> {

	/**
	 * Creates a new instance of the EvseUserEventManager with the provided tasks
	 * and clock.
	 *
	 * @param tasks     The JSCalendar tasks containing stored user events.
	 * @param clock     The clock to be used for scheduling.
	 * @param evseState The current state of the EVSE.
	 * @return A new instance of EvseUserEventManager.
	 */
	public static EvseUserEventManager byTasks(JSCalendar.Tasks<StoredUserEvent.GenericPayload> tasks, Clock clock,
			EvseState evseState) {
		var manager = new EvseUserEventManager(clock, evseState);
		if (tasks != null) {
			manager.setStoredEventsByJsCalendar(tasks.tasks);
		}
		return manager;
	}

	/**
	 * Creates an empty instance of the EvseUserEventManager with the system default
	 * clock and an empty EVSE state for testing purposes.
	 *
	 * @return An empty instance of EvseUserEventManager.
	 */
	public static EvseUserEventManager empty() {
		return new EvseUserEventManager(Clock.systemDefaultZone(), EvseState.empty(Clock.systemDefaultZone()));
	}

	private EvseState evseState;

	public EvseUserEventManager(Clock clock, EvseState evseState) {
		super(clock, List.of(//
				new EvseManualUserEventDef(), //
				new EvseSmartUserEventDef() //
		));
		this.evseState = evseState;
	}

	public void setEvseState(EvseState evseState) {
		final boolean hasChanged = this.evseState == null || !Objects.equal(this.evseState, evseState);
		this.evseState = evseState;

		if (hasChanged) {
			this.updateSchedule();
		}
	}

	@Override
	protected ScheduleContext buildScheduleContext() {
		if (this.evseState == null) {
			return null;
		}

		return new ScheduleContext(this.clock, this.evseState);
	}

	@Override
	protected TimeSpan buildTimeSpan() {
		final var start = LocalDate.now(this.clock).atStartOfDay(this.clock.getZone()).toInstant();
		final var end = start.plus(2, ChronoUnit.DAYS);
		return TimeSpan.between(start, end);
	}

	public static class RunContext {
		private final Mode eshMode;
		private final Mode baseMode;
		private final int chargedWhSinceLastCycle;
		private final ApplySetPoint.Ability applySetPointForAllPhases;
		private final boolean isEvConnected;

		private Mode modeToApply;

		public RunContext(Mode eshMode, Mode baseMode, int chargedWhSinceLastCycle,
				ApplySetPoint.Ability applySetPointForAllPhases, boolean isEvConnected) {
			this.eshMode = eshMode;
			this.baseMode = baseMode;
			this.chargedWhSinceLastCycle = chargedWhSinceLastCycle;
			this.applySetPointForAllPhases = applySetPointForAllPhases;
			this.isEvConnected = isEvConnected;
		}

		public Mode getEshMode() {
			return this.eshMode;
		}

		public Mode getBaseMode() {
			return this.baseMode;
		}

		public int getChargedWhSinceLastCycle() {
			return this.chargedWhSinceLastCycle;
		}

		public ApplySetPoint.Ability getApplySetPointForAllPhases() {
			return this.applySetPointForAllPhases;
		}

		public Mode getModeToApply() {
			return this.modeToApply;
		}

		public boolean isEvConnected() {
			return this.isEvConnected;
		}

		/**
		 * Applies the specified mode to the EVSE.
		 *
		 * @param mode The mode to apply.
		 */
		public void applyMode(Mode mode) {
			this.modeToApply = mode;
		}

		/**
		 * Applies the mode from the Energy Schedule Handler (ESH) if it is not null.
		 */
		public void applyModeFromEsh() {
			if (this.eshMode != null) {
				this.applyMode(this.eshMode);
			}
		}
	}

	public static class EshContext {
		private boolean requiresJeneticsModes = false;

		/**
		 * Marks that the user event requires Jenetics modes to be added to the
		 * optimizer.
		 */
		public void addModesToOptimizer() {
			this.requiresJeneticsModes = true;
		}

		/**
		 * Checks if the user event requires Jenetics modes to be added to the
		 * optimizer.
		 *
		 * @return true if Jenetics modes are required, false otherwise.
		 */
		public boolean isRequiresJeneticsModes() {
			return this.requiresJeneticsModes;
		}
	}

	public record ScheduleContext(Clock clock, EvseState evseState) implements UserEventScheduleContext {
	}

	/**
	 * The EVSE State contains details about the current status of the Charge Point.
	 * When this data changes, the user events are re-evaluated and the schedule is
	 * updated.
	 *
	 * @param isEvConnected Whether the electric vehicle is connected.
	 * @param chargeSession The current charge session.
	 */
	public record EvseState(//
			boolean isEvConnected, //
			ChargeSession chargeSession) {

		/**
		 * Returns an empty EVSE state with no electric vehicle connected and a new
		 * charge session.
		 *
		 * @param clock The clock to be used for creating the new charge session.
		 * @return An empty EVSE state.
		 */
		public static EvseState empty(Clock clock) {
			return new EvseState(false, ChargeSession.create(clock));
		}
	}
}
