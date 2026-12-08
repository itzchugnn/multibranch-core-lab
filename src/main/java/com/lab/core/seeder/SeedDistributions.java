package com.lab.core.seeder;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Random;

/**
 * Realistic deterministic distributions for branch traffic tiers, weekend surge, and branch-local
 * peak hours (17:00-20:00). All timestamps are converted to UTC before writing to SQL Server.
 */
final class SeedDistributions {

  static final int VIETNAM_UTC_OFFSET_MINUTES = 420;
  static final String DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh";

  private static final DateTimeFormatter FMT_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter FMT_DT0 =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter FMT_DT3 =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

  private SeedDistributions() {}

  /**
   * Samples branch_id in 1..20 using realistic tier skew: 1..4 FLAGSHIP (~40%), 5..14 STANDARD
   * (~45%), 15..20 COMPACT (~15%).
   */
  static short sampleBranchId(Random rng) {
    int roll = rng.nextInt(100);
    if (roll < 40) {
      return (short) (1 + rng.nextInt(4));
    }
    if (roll < 85) {
      return (short) (5 + rng.nextInt(10));
    }
    return (short) (15 + rng.nextInt(6));
  }

  /**
   * Samples a branch-local hour in 06..21 with realistic gym/studio peak distribution: morning
   * 06-08 (~20%), midday 09-16 (~25%), evening peak 17-19 (~45%), late evening 20-21 (~10%).
   */
  static int sampleLocalCheckInHour(Random rng) {
    int roll = rng.nextInt(100);
    if (roll < 45) {
      return 17 + rng.nextInt(3);
    }
    if (roll < 65) {
      return 6 + rng.nextInt(3);
    }
    if (roll < 90) {
      return 9 + rng.nextInt(8);
    }
    return 20 + rng.nextInt(2);
  }

  /** Samples a branch-local class start hour concentrated on morning and evening peaks. */
  static int sampleLocalSlotHour(Random rng) {
    int roll = rng.nextInt(100);
    if (roll < 48) {
      return 17 + rng.nextInt(4);
    }
    if (roll < 75) {
      return 6 + rng.nextInt(4);
    }
    return 10 + rng.nextInt(7);
  }

  /**
   * Samples a historical local date in [todayLocal - historyDays, todayLocal - 1] with weekend days
   * (Saturday/Sunday) weighted ~1.35x higher than weekdays.
   */
  static LocalDate sampleWeightedHistoricalLocalDate(
      Random rng, LocalDate todayLocal, int historyDays) {
    for (int attempt = 0; attempt < 8; attempt++) {
      int offset = 1 + rng.nextInt(historyDays);
      LocalDate candidate = todayLocal.minusDays(offset);
      DayOfWeek dow = candidate.getDayOfWeek();
      boolean weekend = dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
      // Accept weekends 100% of the time; accept weekdays 74% -> 1.0 / 0.74 ~= 1.35x weekend ratio
      if (weekend || rng.nextInt(100) < 74) {
        return candidate;
      }
    }
    return todayLocal.minusDays(1 + rng.nextInt(historyDays));
  }

  /** Converts a branch-local LocalDateTime (UTC+7) to UTC LocalDateTime. */
  static LocalDateTime localToUtc(LocalDateTime localDateTime) {
    return localDateTime.minusMinutes(VIETNAM_UTC_OFFSET_MINUTES);
  }

  /** Formats a UTC LocalDateTime for SQL Server DATETIME2(0) without JVM-timezone drift. */
  static String toSqlDateTime0(LocalDateTime utcDateTime) {
    return FMT_DT0.format(utcDateTime);
  }

  static String toSqlDateTime0(long utcEpochSeconds) {
    return FMT_DT0.format(LocalDateTime.ofEpochSecond(utcEpochSeconds, 0, ZoneOffset.UTC));
  }

  /** Formats a UTC LocalDateTime for SQL Server DATETIME2(3) without JVM-timezone drift. */
  static String toSqlDateTime3(LocalDateTime utcDateTime) {
    return FMT_DT3.format(utcDateTime);
  }

  static String toSqlDateTime3(long utcEpochSeconds) {
    return FMT_DT3.format(LocalDateTime.ofEpochSecond(utcEpochSeconds, 0, ZoneOffset.UTC));
  }

  static String toSqlDate(LocalDate localDate) {
    return FMT_DATE.format(localDate);
  }

  /** Rounds VND price to the nearest 1,000 with scale 2. */
  static BigDecimal vnd(long amount) {
    long rounded = Math.round(amount / 1_000.0) * 1_000L;
    return BigDecimal.valueOf(rounded).setScale(2);
  }
}
