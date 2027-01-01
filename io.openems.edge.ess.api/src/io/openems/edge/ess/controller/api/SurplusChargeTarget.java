package io.openems.edge.ess.controller.api;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.openems.edge.energy.api.handler.Fitness;
import io.openems.edge.energy.api.simulation.EnergyFlow;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.GlobalScheduleContext;

/**
 * Immutable surplus charging targets and remaining forecast charging
 * opportunities.
 *
 * @param targetTimeByDay            the daily charging target times
 * @param evaluationPeriodIndex      the period scored by the surplus fill
 *                                   objective
 * @param futureSurplusQuarterCounts the subsequent surplus quarters until the
 *                                   daily target
 */
public record SurplusChargeTarget(//
		Map<LocalDate, LocalTime> targetTimeByDay, //
		int evaluationPeriodIndex, //
		Map<LocalDateTime, Integer> futureSurplusQuarterCounts) {

	public SurplusChargeTarget {
		targetTimeByDay = Map.copyOf(targetTimeByDay);
		futureSurplusQuarterCounts = Map.copyOf(futureSurplusQuarterCounts);
	}

	private static final double REMAINING_SURPLUS_FRACTION = 0.10;
	private static final double MINIMUM_CHARGE_RATE = 0.081;
	private static final Fitness.CustomConstraint ENERGY_MISSING = new Fitness.CustomConstraint(//
			"targetTimeEnergyMissing", //
			Fitness.CustomConstraint.Position.AFTER_GRID_BUY_COST_SCORE, //
			Fitness.CustomConstraint.Direction.LOWER_IS_BETTER);

	static SurplusChargeTarget from(GlobalOptimizationContext goc) {
		final var quartersByDay = getQuartersByDay(goc);
		final var targetTimes = calculateTargetTimes(goc, quartersByDay);
		final var futureSurplusQuarterCounts = new HashMap<LocalDateTime, Integer>();
		for (var entry : quartersByDay.entrySet()) {
			final var targetTime = targetTimes.get(entry.getKey());
			if (targetTime == null) {
				continue;
			}
			int futureCount = 0;
			for (var quarter : entry.getValue().reversed()) {
				if (quarter.time().isAfter(targetTime)) {
					continue;
				}
				futureSurplusQuarterCounts.put(entry.getKey().atTime(quarter.time()), futureCount);
				if (quarter.surplusEnergy() > 0) {
					futureCount++;
				}
			}
		}
		final var lastDay = goc.periods().stream()//
				.map(p -> p.time().toLocalDate())//
				.max(Comparator.naturalOrder())//
				.orElse(null);
		final int evaluationPeriodIndex = goc.periods().stream()//
				.filter(p -> p.time().toLocalDate().equals(lastDay))//
				.filter(p -> {
					final var targetTime = targetTimes.get(lastDay);
					if (targetTime == null) {
						return false;
					}
					final var target = lastDay.atTime(targetTime);
					final var start = p.time().toLocalDateTime();
					return !target.isBefore(start) && target.isBefore(start.plus(p.duration().duration));
				})//
				.mapToInt(GlobalOptimizationContext.Period::index)//
				.findFirst()//
				.orElse(-1);
		return new SurplusChargeTarget(Map.copyOf(targetTimes), evaluationPeriodIndex,
				Map.copyOf(futureSurplusQuarterCounts));
	}

	private static Map<LocalDate, List<QuarterlySurplus>> getQuartersByDay(GlobalOptimizationContext goc) {
		return goc.periods().stream()//
				.filter(p -> p.data().consumption().isPresent())//
				.collect(Collectors.groupingBy(p -> p.time().toLocalDate()))//
				.entrySet().stream()//
				.collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().stream()//
						.flatMap(SurplusChargeTarget::toQuarterlySurplus)//
						.toList()));
	}

	private static Map<LocalDate, LocalTime> calculateTargetTimes(GlobalOptimizationContext goc,
			Map<LocalDate, List<QuarterlySurplus>> quartersByDay) {
		final int energyBuffer = (int) Math.round(goc.ess().totalEnergy() * REMAINING_SURPLUS_FRACTION);
		final var targetTimes = new HashMap<LocalDate, LocalTime>();
		for (var entry : quartersByDay.entrySet()) {
			int tailingSurplus = 0;
			for (var quarter : entry.getValue().reversed()) {
				if (quarter.surplusEnergy() <= 0) {
					continue;
				}
				tailingSurplus += quarter.surplusEnergy();
				if (tailingSurplus >= energyBuffer) {
					targetTimes.put(entry.getKey(), quarter.time());
					break;
				}
			}
		}
		return targetTimes;
	}

	/**
	 * Calculates the charge power needed over the remaining surplus opportunities.
	 *
	 * @param now           the current time
	 * @param capacity      the ESS capacity in Wh
	 * @param currentEnergy the current ESS energy in Wh
	 * @return the charge power in W, or null if charging is no longer limited
	 */
	public Integer chargePowerLimit(LocalDateTime now, int capacity, int currentEnergy) {
		final var quarter = now.withMinute(now.getMinute() / 15 * 15).withSecond(0).withNano(0);
		final var futureCount = this.futureSurplusQuarterCounts.get(quarter);
		if (futureCount == null || futureCount <= 0 || currentEnergy >= capacity) {
			return null;
		}
		final long seconds = Duration.between(now, quarter.plusMinutes(15)).toSeconds() + futureCount * 900L;
		final int chargePower = (int) Math.ceil((capacity - currentEnergy) * 3600.0 / seconds);
		return chargePower < Math.ceil(capacity * MINIMUM_CHARGE_RATE) ? 0 : chargePower;
	}

	private static Stream<QuarterlySurplus> toQuarterlySurplus(GlobalOptimizationContext.Period period) {
		final var time = period.time().toLocalTime();
		final int surplus = period.data().production() - period.data().consumption().orElseThrow().actual();
		return switch (period.duration()) {
		case QUARTER -> Stream.of(new QuarterlySurplus(time, surplus));
		case HOUR -> IntStream.range(0, 4)//
				.mapToObj(i -> new QuarterlySurplus(time.plusMinutes(15L * i), (int) Math.round(surplus / 4.0)));
		};
	}

	private record QuarterlySurplus(LocalTime time, int surplusEnergy) {
	}

	/**
	 * Scores missing energy at the last forecast day's target time.
	 *
	 * @param period  the simulated period
	 * @param gsc     the global schedule context
	 * @param ef      the resulting energy flow
	 * @param fitness the fitness builder
	 */
	public void evaluate(GlobalOptimizationContext.Period period, GlobalScheduleContext gsc, EnergyFlow ef,
			Fitness.Builder fitness) {
		if (period.index() != this.evaluationPeriodIndex) {
			return;
		}
		final int energyAfterPeriod = gsc.ess.getInitialEnergy() - ef.getEss();
		fitness.addCustomConstraint(ENERGY_MISSING, Math.max(0, gsc.goc.ess().totalEnergy() - energyAfterPeriod));
	}
}
