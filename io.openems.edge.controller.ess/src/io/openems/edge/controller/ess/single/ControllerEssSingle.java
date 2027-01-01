package io.openems.edge.controller.ess.single;

import static io.openems.common.channel.PersistencePriority.HIGH;
import static io.openems.common.types.OpenemsType.INTEGER;

import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.ess.controller.api.EssMode;

public interface ControllerEssSingle extends OpenemsComponent {

	enum ChannelId implements io.openems.edge.common.channel.ChannelId {

		SCHEDULED_MODE(Doc.of(EssMode.values())//
				.persistencePriority(HIGH)), //

		ACTUAL_MODE(Doc.of(EssMode.values())//
				.persistencePriority(HIGH)), //

		ACTUAL_SETPOINT(Doc.of(INTEGER)//
				.persistencePriority(HIGH)), //

		;

		private final Doc doc;

		ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}

	/**
	 * Returns whether the given {@link EssMode} is handled internally by the
	 * {@link ControllerEssSingle}.
	 *
	 * @param mode the {@link EssMode}
	 * @return {@code true} if the mode is handled internally; otherwise
	 *         {@code false}
	 */
	static boolean isInternalMode(EssMode mode) {
		return StandardEssModes.isMode(mode) //
				|| GridSellEssModes.isMode(mode) //
				|| ForceEssModes.isMode(mode);
	}
}