package com.lab.core.seeder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Unit tests validating deterministic distributions and UTC conversion in the Phase 1 seeder. */
class SeedDistributionsTest {

  @Test
  void branchSamplingShouldFollowFlagshipStandardCompactTiers() {
    Random rng = new Random(20260401L);
    int flagship = 0;
    int standard = 0;
    int compact = 0;
    int samples = 20_000;

    for (int i = 0; i < samples; i++) {
      short branchId = SeedDistributions.sampleBranchId(rng);
      if (branchId <= 4) {
        flagship++;
      } else if (branchId <= 14) {
        standard++;
      } else {
        compact++;
      }
    }

    assertThat((double) flagship / samples).isBetween(0.38, 0.42);
    assertThat((double) standard / samples).isBetween(0.43, 0.47);
    assertThat((double) compact / samples).isBetween(0.13, 0.17);
  }

  @Test
  void localHourSamplingShouldConcentrateOnEveningPeak() {
    Random rng = new Random(20260401L);
    int eveningPeak = 0;
    int morningPeak = 0;
    int samples = 20_000;

    for (int i = 0; i < samples; i++) {
      int hour = SeedDistributions.sampleLocalCheckInHour(rng);
      assertThat(hour).isBetween(6, 21);
      if (hour >= 17 && hour <= 19) {
        eveningPeak++;
      } else if (hour >= 6 && hour <= 8) {
        morningPeak++;
      }
    }

    assertThat((double) eveningPeak / samples).isBetween(0.43, 0.47);
    assertThat((double) morningPeak / samples).isBetween(0.18, 0.22);
  }

  @Test
  void historicalDateSamplingShouldWeightWeekendsHigherThanWeekdays() {
    Random rng = new Random(20260401L);
    LocalDate today = LocalDate.of(2026, 4, 1);
    int weekend = 0;
    int weekday = 0;

    for (int i = 0; i < 20_000; i++) {
      LocalDate date = SeedDistributions.sampleWeightedHistoricalLocalDate(rng, today, 365);
      DayOfWeek dow = date.getDayOfWeek();
      if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
        weekend++;
      } else {
        weekday++;
      }
    }

    double weekendDailyAvg = weekend / 2.0;
    double weekdayDailyAvg = weekday / 5.0;
    assertThat(weekendDailyAvg / weekdayDailyAvg).isBetween(1.25, 1.45);
  }

  @Test
  void localToUtcShouldSubtractSevenHoursForHoChiMinhTimezone() {
    LocalDateTime localEvening = LocalDateTime.of(2026, 4, 1, 18, 30, 0);
    LocalDateTime utc = SeedDistributions.localToUtc(localEvening);
    assertThat(utc).isEqualTo(LocalDateTime.of(2026, 4, 1, 11, 30, 0));
  }
}
