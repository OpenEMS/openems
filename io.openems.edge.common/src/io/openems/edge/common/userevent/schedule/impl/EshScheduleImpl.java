package io.openems.edge.common.userevent.schedule.impl;

import java.util.ArrayList;
import java.util.List;

import io.openems.common.types.IndexRange;
import io.openems.edge.common.userevent.ScheduledUserEvent;
import io.openems.edge.common.userevent.schedule.EshSchedule;

public class EshScheduleImpl<RUN_CONTEXT, ESH_CONTEXT> implements EshSchedule<RUN_CONTEXT, ESH_CONTEXT> {

	private final EshScheduleTemplateImpl<RUN_CONTEXT, ESH_CONTEXT> template;
	private final EventState[] eventStates;

	public EshScheduleImpl(EshScheduleTemplateImpl<RUN_CONTEXT, ESH_CONTEXT> template) {
		this.template = template;
		this.eventStates = this.buildEventStates();
	}

	private EventState[] buildEventStates() {
		final var eventTemplates = this.template.getEventInstances();
		@SuppressWarnings("unchecked")
		final EventState[] result = new EshScheduleImpl.EventState[eventTemplates.size()];
		for (var eventTemplate : eventTemplates) {
			result[eventTemplate.index()] = new EventState(eventTemplate.create());
		}
		return result;
	}

	@Override
	public List<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>> getEvents() {
		var events = new ArrayList<ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT>>();
		for (var eventState : this.eventStates) {
			events.add(eventState.event);
		}
		return events;
	}

	@Override
	public void markEventAsCompleted(int completedPeriodIndex, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
		Integer eventIndex = this.getEventIndex(event);
		if (eventIndex == null) {
			return;
		}

		var eventState = this.eventStates[eventIndex];
		if (eventState.completedPeriodIndex == null || completedPeriodIndex < eventState.completedPeriodIndex) {
			eventState.completedPeriodIndex = completedPeriodIndex;
		}
	}

	@Override
	public void markEventAsCompleted(IndexRange completedPeriodIndex,
			ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
		this.markEventAsCompleted(completedPeriodIndex.from(), event);
	}

	@Override
	public boolean isEventCompleted(int periodIndex, ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
		Integer eventIndex = this.getEventIndex(event);
		if (eventIndex == null) {
			return false;
		}
		var eventState = this.eventStates[eventIndex];
		return eventState.completedPeriodIndex != null && periodIndex >= eventState.completedPeriodIndex;
	}

	@Override
	public ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> getEventByPeriod(int periodIndex) {
		this.template.ensurePeriodIndex(periodIndex);
		int[] eventIndices = this.template.eventsByPeriod[periodIndex];
		if (eventIndices == null) {
			return null;
		}

		for (int eventIndex : eventIndices) {
			var eventState = this.eventStates[eventIndex];
			if (eventState.completedPeriodIndex != null && periodIndex >= eventState.completedPeriodIndex) {
				continue;
			}
			return eventState.event;
		}
		return null;
	}

	private Integer getEventIndex(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
		for (int i = 0; i < this.eventStates.length; i++) {
			if (this.eventStates[i].event == event) {
				return i;
			}
		}
		return null;
	}

	private class EventState {
		private final ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event;
		private Integer completedPeriodIndex;

		public EventState(ScheduledUserEvent<RUN_CONTEXT, ESH_CONTEXT> event) {
			this.event = event;
		}
	}
}
