package io.openems.edge.energy.api.simulation;

import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyBalancing;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyChargeGrid;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyDelayDischarge;
import static io.openems.edge.controller.ess.timeofusetariff.EnergyScheduler.applyDischargeGrid;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EnergyFlowTest {

	/*
	 * BALANCING
	 */

	@Test
	void testBalancingAndCharge() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 200, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 0, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		m.addManagedConsumption("ctrl0", 300);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(-2000, ef.getEss());
		assertEquals(0, ef.getGrid());
	}

	@Test
	void testBalancingAndAddConsumption() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 200, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 0, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		m.addManagedConsumption("ctrl0", 300);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(-2000, ef.getEss());
		assertEquals(0, ef.getGrid());
	}

	@Test
	void testBalancingAndChargeFull() {
		var m = new EnergyFlow.Model(//
				/* production */ 3000, //
				/* consumption */ 100, //
				/* essMaxCharge */ 2400, //
				/* essMaxDischarge */ 0, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(100, ef.getConsumption());
		assertEquals(3000, ef.getProduction());
		assertEquals(-2400, ef.getEss());
		assertEquals(-500, ef.getGrid());
	}

	@Test
	void testBalancingAndDischarge() {
		var m = new EnergyFlow.Model(//
				/* production */ 500, //
				/* consumption */ 2500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(2500, ef.getConsumption());
		assertEquals(500, ef.getProduction());
		assertEquals(2000, ef.getEss());
		assertEquals(0, ef.getGrid());
	}

	@Test
	void testBalancingAndDischargeEmpty() {
		var m = new EnergyFlow.Model(//
				/* production */ 500, //
				/* consumption */ 4500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 1800, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(4500, ef.getConsumption());
		assertEquals(500, ef.getProduction());
		assertEquals(1800, ef.getEss());
		assertEquals(2200, ef.getGrid());
	}

	@Test
	void testBalancingAndChargeMoreThanEssMaxEnergy() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 500, //
				/* essMaxCharge */ 900, //
				/* essMaxDischarge */ 900, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(-900, ef.getEss());
		assertEquals(-1100, ef.getGrid());
	}

	@Test
	void testBalancingAndDischargeAboveEssMaxEnergy() {
		var m = new EnergyFlow.Model(//
				/* production */ 500, //
				/* consumption */ 2500, //
				/* essMaxCharge */ 900, //
				/* essMaxDischarge */ 900, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(2500, ef.getConsumption());
		assertEquals(500, ef.getProduction());
		assertEquals(900, ef.getEss());
		assertEquals(1100, ef.getGrid());
	}

	@Test
	void testBalancingAndAboveGridMaxEnergy() {
		var m = new EnergyFlow.Model(//
				/* production */ 1000, //
				/* consumption */ 4900, //
				/* essMaxCharge */ 1600, //
				/* essMaxDischarge */ 2000, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyBalancing(m);
		var ef = m.solve();

		assertEquals(4900, ef.getConsumption());
		assertEquals(1000, ef.getProduction());
		assertEquals(2000, ef.getEss());
		assertEquals(1900, ef.getGrid());
	}

	/*
	 * DELAY DISCHARGE
	 */

	@Test
	void testDelayDischargeAndCharge() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 0, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyDelayDischarge(m);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(-2000, ef.getEss());
		assertEquals(0, ef.getGrid());
	}

	@Test
	void testDelayDischargeAndChargeFull() {
		var m = new EnergyFlow.Model(//
				/* production */ 3000, //
				/* consumption */ 100, //
				/* essMaxCharge */ 2400, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyDelayDischarge(m);
		var ef = m.solve();

		assertEquals(100, ef.getConsumption());
		assertEquals(3000, ef.getProduction());
		assertEquals(-2400, ef.getEss());
		assertEquals(-500, ef.getGrid());
	}

	@Test
	void testDelayDischargeAndWouldDischarge() {
		var m = new EnergyFlow.Model(//
				/* production */ 500, //
				/* consumption */ 2500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyDelayDischarge(m);
		var ef = m.solve();

		assertEquals(2500, ef.getConsumption());
		assertEquals(500, ef.getProduction());
		assertEquals(2000, ef.getGrid());
		assertEquals(0, ef.getEss());
	}

	/*
	 * CHARGE GRID
	 */

	@Test
	void testChargeGridAndCharge() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 0, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		applyChargeGrid(m, 2500);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(-4500, ef.getEss());
		assertEquals(2500, ef.getGrid());
	}

	@Test
	void testChargeGridAndChargeFull() {
		var m = new EnergyFlow.Model(//
				/* production */ 3000, //
				/* consumption */ 100, //
				/* essMaxCharge */ 3400, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 4000, //
				/* gridMaxSell */ 10000);
		// var consumption = m.finalizeConsumption();
		applyChargeGrid(m, 2500);
		var ef = m.solve();

		assertEquals(100, ef.getConsumption());
		assertEquals(3000, ef.getProduction());
		assertEquals(-3400, ef.getEss());
		assertEquals(500, ef.getGrid());
	}

	@Test
	void testChargeGridAndAboveGridMaxEnergy() {
		var m = new EnergyFlow.Model(//
				/* production */ 1000, //
				/* consumption */ 2000, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 1600, //
				/* gridMaxSell */ 10000);
		applyChargeGrid(m, 2500);
		var ef = m.solve();

		assertEquals(2000, ef.getConsumption());
		assertEquals(1000, ef.getProduction());
		assertEquals(-600, ef.getEss());
		assertEquals(1600, ef.getGrid());
	}

	@Test
	void testChargeGridAndAboveGridMaxEnergy2() {
		var m = new EnergyFlow.Model(//
				/* production */ 0, //
				/* consumption */ 7000, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 5000, //
				/* gridMaxSell */ 10000);
		var actualGridMaxBuy = m.setGridLessOrEquals(1000 /* gridBuySoftLimit */);
		assertEquals(2000, actualGridMaxBuy);

		applyChargeGrid(m, 2500);
		var ef = m.solve();

		assertEquals(7000, ef.getConsumption());
		assertEquals(0, ef.getProduction());
		assertEquals(5000, ef.getEss());
		assertEquals(2000, ef.getGrid());
	}

	/*
	 * DISCHARGE GRID
	 */

	@Test
	void testDischargeGridAndCharge() {
		var m = new EnergyFlow.Model(//
				/* production */ 2500, //
				/* consumption */ 500, //
				/* essMaxCharge */ 5000, //
				/* essMaxDischarge */ 5000, //
				/* gridMaxBuy */ 1600, //
				/* gridMaxSell */ 10000);
		applyDischargeGrid(m, 2500);
		var ef = m.solve();

		assertEquals(500, ef.getConsumption());
		assertEquals(2500, ef.getProduction());
		assertEquals(2500, ef.getEss());
		assertEquals(-4500, ef.getGrid());
	}
}
