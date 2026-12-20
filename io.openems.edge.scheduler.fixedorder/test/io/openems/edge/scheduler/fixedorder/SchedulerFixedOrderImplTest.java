package io.openems.edge.scheduler.fixedorder;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.controller.test.DummyController;
import io.openems.edge.scheduler.api.Scheduler;

class SchedulerFixedOrderImplTest {

	private static final String SCHEDULER_ID = "scheduler0";

	private static final String CTRL0_ID = "ctrl0";
	private static final String CTRL1_ID = "ctrl1";
	private static final String CTRL2_ID = "ctrl2";
	private static final String CTRL3_ID = "ctrl3";
	private static final String CTRL4_ID = "ctrl4";

	@Test
	void test() throws Exception {
		final SchedulerFixedOrder sut = new SchedulerFixedOrderImpl();
		var test = new ComponentTest(sut) //
				.addComponent(new DummyController(CTRL0_ID)) //
				.addComponent(new DummyController(CTRL1_ID)) //
				.addComponent(new DummyController(CTRL2_ID)) //
				.addComponent(new DummyController(CTRL3_ID)) //
				.addComponent(new DummyController(CTRL4_ID)) //
				.activate(MyConfig.create() //
						.setId(SCHEDULER_ID) //
						.setControllersIds(CTRL3_ID, CTRL1_ID) //
						.build()) //
				.next(new TestCase()); //
		assertEquals(//
				List.of(CTRL3_ID, CTRL1_ID), //
				getControllerIds(sut));
		test.deactivate();
	}

	@Test
	public void testConfigChangeDuringIteration() throws Exception {
		var scheduler = new SchedulerFixedOrderImpl();
		var test = new ComponentTest(scheduler) //
				.activate(MyConfig.create() //
						.setId(SCHEDULER_ID) //
						.setControllersIds(CTRL0_ID, CTRL1_ID) //
						.build());
		try {
			var cycle = scheduler.getControllers().iterator();
			assertEquals(CTRL0_ID, cycle.next());

			test.modified(MyConfig.create() //
					.setId(SCHEDULER_ID) //
					.setControllersIds(CTRL2_ID) //
					.build());

			assertEquals(CTRL1_ID, cycle.next());
			assertEquals(List.of(CTRL2_ID), getControllerIds(scheduler));
		} finally {
			test.deactivate();
		}
	}

	private static List<String> getControllerIds(Scheduler scheduler) throws OpenemsNamedException {
		return scheduler.getControllers().stream() //
				.collect(Collectors.toList());
	}

}
