package io.openems.edge.core.appmanager.dependency.aggregatetask;

import java.util.List;
import java.util.stream.Stream;

public record SchedulerByCentralOrderConfiguration(List<SchedulerComponent> componentOrder) {

	public static record SchedulerComponent(//
			String id, //
			String factoryId, //
			String createdByAppId, // nullable
			boolean forceAddIfMissing //
	) {

		public SchedulerComponent(//
				String id, //
				String factoryId, //
				String createdByAppId // nullable
		) {
			this(id, factoryId, createdByAppId, false);
		}

		/**
		 * Returns a copy of this {@link SchedulerComponent} with a new
		 * {@code forceAddIfMissing} value.
		 *
		 * @param forceAddIfMissing whether to force adding this component to the
		 *                          scheduler if missing
		 * @return copied {@link SchedulerComponent}
		 */
		public SchedulerComponent withForceAddIfMissing(boolean forceAddIfMissing) {
			return new SchedulerComponent(this.id, this.factoryId, this.createdByAppId, forceAddIfMissing);
		}

	}

	public SchedulerByCentralOrderConfiguration(SchedulerComponent... components) {
		this(Stream.of(components).toList());
	}

}
