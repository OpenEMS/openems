package io.openems.edge.common.userevent.schedule.impl;

import java.util.ArrayList;
import java.util.List;

import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.EshSchedule;
import io.openems.edge.common.userevent.schedule.EshScheduleTemplate;
import io.openems.edge.common.userevent.schedule.ScheduleBuilder;

public class EshScheduleTemplateImpl<RUN_CONTEXT, ESH_CONTEXT>
		implements EshScheduleTemplate<RUN_CONTEXT, ESH_CONTEXT> {
	private final List<ScheduleBuilder.PeriodInfo> periodInfos;
	private final List<EventTemplate<RUN_CONTEXT, ESH_CONTEXT>> eventInstances = new ArrayList<>();
	protected final int[][] eventsByPeriod;

	public EshScheduleTemplateImpl(List<ScheduleBuilder.PeriodInfo> periodInfos) {
		this.periodInfos = periodInfos;
		this.eventsByPeriod = new int[periodInfos.size()][];
	}

	/**
	 * Returns the period information used by this schedule template.
	 *
	 * @return the period information
	 */
	public List<ScheduleBuilder.PeriodInfo> getPeriodInfos() {
		return this.periodInfos;
	}

	/**
	 * Adds an event template and returns its index for use in period assignments.
	 *
	 * @param baseEventInstance an existing event whose state should be preserved,
	 *                          or {@code null}
	 * @param eventFactory      the factory used to create the event
	 * @param eventFactoryData  the data passed to the event factory
	 * @return the index of the added event template
	 */
	public int addEventInstance(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> baseEventInstance,
			ScheduleBuilder.EventFactory<RUN_CONTEXT, ESH_CONTEXT, ?> eventFactory,
			ScheduleBuilder.EventFactoryData eventFactoryData) {
		int index = this.eventInstances.size();
		var eshUserEvent = new EventTemplate<RUN_CONTEXT, ESH_CONTEXT>(index, baseEventInstance, eventFactory,
				eventFactoryData);
		this.eventInstances.add(eshUserEvent);
		return index;
	}

	/**
	 * Assigns event indices to a period.
	 *
	 * @param periodIndex  the index of the period
	 * @param eventIndices the indices of event templates assigned to the period
	 */
	public void setEventsInPeriod(int periodIndex, int[] eventIndices) {
		this.eventsByPeriod[periodIndex] = eventIndices;
	}

	/**
	 * Returns the existing event instances used as templates for this schedule.
	 *
	 * @return the existing event instances
	 */
	public List<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> getBaseEventInstances() {
		return this.eventInstances.stream() //
				.map(EventTemplate::baseEventInstance) //
				.toList();
	}

	protected List<EventTemplate<RUN_CONTEXT, ESH_CONTEXT>> getEventInstances() {
		return this.eventInstances;
	}

	protected void ensurePeriodIndex(int periodIndex) {
		if (periodIndex < 0 || periodIndex >= this.eventsByPeriod.length) {
			throw new IndexOutOfBoundsException("Period index " + periodIndex + " is out of bounds. Valid range: 0 - "
					+ (this.eventsByPeriod.length - 1));
		}
	}

	@Override
	public EshSchedule<RUN_CONTEXT, ESH_CONTEXT> createSchedule() {
		return new EshScheduleImpl<>(this);
	}

	protected record EventTemplate<RUN_CONTEXT, ESH_CONTEXT>(//
			int index, //
			ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> baseEventInstance, //
			ScheduleBuilder.EventFactory<RUN_CONTEXT, ESH_CONTEXT, ?> eventFactory, //
			ScheduleBuilder.EventFactoryData eventFactoryData) {

		/**
		 * Creates an event instance and applies the saved state when a base instance
		 * exists.
		 *
		 * @return the created event instance
		 */
		public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> create() {
			var instance = this.eventFactory.createEvent(this.eventFactoryData);
			if (this.baseEventInstance != null) {
				instance.applyStateFromExistingEvent(this.baseEventInstance);
			}
			return instance;
		}
	}
}
