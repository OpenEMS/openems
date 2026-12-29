package io.openems.edge.core.cycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.openems.edge.common.channel.StateChannel;
import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyEventAdmin;
import io.openems.edge.controller.test.DummyController;
import io.openems.edge.scheduler.api.Scheduler;
import io.openems.edge.scheduler.api.test.DummyScheduler;

class CycleWorkerTest {

	private static class TestScheduler extends DummyScheduler {
		TestScheduler() {
			super("scheduler0");
			this.addChannel(Scheduler.ChannelId.CONTROLLER_IS_MISSING);
		}
	}

	@ParameterizedTest
	@EnumSource(CycleLogVerbosity.class)
	void reportsControllerFailureUntilRecovery(CycleLogVerbosity verbosity) {
		var first = new DummyController("ctrl0").setRunCallback(() -> {
			throw new IllegalArgumentException("Invalid setpoint");
		});
		var runs = new AtomicInteger();
		var second = new DummyController("ctrl1").setRunCallback(runs::incrementAndGet);
		var cycle = new CycleImpl() {
			@Override
			public CycleLogVerbosity getLogVerbosity() {
				return verbosity;
			}
		};
		cycle.componentManager = new DummyComponentManager().addComponent(first).addComponent(second);
		cycle.eventAdmin = new DummyEventAdmin();
		cycle.sumComponent = new DummySum();
		var scheduler = new TestScheduler().setControllers(first.id(), second.id());
		cycle.addScheduler(scheduler);
		var worker = new CycleWorker(cycle);
		final StateChannel controllerIsMissingChannel = scheduler.channel(Scheduler.ChannelId.CONTROLLER_IS_MISSING);

		for (int i = 1; i <= 2; i++) {
			worker.forever();

			assertTrue(first.getRunFailedChannel().getNextValue().get());
			assertFalse(second.getRunFailedChannel().getNextValue().get());
			assertFalse(controllerIsMissingChannel.getNextValue().get());
			assertEquals(i, runs.get());
		}

		first.setRunCallback(() -> {
			// Recovered
		});
		worker.forever();

		assertFalse(first.getRunFailedChannel().getNextValue().get());
		assertEquals(3, runs.get());
	}
}
