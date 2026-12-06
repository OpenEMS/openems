package io.openems.edge.fronius.pvinverter;

import static io.openems.edge.common.type.Phase.SingleOrAllPhase.ALL;
import static io.openems.edge.common.type.Phase.SingleOrAllPhase.L1;
import static io.openems.edge.common.type.Phase.SingleOrAllPhase.L2;
import static io.openems.edge.common.type.Phase.SingleOrAllPhase.L3;

import org.junit.jupiter.api.Test;

import io.openems.edge.bridge.modbus.sunspec.pvinverter.SunSpecPvInverter;
import io.openems.edge.bridge.modbus.test.DummyModbusBridge;
import io.openems.edge.common.test.AbstractComponentTest.TestCase;
import io.openems.edge.common.test.ComponentTest;
import io.openems.edge.common.type.Phase.SingleOrAllPhase;
import io.openems.edge.meter.api.ElectricityMeter;

public class PvInverterFroniusImplTest {

	private static final String PV_INVERTER_ID = "pvInverter0";
	private static final String MODBUS_ID = "modbus0";

	/** Active power of the simulated single-phase inverter in [W]. */
	private static final int POWER = 1500;

	@Test
	void test() throws Exception {
		new ComponentTest(new PvInverterFroniusImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID)) //
				.activate(MyConfig.create() //
						.setId(PV_INVERTER_ID) //
						.setReadOnly(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(1) //
						.setPhase(ALL) //
						.build()) //
				.next(new TestCase()) //
				.deactivate();
	}

	/**
	 * Single-phase inverter (SunSpec model 111) configured with phase ALL: the
	 * warning is raised and the power falls back to L1 (previous behaviour).
	 */
	@Test
	void testSinglePhaseInverterWithPhaseAll() throws Exception {
		prepareSinglePhaseTest(ALL) //
				.next(new TestCase() //
						.output(SunSpecPvInverter.ChannelId.WRONG_PHASE_CONFIGURED, true) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L1, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L2, null) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L3, null)) //
				.deactivate();
	}

	@Test
	void testSinglePhaseInverterOnL1() throws Exception {
		prepareSinglePhaseTest(L1) //
				.next(new TestCase() //
						.output(SunSpecPvInverter.ChannelId.WRONG_PHASE_CONFIGURED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L1, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L2, null) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L3, null)) //
				.deactivate();
	}

	@Test
	void testSinglePhaseInverterOnL2() throws Exception {
		prepareSinglePhaseTest(L2) //
				.next(new TestCase() //
						.output(SunSpecPvInverter.ChannelId.WRONG_PHASE_CONFIGURED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L1, null) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L2, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L3, null)) //
				.deactivate();
	}

	@Test
	void testSinglePhaseInverterOnL3() throws Exception {
		prepareSinglePhaseTest(L3) //
				.next(new TestCase() //
						.output(SunSpecPvInverter.ChannelId.WRONG_PHASE_CONFIGURED, false) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER, POWER) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L1, null) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L2, null) //
						.output(ElectricityMeter.ChannelId.ACTIVE_POWER_L3, POWER)) //
				.deactivate();
	}

	/**
	 * Prepares a {@link ComponentTest} with a simulated single-phase Fronius
	 * inverter (e.g. Primo GEN24) using the SunSpec float register map: Common
	 * model 1 at 40002 and Inverter (Single Phase) FLOAT model 111 at 40070.
	 *
	 * @param phase the configured phase
	 * @return the {@link ComponentTest} after SunSpec initialization
	 * @throws Exception on error
	 */
	private static ComponentTest prepareSinglePhaseTest(SingleOrAllPhase phase) throws Exception {
		final var nan = Float.NaN; // SunSpec: not implemented
		return new ComponentTest(new PvInverterFroniusImpl()) //
				.addReference("setModbus", new DummyModbusBridge(MODBUS_ID) //
						.withRegisters(40000, 0x5375, 0x6e53) // isSunSpec
						.withRegisters(40002, 1, 66) // Block 1
						.withRegisters(40004, //
								/* MN */ 0x4672, 0x6F6E, 0x6975, 0x7300, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, //
								/* MD */ 66, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, //
								/* OPT */ 67, 0, 0, 0, 0, 0, 0, 0, //
								/* VR */ 68, 0, 0, 0, 0, 0, 0, 0, //
								/* SN */ 69, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, //
								/* DA */ 1, //
								/* PAD */ 0) //
						.withRegisters(40070, 111, 60) // Block 111
						.withRegistersFloat32(40072, //
								/* A */ 6.5F, /* APH_A,B,C */ 6.5F, nan, nan, //
								/* P_P_VPH_A_B,B_C,C_A */ nan, nan, nan, //
								/* PH_VPH_A,B,C */ 230F, nan, nan, //
								/* W */ POWER, /* HZ */ 50F, /* VA */ POWER, /* V_AR */ 0F, /* PF */ 1F, //
								/* WH */ 1234567F, /* DCA */ nan, /* DCV */ nan, /* DCW */ nan, //
								/* TMP_CAB,SNK,TRNS,OT */ 35F, nan, nan, nan) //
						.withRegisters(40118, //
								/* ST */ 4, /* ST_VND */ 0xFFFF, //
								/* EVT1 */ 0, 0, /* EVT2 */ 0, 0, //
								/* EVT_VND1..4 */ 0, 0, 0, 0, 0, 0, 0, 0) //
						.withRegisters(40132, 0xFFFF, 0x0000)) // END_OF_MAP
				.activate(MyConfig.create() //
						.setId(PV_INVERTER_ID) //
						.setReadOnly(true) //
						.setModbusId(MODBUS_ID) //
						.setModbusUnitId(1) //
						.setPhase(phase) //
						.build()) //
				.next(new TestCase(), 100);
	}
}
