package io.openems.edge.core.cycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.openems.edge.common.sum.DummySum;
import io.openems.edge.common.test.DummyComponentManager;
import io.openems.edge.common.test.DummyEventAdmin;
import io.openems.edge.controller.test.DummyController;
import io.openems.edge.scheduler.api.test.DummyScheduler;

class CycleWorkerTest {

	private static void failureIsReported(CycleLogVerbosity verbosity) throws Exception {
		final var fails = new AtomicBoolean(false);
		final var runsAfterIt = new AtomicInteger(0);
		final var first = new DummyController("ctrl0").setRunCallback(() -> {
			if (fails.get()) {
				throw new IllegalStateException("on purpose");
			}
		});
		final var second = new DummyController("ctrl1").setRunCallback(runsAfterIt::incrementAndGet);

		final var cycle = new CycleImpl() {
			@Override
			public CycleLogVerbosity getLogVerbosity() {
				return verbosity;
			}
		};
		cycle.eventAdmin = new DummyEventAdmin();
		cycle.sumComponent = new DummySum();
		cycle.componentManager = new DummyComponentManager().addComponent(first).addComponent(second);
		cycle.addScheduler(new DummyScheduler("scheduler0").setControllers("ctrl0", "ctrl1"));
		final var sut = new CycleWorker(cycle);

		sut.forever();
		assertFalse(first.getRunFailedChannel().getNextValue().get());

		fails.set(true);
		sut.forever();
		assertTrue(first.getRunFailedChannel().getNextValue().get());
		assertFalse(second.getRunFailedChannel().getNextValue().get());
		assertEquals(2, runsAfterIt.get());

		fails.set(false);
		sut.forever();
		assertFalse(first.getRunFailedChannel().getNextValue().get());
	}

	@Test
	void aFailedControllerIsReported() throws Exception {
		failureIsReported(CycleLogVerbosity.NONE);
	}

	@Test
	void aFailedControllerIsReportedWhileMeasuring() throws Exception {
		failureIsReported(CycleLogVerbosity.CONTROLLERS);
	}
}
