package io.openems.edge.common.userevent.manager;

import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.common.userevent.schedule.EshScheduleTemplate;

public class UserEventsEsh<RUN_CONTEXT, ESH_CONTEXT> {

	private final ESH_CONTEXT eshContext;
	private final EshScheduleTemplate<RUN_CONTEXT, ESH_CONTEXT> scheduleTemplate;

	public UserEventsEsh(ESH_CONTEXT eshContext, EshScheduleTemplate<RUN_CONTEXT, ESH_CONTEXT> eshScheduleTemplate) {
		this.scheduleTemplate = eshScheduleTemplate;
		this.eshContext = this.fillEshContext(eshContext);
	}

	/**
	 * Gets the context populated with energy schedule handler details from the
	 * template's base events.
	 *
	 * @return the energy schedule handler context
	 */
	public ESH_CONTEXT getEshContext() {
		return this.eshContext;
	}

	/**
	 * Creates a schedule run from the configured template.
	 *
	 * @return a new schedule
	 */
	public EshSchedule<RUN_CONTEXT, ESH_CONTEXT> createRun() {
		return this.scheduleTemplate.createSchedule();
	}

	private ESH_CONTEXT fillEshContext(ESH_CONTEXT eshContext) {
		for (var event : this.scheduleTemplate.getBaseEventInstances()) {
			event.buildEshDetails(eshContext);
		}
		return eshContext;
	}

}
