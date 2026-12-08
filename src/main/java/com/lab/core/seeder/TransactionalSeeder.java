package com.lab.core.seeder;

import static com.lab.core.seeder.AbstractBulkDataStream.ColumnDef;

import com.microsoft.sqlserver.jdbc.SQLServerConnection;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.BitSet;
import java.util.List;
import java.util.Random;

/**
 * High-throughput streaming seeder for transactional and high-volume log tables:
 * MemberSubscriptions, ScheduleSlots, Bookings, CheckInLogs, and PaymentTransactions.
 */
final class TransactionalSeeder {

  private static final String[] SLOT_CATEGORIES = {"YOGA", "PILATES", "PT", "GYM"};
  private static final String[] PAYMENT_METHODS = {"CARD", "BANK_TRANSFER", "E_WALLET", "CASH"};
  private static final int MEMBER_STRIDE = 7919;

  private TransactionalSeeder() {}

  static void seedAll(SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize)
      throws SQLException {
    seedMemberSubscriptions(conn, ctx, rng, batchSize);
    planScheduleSlots(ctx, rng);
    seedScheduleSlots(conn, ctx, rng, batchSize);
    seedBookings(conn, ctx, rng, batchSize);
    seedCheckInLogs(conn, ctx, rng, batchSize);
    seedPaymentTransactions(conn, ctx, rng, batchSize);
  }

  private static void seedMemberSubscriptions(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int subCount = ctx.profile.subscriptions();
    int memberCount = ctx.profile.members();
    int pkgCount = ctx.profile.packages();
    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("subscription_id", Types.BIGINT),
            ColumnDef.of("member_id", Types.INTEGER),
            ColumnDef.of("package_id", Types.SMALLINT),
            ColumnDef.of("purchased_branch_id", Types.SMALLINT),
            ColumnDef.sized("status", Types.VARCHAR, 16),
            ColumnDef.date("start_date"),
            ColumnDef.date("end_date"),
            ColumnDef.of("initial_sessions", Types.SMALLINT),
            ColumnDef.of("remaining_sessions", Types.SMALLINT),
            ColumnDef.of("version", Types.INTEGER),
            ColumnDef.datetime2("created_at", 3),
            ColumnDef.datetime2("updated_at", 3));

    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int id = 0;

          @Override
          public boolean next() {
            id++;
            return id <= subCount;
          }

          @Override
          public Object[] getRowData() {
            return buildSubscriptionRow(id, memberCount, pkgCount, ctx, rng);
          }
        };

    BulkCopyHelper.write(conn, "dbo.MemberSubscriptions", stream, batchSize, true);
  }

  private static Object[] buildSubscriptionRow(
      int id, int memberCount, int pkgCount, SeedContext ctx, Random rng) {
    int memberId = id <= memberCount ? id : 1 + rng.nextInt(memberCount);
    short pkgId = (short) (1 + rng.nextInt(pkgCount));
    short branchId = ctx.memberHomeBranch[memberId];
    boolean timeBased = ctx.packageIsTimeBased[pkgId];
    short initSessions = ctx.packageTotalSessions[pkgId];
    short durationDays = ctx.packageDurationDays[pkgId];

    String status = pickSubscriptionStatus(rng, timeBased);
    LocalDate startDate;
    LocalDate endDate;
    Short remaining;

    if ("ACTIVE".equals(status)) {
      boolean alertCandidate = rng.nextInt(100) < 20;
      int daysLeft =
          alertCandidate ? 1 + rng.nextInt(14) : 15 + rng.nextInt(Math.max(15, durationDays));
      endDate = ctx.todayLocal.plusDays(daysLeft);
      startDate = endDate.minusDays(durationDays);
      if (timeBased) {
        remaining = null;
      } else {
        int rem =
            alertCandidate
                ? 1 + rng.nextInt(Math.min(3, initSessions))
                : 1 + rng.nextInt(initSessions);
        remaining = (short) rem;
      }
    } else if ("EXPIRED".equals(status)) {
      endDate = ctx.todayLocal.minusDays(1 + rng.nextInt(270));
      startDate = endDate.minusDays(durationDays);
      remaining = timeBased ? null : (short) rng.nextInt(initSessions + 1);
    } else if ("DEPLETED".equals(status)) {
      startDate = ctx.todayLocal.minusDays(20 + rng.nextInt(300));
      endDate = startDate.plusDays(durationDays);
      remaining = (short) 0;
    } else {
      startDate = ctx.todayLocal.minusDays(10 + rng.nextInt(330));
      endDate = startDate.plusDays(durationDays);
      remaining = timeBased ? null : (short) rng.nextInt(initSessions + 1);
    }

    ctx.subMemberId[id] = memberId;
    ctx.subPackageId[id] = pkgId;
    ctx.subBranchId[id] = branchId;
    ctx.subStartEpochDay[id] = (int) startDate.toEpochDay();
    if (ctx.memberPrimarySubId[memberId] == 0L || "ACTIVE".equals(status)) {
      ctx.memberPrimarySubId[memberId] = id;
    }

    LocalDateTime createdUtc =
        SeedDistributions.localToUtc(startDate.atTime(8 + rng.nextInt(12), rng.nextInt(60)));
    String ts = SeedDistributions.toSqlDateTime3(createdUtc);
    return new Object[] {
      (long) id,
      memberId,
      pkgId,
      branchId,
      status,
      SeedDistributions.toSqlDate(startDate),
      SeedDistributions.toSqlDate(endDate),
      timeBased ? null : initSessions,
      remaining,
      0,
      ts,
      ts
    };
  }

  private static String pickSubscriptionStatus(Random rng, boolean timeBased) {
    int roll = rng.nextInt(100);
    if (roll < 35) {
      return "ACTIVE";
    }
    if (roll < 75) {
      return "EXPIRED";
    }
    if (roll < 95) {
      return timeBased ? "EXPIRED" : "DEPLETED";
    }
    return "CANCELED";
  }

  private static void planScheduleSlots(SeedContext ctx, Random rng) {
    int slotCount = ctx.profile.scheduleSlots();
    int totalTargetBookings = ctx.profile.bookings();
    int activeTarget = (int) Math.round(totalTargetBookings * 0.88);
    int canceledTarget = totalTargetBookings - activeTarget;

    long totalCapacity = 0L;
    for (int s = 0; s < slotCount; s++) {
      ctx.slotBranchId[s] = SeedDistributions.sampleBranchId(rng);
      byte catIdx = (byte) rng.nextInt(SLOT_CATEGORIES.length);
      ctx.slotCategoryIndex[s] = catIdx;
      boolean isPast = rng.nextInt(100) < 92;
      ctx.slotIsPast[s] = isPast;

      LocalDate localDate =
          isPast
              ? SeedDistributions.sampleWeightedHistoricalLocalDate(rng, ctx.todayLocal, 365)
              : ctx.todayLocal.plusDays(1 + rng.nextInt(30));
      int localHour = SeedDistributions.sampleLocalSlotHour(rng);
      LocalDateTime utcStart = SeedDistributions.localToUtc(localDate.atTime(localHour, 0));
      ctx.slotStartEpochSec[s] = utcStart.toEpochSecond(ZoneOffset.UTC);

      short maxCap = resolveSlotCapacity(catIdx, rng);
      ctx.slotMaxCapacity[s] = maxCap;
      totalCapacity += maxCap;
    }

    allocateBookingCounts(ctx, rng, activeTarget, canceledTarget, totalCapacity);
  }

  private static void allocateBookingCounts(
      SeedContext ctx, Random rng, int activeTarget, int canceledTarget, long totalCapacity) {
    int slotCount = ctx.profile.scheduleSlots();
    double fillRatio = Math.min(0.95, (double) activeTarget / Math.max(1L, totalCapacity));
    int allocatedActive = 0;

    for (int s = 0; s < slotCount; s++) {
      short maxCap = ctx.slotMaxCapacity[s];
      double jitter =
          ctx.slotIsPast[s] ? (0.65 + rng.nextDouble() * 0.65) : (0.35 + rng.nextDouble() * 0.55);
      int desired = (int) Math.round(maxCap * fillRatio * jitter);
      desired = Math.max(0, Math.min(maxCap, desired));
      ctx.slotActiveBooked[s] = (short) desired;
      allocatedActive += desired;
    }

    int cursor = 0;
    while (allocatedActive < activeTarget) {
      int s = cursor % slotCount;
      if (ctx.slotActiveBooked[s] < ctx.slotMaxCapacity[s]) {
        ctx.slotActiveBooked[s]++;
        allocatedActive++;
      }
      cursor++;
    }
    while (allocatedActive > activeTarget) {
      int s = cursor % slotCount;
      if (ctx.slotActiveBooked[s] > 0) {
        ctx.slotActiveBooked[s]--;
        allocatedActive--;
      }
      cursor++;
    }

    int allocatedCanceled = 0;
    while (allocatedCanceled < canceledTarget) {
      int s = rng.nextInt(slotCount);
      if (ctx.slotCanceledCount[s] < 4) {
        ctx.slotCanceledCount[s]++;
        allocatedCanceled++;
      }
    }
  }

  private static short resolveSlotCapacity(byte catIdx, Random rng) {
    if (catIdx == 2) {
      return 1; // PT_ONE_ON_ONE
    }
    if (catIdx == 1) {
      return (short) (6 + rng.nextInt(3) * 2); // PILATES SMALL_GROUP: 6, 8, 10
    }
    short[] groupCaps = {15, 20, 25};
    return groupCaps[rng.nextInt(groupCaps.length)];
  }

  private static void seedScheduleSlots(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int slotCount = ctx.profile.scheduleSlots();
    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("slot_id", Types.BIGINT),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.of("staff_id", Types.INTEGER),
            ColumnDef.sized("service_category", Types.VARCHAR, 16),
            ColumnDef.sized("slot_type", Types.VARCHAR, 16),
            ColumnDef.sized("title", Types.NVARCHAR, 100),
            ColumnDef.datetime2("start_time", 0),
            ColumnDef.datetime2("end_time", 0),
            ColumnDef.of("max_capacity", Types.SMALLINT),
            ColumnDef.of("booked_count", Types.SMALLINT),
            ColumnDef.sized("status", Types.VARCHAR, 16),
            ColumnDef.of("version", Types.INTEGER),
            ColumnDef.datetime2("created_at", 3));

    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int idx = -1;

          @Override
          public boolean next() {
            idx++;
            return idx < slotCount;
          }

          @Override
          public Object[] getRowData() {
            short branchId = ctx.slotBranchId[idx];
            int[] instructors = ctx.branchInstructors[branchId];
            Integer staffId =
                instructors.length == 0 ? null : instructors[rng.nextInt(instructors.length)];
            byte catIdx = ctx.slotCategoryIndex[idx];
            String category = SLOT_CATEGORIES[catIdx];
            String slotType =
                catIdx == 2 ? "PT_ONE_ON_ONE" : (catIdx == 1 ? "SMALL_GROUP" : "GROUP_CLASS");
            long startSec = ctx.slotStartEpochSec[idx];
            short maxCap = ctx.slotMaxCapacity[idx];
            short booked = ctx.slotActiveBooked[idx];
            String status =
                ctx.slotIsPast[idx] ? "COMPLETED" : (booked == maxCap ? "FULL" : "OPEN");

            return new Object[] {
              (long) (idx + 1),
              branchId,
              staffId,
              category,
              slotType,
              String.format("%s Session #%06d", category, idx + 1),
              SeedDistributions.toSqlDateTime0(startSec),
              SeedDistributions.toSqlDateTime0(startSec + 3_600L),
              maxCap,
              booked,
              status,
              0,
              SeedDistributions.toSqlDateTime3(startSec - 14L * 86_400L)
            };
          }
        };

    BulkCopyHelper.write(conn, "dbo.ScheduleSlots", stream, batchSize, true);
  }

  private static void seedBookings(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int slotCount = ctx.profile.scheduleSlots();
    int memberCount = ctx.profile.members();
    // Spread captured ATTENDED bookings evenly across the entire dataset
    int estimatedAttended = Math.max(1, (int) (ctx.profile.bookings() * 0.68));
    int captureStep = Math.max(1, estimatedAttended / Math.max(1, ctx.bookingCheckInTarget));

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("booking_id", Types.BIGINT),
            ColumnDef.of("slot_id", Types.BIGINT),
            ColumnDef.of("member_id", Types.INTEGER),
            ColumnDef.of("subscription_id", Types.BIGINT),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.sized("status", Types.VARCHAR, 16),
            ColumnDef.of("session_deducted", Types.BIT),
            ColumnDef.of("refunded", Types.BIT),
            ColumnDef.datetime2("booked_at", 3),
            ColumnDef.datetime2("attended_at", 3),
            ColumnDef.datetime2("canceled_at", 3));

    int[] attendedSeen = {0};
    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int slotIdx = 0;
          private int offsetInSlot = -1;
          private int baseMember = 1;
          private long bookingId = 0L;

          @Override
          public boolean next() {
            while (slotIdx < slotCount) {
              int totalForSlot = ctx.slotActiveBooked[slotIdx] + ctx.slotCanceledCount[slotIdx];
              if (offsetInSlot == -1) {
                baseMember = 1 + rng.nextInt(memberCount);
              }
              offsetInSlot++;
              if (offsetInSlot < totalForSlot) {
                bookingId++;
                return true;
              }
              slotIdx++;
              offsetInSlot = -1;
            }
            return false;
          }

          @Override
          public Object[] getRowData() {
            int memberId = 1 + ((baseMember - 1 + offsetInSlot * MEMBER_STRIDE) % memberCount);
            return buildBookingRow(
                bookingId, slotIdx, offsetInSlot, memberId, captureStep, attendedSeen, ctx, rng);
          }
        };

    BulkCopyHelper.write(conn, "dbo.Bookings", stream, batchSize, true);
  }

  private static Object[] buildBookingRow(
      long bookingId,
      int slotIdx,
      int offsetInSlot,
      int memberId,
      int captureStep,
      int[] attendedSeen,
      SeedContext ctx,
      Random rng) {
    long subId = ctx.memberPrimarySubId[memberId];
    short branchId = ctx.slotBranchId[slotIdx];
    long slotStartSec = ctx.slotStartEpochSec[slotIdx];
    long bookedAtSec = slotStartSec - (1L + rng.nextInt(10)) * 86_400L;

    String status;
    boolean refunded = false;
    String attendedAt = null;
    String canceledAt = null;

    if (offsetInSlot < ctx.slotActiveBooked[slotIdx]) {
      if (!ctx.slotIsPast[slotIdx]) {
        status = "CONFIRMED";
      } else if (rng.nextInt(100) < 85) {
        status = "ATTENDED";
        attendedAt = SeedDistributions.toSqlDateTime3(slotStartSec - (300L + rng.nextInt(900)));
        attendedSeen[0]++;
        if (attendedSeen[0] % captureStep == 0
            && ctx.attendedCapturedCount < ctx.bookingCheckInTarget) {
          int pos = ctx.attendedCapturedCount++;
          ctx.attendedBookingId[pos] = bookingId;
          ctx.attendedMemberId[pos] = memberId;
          ctx.attendedBranchId[pos] = branchId;
          ctx.attendedSubId[pos] = subId;
          ctx.attendedSlotStartSec[pos] = slotStartSec;
        }
      } else {
        status = "NO_SHOW";
      }
    } else {
      status = "CANCELED";
      boolean timely = rng.nextInt(100) < 75;
      refunded = timely;
      long cancelLeadSec = timely ? (3L + rng.nextInt(45)) * 3_600L : (15L + rng.nextInt(95)) * 60L;
      canceledAt = SeedDistributions.toSqlDateTime3(slotStartSec - cancelLeadSec);
    }

    return new Object[] {
      bookingId,
      (long) (slotIdx + 1),
      memberId,
      subId,
      branchId,
      status,
      Boolean.TRUE,
      refunded,
      SeedDistributions.toSqlDateTime3(bookedAtSec),
      attendedAt,
      canceledAt
    };
  }

  private static void seedCheckInLogs(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int totalCheckIns = ctx.profile.checkIns();
    int bookingRows = ctx.attendedCapturedCount;
    int memberCount = ctx.profile.members();
    int openRows = Math.min(totalCheckIns / 200, memberCount);
    int openStartIdx = totalCheckIns - openRows;
    long refNowSec = ctx.referenceNowUtc.toEpochSecond(ZoneOffset.UTC);
    BitSet openMembers = new BitSet(memberCount + 1);

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("checkin_id", Types.BIGINT),
            ColumnDef.of("member_id", Types.INTEGER),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.of("subscription_id", Types.BIGINT),
            ColumnDef.of("booking_id", Types.BIGINT),
            ColumnDef.of("device_id", Types.SMALLINT),
            ColumnDef.sized("checkin_type", Types.VARCHAR, 12),
            ColumnDef.of("session_deducted", Types.BIT),
            ColumnDef.datetime2("checkin_time", 3),
            ColumnDef.datetime2("checkout_time", 3),
            ColumnDef.sized("checkout_status", Types.VARCHAR, 16),
            ColumnDef.of("duration_minutes", Types.SMALLINT),
            ColumnDef.datetime2("created_at", 3));

    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int idx = -1;
          private int nextOpenMemberCursor = 1;

          @Override
          public boolean next() {
            idx++;
            return idx < totalCheckIns;
          }

          @Override
          public Object[] getRowData() {
            long checkinId = idx + 1L;
            if (idx < bookingRows) {
              return buildBookingCheckInRow(checkinId, idx, ctx, rng);
            }
            if (idx >= openStartIdx) {
              int memberId = pickUniqueOpenMember(openMembers, memberCount, rng);
              return buildOpenWalkInRow(checkinId, memberId, refNowSec, ctx, rng);
            }
            return buildClosedWalkInRow(checkinId, memberCount, ctx, rng);
          }

          private int pickUniqueOpenMember(BitSet used, int maxMembers, Random random) {
            int candidate = 1 + random.nextInt(maxMembers);
            if (!used.get(candidate)) {
              used.set(candidate);
              return candidate;
            }
            while (used.get(nextOpenMemberCursor)) {
              nextOpenMemberCursor++;
            }
            used.set(nextOpenMemberCursor);
            return nextOpenMemberCursor++;
          }
        };

    BulkCopyHelper.write(conn, "dbo.CheckInLogs", stream, batchSize, true);
  }

  private static Object[] buildBookingCheckInRow(
      long checkinId, int pos, SeedContext ctx, Random rng) {
    short branchId = ctx.attendedBranchId[pos];
    long checkinSec = ctx.attendedSlotStartSec[pos] - (300L + rng.nextInt(900));
    boolean autoClosed = rng.nextInt(1000) < 35;
    short durationMin =
        autoClosed ? (short) (120 + rng.nextInt(91)) : (short) (55 + rng.nextInt(56));
    String checkinTs = SeedDistributions.toSqlDateTime3(checkinSec);
    String checkoutTs = SeedDistributions.toSqlDateTime3(checkinSec + durationMin * 60L);
    short deviceId = (short) ((branchId - 1) * 10 + 2); // MAIN_GATE / ALL

    return new Object[] {
      checkinId,
      ctx.attendedMemberId[pos],
      branchId,
      ctx.attendedSubId[pos],
      ctx.attendedBookingId[pos],
      deviceId,
      "BOOKING",
      Boolean.FALSE,
      checkinTs,
      checkoutTs,
      autoClosed ? "AUTO_CLOSED" : "CHECKED_OUT",
      durationMin,
      checkinTs
    };
  }

  private static Object[] buildOpenWalkInRow(
      long checkinId, int memberId, long refNowSec, SeedContext ctx, Random rng) {
    short branchId = ctx.memberHomeBranch[memberId];
    // OPEN sessions strictly within the last 1-3 hours so they are never stale (>12h)
    long checkinSec = refNowSec - (60L + rng.nextInt(121)) * 60L;
    String checkinTs = SeedDistributions.toSqlDateTime3(checkinSec);
    short deviceId = (short) ((branchId - 1) * 10 + 1); // MAIN_GATE / GYM

    return new Object[] {
      checkinId,
      memberId,
      branchId,
      ctx.memberPrimarySubId[memberId],
      null,
      deviceId,
      "WALK_IN",
      Boolean.TRUE,
      checkinTs,
      null,
      "OPEN",
      null,
      checkinTs
    };
  }

  private static Object[] buildClosedWalkInRow(
      long checkinId, int memberCount, SeedContext ctx, Random rng) {
    short branchId = SeedDistributions.sampleBranchId(rng);
    int memberId = 1 + rng.nextInt(memberCount);
    LocalDate localDate =
        SeedDistributions.sampleWeightedHistoricalLocalDate(rng, ctx.todayLocal, 365);
    int localHour = SeedDistributions.sampleLocalCheckInHour(rng);
    int minute = rng.nextInt(60);
    LocalDateTime checkinUtc = SeedDistributions.localToUtc(localDate.atTime(localHour, minute));
    long checkinSec = checkinUtc.toEpochSecond(ZoneOffset.UTC);

    boolean autoClosed = rng.nextInt(1000) < 35;
    // Capped duration for AUTO_CLOSED prevents SMALLINT overflow and protects avg duration stats
    short durationMin =
        autoClosed ? (short) (120 + rng.nextInt(121)) : (short) (35 + rng.nextInt(116));
    String checkinTs = SeedDistributions.toSqlDateTime3(checkinSec);
    String checkoutTs = SeedDistributions.toSqlDateTime3(checkinSec + durationMin * 60L);
    short deviceId = (short) ((branchId - 1) * 10 + (rng.nextInt(10) < 8 ? 1 : 9));

    return new Object[] {
      checkinId,
      memberId,
      branchId,
      ctx.memberPrimarySubId[memberId],
      null,
      deviceId,
      "WALK_IN",
      Boolean.TRUE,
      checkinTs,
      checkoutTs,
      autoClosed ? "AUTO_CLOSED" : "CHECKED_OUT",
      durationMin,
      checkinTs
    };
  }

  private static void seedPaymentTransactions(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int txCount = ctx.profile.paymentTransactions();
    int subCount = ctx.profile.subscriptions();
    int memberCount = ctx.profile.members();
    int pkgCount = ctx.profile.packages();

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("transaction_id", Types.BIGINT),
            ColumnDef.of("member_id", Types.INTEGER),
            ColumnDef.of("subscription_id", Types.BIGINT),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.of("package_id", Types.SMALLINT),
            ColumnDef.sized("transaction_type", Types.VARCHAR, 16),
            ColumnDef.decimal("amount_paid", Types.DECIMAL, 12, 2),
            ColumnDef.sized("currency", Types.CHAR, 3),
            ColumnDef.sized("payment_method", Types.VARCHAR, 20),
            ColumnDef.sized("status", Types.VARCHAR, 16),
            ColumnDef.sized("gateway_ref", Types.VARCHAR, 64),
            ColumnDef.datetime2("paid_at", 3),
            ColumnDef.datetime2("created_at", 3));

    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int id = 0;

          @Override
          public boolean next() {
            id++;
            return id <= txCount;
          }

          @Override
          public Object[] getRowData() {
            return buildPaymentRow(id, subCount, memberCount, pkgCount, ctx, rng);
          }
        };

    BulkCopyHelper.write(conn, "dbo.PaymentTransactions", stream, batchSize, true);
  }

  private static Object[] buildPaymentRow(
      int id, int subCount, int memberCount, int pkgCount, SeedContext ctx, Random rng) {
    int statusRoll = rng.nextInt(100);
    String status = statusRoll < 94 ? "SUCCESS" : (statusRoll < 98 ? "FAILED" : "REFUNDED");

    Long subId;
    int memberId;
    short branchId;
    short pkgId;
    LocalDate txLocalDate;
    String txType;

    if ("FAILED".equals(status)) {
      // Failed payments MUST NOT create/link a subscription
      // (CK_PaymentTransactions_SubscriptionLink)
      subId = null;
      memberId = 1 + rng.nextInt(memberCount);
      branchId = ctx.memberHomeBranch[memberId];
      pkgId = (short) (1 + rng.nextInt(pkgCount));
      txLocalDate = SeedDistributions.sampleWeightedHistoricalLocalDate(rng, ctx.todayLocal, 365);
      txType = rng.nextBoolean() ? "NEW_PURCHASE" : "RENEWAL";
    } else {
      int mappedSub = id <= subCount ? id : 1 + rng.nextInt(subCount);
      subId = (long) mappedSub;
      memberId = ctx.subMemberId[mappedSub];
      branchId = ctx.subBranchId[mappedSub];
      pkgId = ctx.subPackageId[mappedSub];
      txLocalDate =
          id <= subCount
              ? LocalDate.ofEpochDay(ctx.subStartEpochDay[mappedSub])
              : SeedDistributions.sampleWeightedHistoricalLocalDate(rng, ctx.todayLocal, 365);
      txType = "REFUNDED".equals(status) ? "REFUND" : (id <= subCount ? "NEW_PURCHASE" : "RENEWAL");
    }

    BigDecimal listPrice = ctx.packageListPrice[pkgId];
    // Freeze historical amount_paid with +/- promo variance (85%..105% of list_price)
    long frozenAmount = Math.round(listPrice.doubleValue() * (0.85 + rng.nextInt(21) * 0.01));
    BigDecimal amountPaid = SeedDistributions.vnd(frozenAmount);
    LocalDateTime paidUtc =
        SeedDistributions.localToUtc(txLocalDate.atTime(8 + rng.nextInt(13), rng.nextInt(60)));
    String ts = SeedDistributions.toSqlDateTime3(paidUtc);

    return new Object[] {
      (long) id,
      memberId,
      subId,
      branchId,
      pkgId,
      txType,
      amountPaid,
      "VND",
      PAYMENT_METHODS[rng.nextInt(PAYMENT_METHODS.length)],
      status,
      String.format("GW-%012d", id),
      ts,
      ts
    };
  }
}
