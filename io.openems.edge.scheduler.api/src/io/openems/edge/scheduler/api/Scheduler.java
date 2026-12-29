package io.openems.edge.scheduler.api;

import java.util.LinkedHashSet;

import org.osgi.annotation.versioning.ProviderType;

import io.openems.common.channel.Level;
import io.openems.common.channel.PersistencePriority;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.OpenemsComponent;

@ProviderType
public interface Scheduler extends OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		CONTROLLER_IS_MISSING(Doc.of(Level.INFO) //
				.persistencePriority(PersistencePriority.HIGH) //
				.text("A configured Controller is missing"));

		private final Doc doc;

		private ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}

	/**
	 * Returns Component-IDs of Controllers ordered by their current execution
	 * priority.
	 *
	 * <p>
	 * This method is called once every Cycle, i.e. once per second. The
	 * {@link LinkedHashSet} is used, as it preserves insertion order
	 *
	 * @return a ordered set of Component-IDs of Controllers
	 */
	public LinkedHashSet<String> getControllers();

}
