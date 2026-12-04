package io.openems.edge.controller.evse.test;

import static com.google.common.base.MoreObjects.toStringHelper;
import static io.openems.common.test.TestUtils.createDummyClock;

import io.openems.edge.common.test.AbstractDummyOpenemsComponent;
import io.openems.edge.controller.evse.single.ChargeSessionManager;
import io.openems.edge.controller.evse.single.ControllerEvseSingle;
import io.openems.edge.controller.evse.single.Params;
import io.openems.edge.controller.evse.userevent.EvseUserEventManager;

public abstract class AbstractDummyControllerEvseSingle<SELF extends AbstractDummyControllerEvseSingle<?>>
		extends AbstractDummyOpenemsComponent<SELF> implements ControllerEvseSingle {

	private final DummyChargeSessionManager chargeSessionManager = new DummyChargeSessionManager(createDummyClock());
	private final DummyClusterCommandsImpl clusterCommands = new DummyClusterCommandsImpl();
	private Params params = null;

	protected AbstractDummyControllerEvseSingle(String id,
			io.openems.edge.common.channel.ChannelId[] firstInitialChannelIds,
			io.openems.edge.common.channel.ChannelId[]... furtherInitialChannelIds) {
		super(id, firstInitialChannelIds, furtherInitialChannelIds);
	}

	@Override
	public Params getParams() {
		return this.params;
	}

	@Override
	public EvseUserEventManager getUserEventManager() {
		return null;
	}

	@Override
	public ChargeSessionManager getChargeSessionManager() {
		return this.chargeSessionManager;
	}

	@Override
	public ClusterCommands getCommandsForCluster() {
		return this.clusterCommands;
	}

	/**
	 * Set {@link Params}.
	 *
	 * @param params the {@link Params}
	 * @return myself
	 */
	public SELF withParams(Params params) {
		this.params = params;
		this.chargeSessionManager.setChargeSession(params.chargeSession());
		return this.self();
	}

	@Override
	public String toString() {
		return toStringHelper(this) //
				.add("id", this.id()) //
				.toString();
	}

	private class DummyClusterCommandsImpl implements ClusterCommands {

		@Override
		public int increaseChargeSessionEnergy() {
			return 0;
		}
	}
}
