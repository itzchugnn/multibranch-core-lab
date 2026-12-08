package com.lab.core.seeder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Compact primitive-array state shared across seeding stages so downstream tables reference valid
 * foreign keys with zero DB round-trips and low heap overhead (<60 MB even for FULL ~4.8M rows).
 */
final class SeedContext {

  final SeedProfile profile;
  final LocalDateTime referenceNowUtc;
  final LocalDate todayLocal;

  // Package metadata (1-based index 1..50)
  final String[] packageCategory;
  final boolean[] packageIsTimeBased;
  final short[] packageTotalSessions;
  final short[] packageDurationDays;
  final BigDecimal[] packageListPrice;

  // Member metadata (1-based index 1..memberCount)
  final short[] memberHomeBranch;

  // Staff IDs per branch for ScheduleSlots assignment
  final int[][] branchInstructors;

  // Subscription metadata (1-based index 1..subCount)
  final int[] subMemberId;
  final short[] subPackageId;
  final short[] subBranchId;
  final int[] subStartEpochDay;
  final long[] memberPrimarySubId;

  // ScheduleSlot pre-allocated booking plan (0-based index 0..slotCount-1)
  final short[] slotBranchId;
  final byte[] slotCategoryIndex;
  final long[] slotStartEpochSec;
  final short[] slotMaxCapacity;
  final short[] slotActiveBooked;
  final short[] slotCanceledCount;
  final boolean[] slotIsPast;

  // Subset of ATTENDED bookings captured for 1-to-1 CheckInLogs(checkin_type='BOOKING') links
  final int bookingCheckInTarget;
  final long[] attendedBookingId;
  final int[] attendedMemberId;
  final short[] attendedBranchId;
  final long[] attendedSubId;
  final long[] attendedSlotStartSec;
  int attendedCapturedCount;

  SeedContext(SeedProfile profile, LocalDateTime referenceNowUtc) {
    this.profile = profile;
    this.referenceNowUtc = referenceNowUtc;
    this.todayLocal =
        referenceNowUtc.plusMinutes(SeedDistributions.VIETNAM_UTC_OFFSET_MINUTES).toLocalDate();

    int pkgCount = profile.packages();
    this.packageCategory = new String[pkgCount + 1];
    this.packageIsTimeBased = new boolean[pkgCount + 1];
    this.packageTotalSessions = new short[pkgCount + 1];
    this.packageDurationDays = new short[pkgCount + 1];
    this.packageListPrice = new BigDecimal[pkgCount + 1];

    this.memberHomeBranch = new short[profile.members() + 1];
    this.branchInstructors = new int[profile.branches() + 1][];

    int subCount = profile.subscriptions();
    this.subMemberId = new int[subCount + 1];
    this.subPackageId = new short[subCount + 1];
    this.subBranchId = new short[subCount + 1];
    this.subStartEpochDay = new int[subCount + 1];
    this.memberPrimarySubId = new long[profile.members() + 1];

    int slotCount = profile.scheduleSlots();
    this.slotBranchId = new short[slotCount];
    this.slotCategoryIndex = new byte[slotCount];
    this.slotStartEpochSec = new long[slotCount];
    this.slotMaxCapacity = new short[slotCount];
    this.slotActiveBooked = new short[slotCount];
    this.slotCanceledCount = new short[slotCount];
    this.slotIsPast = new boolean[slotCount];

    this.bookingCheckInTarget = Math.min(profile.checkIns() * 12 / 100, profile.bookings() / 3);
    this.attendedBookingId = new long[bookingCheckInTarget];
    this.attendedMemberId = new int[bookingCheckInTarget];
    this.attendedBranchId = new short[bookingCheckInTarget];
    this.attendedSubId = new long[bookingCheckInTarget];
    this.attendedSlotStartSec = new long[bookingCheckInTarget];
  }
}
