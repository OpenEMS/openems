package io.openems.edge.common.userevent.manager;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.common.userevent.schedule.EshScheduleTemplate;

public class UserEventsEsh<EVENT extends ScheduledUserEvent> {

	private static final UserEventsEsh<?> EMPTY = new UserEventsEsh<>(new EshScheduleTemplate<>() {
		@Override
		public List<ScheduledUserEvent> getBaseEventInstances() {
			return List.of();
		}

		@Override
		public EshSchedule<ScheduledUserEvent> createSchedule() {
			return EshSchedule.empty();
		}
	});

	/**
	 * Returns an empty {@link UserEventsEsh}.
	 *
	 * @param <EVENT> the type of the scheduled events
	 * @return an empty {@link UserEventsEsh}
	 */
	@SuppressWarnings("unchecked")
	public static <EVENT extends ScheduledUserEvent> UserEventsEsh<EVENT> empty() {
		return (UserEventsEsh<EVENT>) EMPTY;
	}

	private final EshScheduleTemplate<EVENT> scheduleTemplate;

	public UserEventsEsh(EshScheduleTemplate<EVENT> eshScheduleTemplate) {
		this.scheduleTemplate = eshScheduleTemplate;
	}

	/**
	 * Gets the base event instances of the template. These can be used to build
	 * component specific energy schedule handler details.
	 *
	 * @return the base event instances
	 */
	public List<EVENT> getBaseEventInstances() {
		return this.scheduleTemplate.getBaseEventInstances();
	}

	/**
	 * Creates a schedule run from the configured template.
	 *
	 * @return a new schedule
	 */
	public EshSchedule<EVENT> createRun() {
		if (this.scheduleTemplate.getBaseEventInstances().isEmpty()) {
			return EshSchedule.empty();
		}
		return this.scheduleTemplate.createSchedule();
	}

}
