package io.openems.edge.evse.chargepoint.keba.udp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import io.openems.edge.evse.chargepoint.keba.udp.core.Report;

class ReadWorkerTest {

	private static final LocalDateTime reference = LocalDateTime.of(2025, 8, 14, 15, 30, 0);

	@Test
	void testAllReportsDue() {
		LocalDateTime lastReport1 = LocalDateTime.MIN;
		LocalDateTime lastReport2 = LocalDateTime.MIN;
		LocalDateTime lastReport3 = LocalDateTime.MIN;

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(0, result);
	}

	@Test
	void testNoReportsDue() {
		LocalDateTime lastReport1 = reference.minusSeconds(5);
		LocalDateTime lastReport2 = reference.minusSeconds(5);
		LocalDateTime lastReport3 = reference.minusSeconds(5);

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(5000, result);
	}

	@Test
	void testOneReportDue() {
		LocalDateTime lastReport1 = reference.minusHours(1);
		LocalDateTime lastReport2 = reference.minusSeconds(1);
		LocalDateTime lastReport3 = reference.minusSeconds(1);

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(0, result);
	}

	@Test
	void testReportsInFuture() {
		LocalDateTime lastReport1 = reference.plusSeconds(5);
		LocalDateTime lastReport2 = reference.plusSeconds(5);
		LocalDateTime lastReport3 = reference.plusSeconds(5);

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(15000, result);
	}

	@Test
	void testReportsFarInFuture() {
		LocalDateTime lastReport1 = LocalDateTime.MAX;
		LocalDateTime lastReport2 = LocalDateTime.MAX;
		LocalDateTime lastReport3 = LocalDateTime.MAX;

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(0, result);
	}

	@Test
	void testEdgeCaseReportNearreference() {
		LocalDateTime lastReport1 = reference.minusSeconds(Report.REPORT1.getRequestSeconds() - 1);
		LocalDateTime lastReport2 = reference.minusSeconds(Report.REPORT2.getRequestSeconds() - 1);
		LocalDateTime lastReport3 = reference.minusSeconds(Report.REPORT3.getRequestSeconds() - 1);

		int result = ReadWorker.getCycleTimeLogic(lastReport1, lastReport2, lastReport3, reference);
		assertEquals(1000, result);
	}
}