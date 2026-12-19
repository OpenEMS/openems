package io.openems.edge.common.userevent.manager;

import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.common.userevent.schedule.EshScheduleTemplate;

public class UserEventsEsh<EVENT extends ScheduledUserEvent> {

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
		return this.scheduleTemplate.createSchedule();
	}

}
