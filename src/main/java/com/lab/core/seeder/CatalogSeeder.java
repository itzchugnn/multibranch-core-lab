package com.lab.core.seeder;

import static com.lab.core.seeder.AbstractBulkDataStream.ColumnDef;

import com.microsoft.sqlserver.jdbc.SQLServerConnection;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Seeds catalog and people tables: Branches, ServicePackages, BranchPackages, AccessDevices,
 * Members, Staff, StaffSkills, and StaffEligibleBranches.
 */
final class CatalogSeeder {

  private static final String[] CITIES = {"Ho Chi Minh City", "Hanoi", "Da Nang"};
  private static final String[] FIRST_NAMES = {
    "Nguyen", "Tran", "Le", "Pham", "Hoang", "Huynh", "Phan", "Vu", "Vo", "Dang", "Bui", "Do"
  };
  private static final String[] MIDDLE_NAMES = {
    "Van", "Thi", "Minh", "Hoang", "Ngoc", "Quoc", "Thanh", "Gia", "Anh", "Duc"
  };
  private static final String[] LAST_NAMES = {
    "An", "Binh", "Chi", "Dung", "Hanh", "Huy", "Khanh", "Linh", "Long", "Mai", "Nam", "Phuc",
    "Quang", "Thao", "Trang", "Tuan"
  };
  private static final String[] ROLES = {
    "RECEPTIONIST", "PERSONAL_TRAINER", "GROUP_INSTRUCTOR", "TECHNICIAN", "SHIFT_MANAGER"
  };

  private CatalogSeeder() {}

  static void seedAll(SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize)
      throws SQLException {
    int[] branchCityIndex = seedBranches(conn, ctx, batchSize);
    String[] packageScope = seedServicePackages(conn, ctx, batchSize);
    seedBranchPackages(conn, ctx, packageScope, batchSize);
    seedAccessDevices(conn, ctx, batchSize);
    seedMembers(conn, ctx, rng, batchSize);
    seedStaffGraph(conn, ctx, rng, branchCityIndex, batchSize);
  }

  private static int[] seedBranches(SQLServerConnection conn, SeedContext ctx, int batchSize)
      throws SQLException {
    int count = ctx.profile.branches();
    int[] cityIdx = new int[count + 1];
    List<Object[]> rows = new ArrayList<>(count);
    String createdAt = SeedDistributions.toSqlDateTime0(ctx.referenceNowUtc.minusDays(400));

    for (int id = 1; id <= count; id++) {
      String tier = id <= 4 ? "FLAGSHIP" : (id <= 14 ? "STANDARD" : "COMPACT");
      int cIdx = id <= 10 ? 0 : (id <= 16 ? 1 : 2);
      cityIdx[id] = cIdx;
      String cityCode = cIdx == 0 ? "HCM" : (cIdx == 1 ? "HN" : "DN");
      String code = String.format("BR-%s-%02d", cityCode, id);
      String name = String.format("FitHub %s %s #%02d", cityCode, tier, id);
      String address =
          String.format(
              "%d Nguyen Hue Ave, District %d, %s", 100 + id * 7, (id % 10) + 1, CITIES[cIdx]);

      rows.add(
          new Object[] {
            (short) id,
            code,
            name,
            CITIES[cIdx],
            address,
            tier,
            SeedDistributions.DEFAULT_TIMEZONE,
            (short) SeedDistributions.VIETNAM_UTC_OFFSET_MINUTES,
            Boolean.TRUE,
            createdAt
          });
    }

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.sized("branch_code", Types.VARCHAR, 16),
            ColumnDef.sized("branch_name", Types.NVARCHAR, 100),
            ColumnDef.sized("city", Types.NVARCHAR, 50),
            ColumnDef.sized("address", Types.NVARCHAR, 200),
            ColumnDef.sized("tier", Types.VARCHAR, 16),
            ColumnDef.sized("timezone", Types.VARCHAR, 64),
            ColumnDef.of("utc_offset_minutes", Types.SMALLINT),
            ColumnDef.of("is_active", Types.BIT),
            ColumnDef.datetime2("created_at", 0));
    BulkCopyHelper.write(conn, "dbo.Branches", new ListBulkStream(cols, rows), batchSize, true);
    return cityIdx;
  }

  private static String[] seedServicePackages(
      SQLServerConnection conn, SeedContext ctx, int batchSize) throws SQLException {
    int count = ctx.profile.packages();
    String[] scopes = new String[count + 1];
    List<Object[]> rows = new ArrayList<>(count);
    String createdAt = SeedDistributions.toSqlDateTime0(ctx.referenceNowUtc.minusDays(400));

    for (int id = 1; id <= count; id++) {
      String category = resolvePackageCategory(id);
      boolean timeBased = isTimeBasedPackage(id, category);
      short totalSessions = timeBased ? 0 : resolveSessionCount(id, category);
      short durationDays = resolveDurationDays(id, timeBased);
      BigDecimal listPrice = resolveListPrice(category, timeBased, totalSessions, durationDays);
      String scope =
          "ALL_ACCESS".equals(category)
              ? "ALL_BRANCHES"
              : (id % 4 == 0 ? "ALL_BRANCHES" : (id % 2 == 0 ? "MULTI_BRANCH" : "SINGLE_BRANCH"));

      ctx.packageCategory[id] = category;
      ctx.packageIsTimeBased[id] = timeBased;
      ctx.packageTotalSessions[id] = totalSessions;
      ctx.packageDurationDays[id] = durationDays;
      ctx.packageListPrice[id] = listPrice;
      scopes[id] = scope;

      String code =
          String.format("PKG-%s-%02d", category.substring(0, Math.min(3, category.length())), id);
      String name =
          timeBased
              ? String.format("%s Unlimited %d Days (%s)", category, durationDays, scope)
              : String.format("%s %d-Session Pack (%dd)", category, totalSessions, durationDays);

      rows.add(
          new Object[] {
            (short) id,
            code,
            name,
            category,
            timeBased ? "TIME_BASED" : "SESSION_BASED",
            timeBased ? null : totalSessions,
            durationDays,
            listPrice,
            scope,
            Boolean.TRUE,
            createdAt
          });
    }

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("package_id", Types.SMALLINT),
            ColumnDef.sized("package_code", Types.VARCHAR, 24),
            ColumnDef.sized("package_name", Types.NVARCHAR, 120),
            ColumnDef.sized("service_category", Types.VARCHAR, 16),
            ColumnDef.sized("billing_type", Types.VARCHAR, 16),
            ColumnDef.of("total_sessions", Types.SMALLINT),
            ColumnDef.of("duration_days", Types.SMALLINT),
            ColumnDef.decimal("list_price", Types.DECIMAL, 12, 2),
            ColumnDef.sized("scope_type", Types.VARCHAR, 16),
            ColumnDef.of("is_active", Types.BIT),
            ColumnDef.datetime2("created_at", 0));
    BulkCopyHelper.write(
        conn, "dbo.ServicePackages", new ListBulkStream(cols, rows), batchSize, true);
    return scopes;
  }

  private static void seedBranchPackages(
      SQLServerConnection conn, SeedContext ctx, String[] scopes, int batchSize)
      throws SQLException {
    int branchCount = ctx.profile.branches();
    int pkgCount = ctx.profile.packages();
    List<Object[]> rows = new ArrayList<>(650);

    for (int pkgId = 1; pkgId <= pkgCount; pkgId++) {
      String scope = scopes[pkgId];
      if ("ALL_BRANCHES".equals(scope)) {
        // Populate all 20 rows so eligibility queries use a single uniform JOIN (no OR).
        for (int b = 1; b <= branchCount; b++) {
          rows.add(new Object[] {(short) b, (short) pkgId, Boolean.TRUE});
        }
      } else if ("MULTI_BRANCH".equals(scope)) {
        int start = ((pkgId - 1) * 3) % branchCount;
        for (int i = 0; i < 10; i++) {
          int b = ((start + i) % branchCount) + 1;
          rows.add(new Object[] {(short) b, (short) pkgId, Boolean.TRUE});
        }
      } else {
        int start = (pkgId - 1) % branchCount;
        for (int i = 0; i < 4; i++) {
          int b = ((start + i * 5) % branchCount) + 1;
          rows.add(new Object[] {(short) b, (short) pkgId, Boolean.TRUE});
        }
      }
    }

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.of("package_id", Types.SMALLINT),
            ColumnDef.of("is_active", Types.BIT));
    BulkCopyHelper.write(
        conn, "dbo.BranchPackages", new ListBulkStream(cols, rows), batchSize, false);
  }

  private static void seedAccessDevices(SQLServerConnection conn, SeedContext ctx, int batchSize)
      throws SQLException {
    int branchCount = ctx.profile.branches();
    List<Object[]> rows = new ArrayList<>(branchCount * 10);
    String installedAt = SeedDistributions.toSqlDateTime0(ctx.referenceNowUtc.minusDays(390));
    String[] types = {
      "MAIN_GATE",
      "MAIN_GATE",
      "STUDIO_SCANNER",
      "STUDIO_SCANNER",
      "STUDIO_SCANNER",
      "STUDIO_SCANNER",
      "STUDIO_SCANNER",
      "STUDIO_SCANNER",
      "RECEPTION_POS",
      "RECEPTION_POS"
    };
    String[] zones = {"GYM", "ALL", "YOGA", "YOGA", "PILATES", "PILATES", "PT", "PT", "ALL", "ALL"};

    int deviceId = 1;
    for (int b = 1; b <= branchCount; b++) {
      for (int i = 0; i < 10; i++) {
        String code = String.format("DEV-B%02d-%02d", b, i + 1);
        rows.add(
            new Object[] {
              (short) deviceId, (short) b, code, types[i], zones[i], Boolean.TRUE, installedAt
            });
        deviceId++;
      }
    }

    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("device_id", Types.SMALLINT),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.sized("device_code", Types.VARCHAR, 32),
            ColumnDef.sized("device_type", Types.VARCHAR, 20),
            ColumnDef.sized("zone_category", Types.VARCHAR, 16),
            ColumnDef.of("is_active", Types.BIT),
            ColumnDef.datetime2("installed_at", 0));
    BulkCopyHelper.write(
        conn, "dbo.AccessDevices", new ListBulkStream(cols, rows), batchSize, true);
  }

  private static void seedMembers(
      SQLServerConnection conn, SeedContext ctx, Random rng, int batchSize) throws SQLException {
    int memberCount = ctx.profile.members();
    List<ColumnDef> cols =
        List.of(
            ColumnDef.of("member_id", Types.INTEGER),
            ColumnDef.sized("member_code", Types.VARCHAR, 24),
            ColumnDef.sized("full_name", Types.NVARCHAR, 100),
            ColumnDef.sized("phone", Types.VARCHAR, 20),
            ColumnDef.sized("email", Types.VARCHAR, 120),
            ColumnDef.sized("national_id", Types.VARCHAR, 20),
            ColumnDef.of("home_branch_id", Types.SMALLINT),
            ColumnDef.sized("status", Types.VARCHAR, 16),
            ColumnDef.datetime2("created_at", 0));

    AbstractBulkDataStream stream =
        new AbstractBulkDataStream(cols) {
          private int current = 0;

          @Override
          public boolean next() {
            current++;
            return current <= memberCount;
          }

          @Override
          public Object[] getRowData() {
            short homeBranch = SeedDistributions.sampleBranchId(rng);
            ctx.memberHomeBranch[current] = homeBranch;

            int statusRoll = rng.nextInt(100);
            String status =
                statusRoll < 92 ? "ACTIVE" : (statusRoll < 97 ? "INACTIVE" : "SUSPENDED");
            String fullName =
                FIRST_NAMES[rng.nextInt(FIRST_NAMES.length)]
                    + " "
                    + MIDDLE_NAMES[rng.nextInt(MIDDLE_NAMES.length)]
                    + " "
                    + LAST_NAMES[rng.nextInt(LAST_NAMES.length)];
            String createdAt =
                SeedDistributions.toSqlDateTime0(
                    ctx.referenceNowUtc.minusDays(1 + rng.nextInt(540)));

            return new Object[] {
              current,
              String.format("MEM-%07d", current),
              fullName,
              String.format("09%08d", current),
              String.format("member%07d@fithub.local", current),
              String.format("079%09d", current),
              homeBranch,
              status,
              createdAt
            };
          }
        };

    BulkCopyHelper.write(conn, "dbo.Members", stream, batchSize, true);
  }

  private static void seedStaffGraph(
      SQLServerConnection conn, SeedContext ctx, Random rng, int[] branchCityIndex, int batchSize)
      throws SQLException {
    int staffCount = ctx.profile.staff();
    int branchCount = ctx.profile.branches();
    List<Object[]> staffRows = new ArrayList<>(staffCount);
    List<Object[]> skillRows = new ArrayList<>(staffCount * 3);
    List<Object[]> eligibleRows = new ArrayList<>(staffCount * 3);

    List<List<Integer>> instructorsByBranch = new ArrayList<>(branchCount + 1);
    for (int b = 0; b <= branchCount; b++) {
      instructorsByBranch.add(new ArrayList<>());
    }

    for (int id = 1; id <= staffCount; id++) {
      short homeBranch = (short) (((id - 1) % branchCount) + 1);
      String role = ROLES[id % ROLES.length];
      BigDecimal hourlyRate = resolveHourlyRate(role, rng);
      byte stdHours = (byte) (role.equals("SHIFT_MANAGER") ? 44 : 40);
      byte maxHours = (byte) (stdHours + (rng.nextBoolean() ? 12 : 16));
      LocalDate hiredAt = ctx.todayLocal.minusDays(60 + rng.nextInt(900));
      String fullName =
          FIRST_NAMES[rng.nextInt(FIRST_NAMES.length)]
              + " "
              + MIDDLE_NAMES[rng.nextInt(MIDDLE_NAMES.length)]
              + " "
              + LAST_NAMES[rng.nextInt(LAST_NAMES.length)];

      staffRows.add(
          new Object[] {
            id,
            String.format("STF-%05d", id),
            fullName,
            String.format("staff%05d@fithub.local", id),
            String.format("08%08d", id),
            role,
            homeBranch,
            hourlyRate,
            new BigDecimal("1.50"),
            (int) stdHours,
            (int) maxHours,
            Boolean.TRUE,
            SeedDistributions.toSqlDate(hiredAt)
          });

      if ("PERSONAL_TRAINER".equals(role) || "GROUP_INSTRUCTOR".equals(role)) {
        instructorsByBranch.get(homeBranch).add(id);
      }

      addStaffSkills(id, role, rng, skillRows);
      addEligibleBranches(id, homeBranch, branchCityIndex, branchCount, rng, eligibleRows);
    }

    for (int b = 1; b <= branchCount; b++) {
      List<Integer> list = instructorsByBranch.get(b);
      ctx.branchInstructors[b] = list.stream().mapToInt(Integer::intValue).toArray();
    }

    writeStaffTables(conn, staffRows, skillRows, eligibleRows, batchSize);
  }

  private static void writeStaffTables(
      SQLServerConnection conn,
      List<Object[]> staffRows,
      List<Object[]> skillRows,
      List<Object[]> eligibleRows,
      int batchSize)
      throws SQLException {
    List<ColumnDef> staffCols =
        List.of(
            ColumnDef.of("staff_id", Types.INTEGER),
            ColumnDef.sized("staff_code", Types.VARCHAR, 24),
            ColumnDef.sized("full_name", Types.NVARCHAR, 100),
            ColumnDef.sized("email", Types.VARCHAR, 120),
            ColumnDef.sized("phone", Types.VARCHAR, 20),
            ColumnDef.sized("primary_role", Types.VARCHAR, 24),
            ColumnDef.of("home_branch_id", Types.SMALLINT),
            ColumnDef.decimal("hourly_rate", Types.DECIMAL, 10, 2),
            ColumnDef.decimal("overtime_multiplier", Types.DECIMAL, 4, 2),
            ColumnDef.of("std_weekly_hours", Types.TINYINT),
            ColumnDef.of("max_weekly_hours", Types.TINYINT),
            ColumnDef.of("is_active", Types.BIT),
            ColumnDef.date("hired_at"));
    BulkCopyHelper.write(
        conn, "dbo.Staff", new ListBulkStream(staffCols, staffRows), batchSize, true);

    List<ColumnDef> skillCols =
        List.of(
            ColumnDef.of("staff_id", Types.INTEGER),
            ColumnDef.sized("skill_code", Types.VARCHAR, 32),
            ColumnDef.of("proficiency_level", Types.TINYINT));
    BulkCopyHelper.write(
        conn, "dbo.StaffSkills", new ListBulkStream(skillCols, skillRows), batchSize, false);

    List<ColumnDef> eligibleCols =
        List.of(
            ColumnDef.of("staff_id", Types.INTEGER),
            ColumnDef.of("branch_id", Types.SMALLINT),
            ColumnDef.of("is_home_branch", Types.BIT));
    BulkCopyHelper.write(
        conn,
        "dbo.StaffEligibleBranches",
        new ListBulkStream(eligibleCols, eligibleRows),
        batchSize,
        false);
  }

  private static void addStaffSkills(
      int staffId, String role, Random rng, List<Object[]> skillRows) {
    Set<String> skills = new LinkedHashSet<>();
    switch (role) {
      case "RECEPTIONIST" -> {
        skills.add("RECEPTION");
        if (rng.nextBoolean()) {
          skills.add("FIRST_AID");
        }
      }
      case "PERSONAL_TRAINER" -> {
        skills.add("PT_CERTIFIED");
        skills.add(rng.nextBoolean() ? "HIIT" : "FIRST_AID");
      }
      case "GROUP_INSTRUCTOR" -> {
        skills.add(rng.nextBoolean() ? "YOGA" : "PILATES");
        skills.add(rng.nextBoolean() ? "SPINNING" : "HIIT");
      }
      case "TECHNICIAN" -> {
        skills.add("EQUIPMENT_TECH");
        skills.add("FIRST_AID");
      }
      default -> {
        skills.add("SHIFT_LEAD");
        skills.add("RECEPTION");
        skills.add("FIRST_AID");
      }
    }
    for (String skill : skills) {
      skillRows.add(new Object[] {staffId, skill, 2 + rng.nextInt(4)});
    }
  }

  private static void addEligibleBranches(
      int staffId,
      short homeBranch,
      int[] branchCityIndex,
      int branchCount,
      Random rng,
      List<Object[]> eligibleRows) {
    Set<Short> branches = new LinkedHashSet<>();
    branches.add(homeBranch);
    int homeCity = branchCityIndex[homeBranch];
    int extraTarget = 1 + rng.nextInt(2);
    for (int offset = 1; offset <= branchCount && branches.size() < 1 + extraTarget; offset++) {
      short candidate = (short) (((homeBranch - 1 + offset) % branchCount) + 1);
      if (branchCityIndex[candidate] == homeCity) {
        branches.add(candidate);
      }
    }
    for (short b : branches) {
      eligibleRows.add(new Object[] {staffId, b, b == homeBranch});
    }
  }

  private static String resolvePackageCategory(int id) {
    if (id <= 12) {
      return "GYM";
    }
    if (id <= 24) {
      return "YOGA";
    }
    if (id <= 34) {
      return "PILATES";
    }
    if (id <= 44) {
      return "PT";
    }
    return "ALL_ACCESS";
  }

  private static boolean isTimeBasedPackage(int id, String category) {
    return switch (category) {
      case "ALL_ACCESS" -> true;
      case "GYM" -> id <= 8;
      case "YOGA" -> id <= 15;
      default -> false;
    };
  }

  private static short resolveSessionCount(int id, String category) {
    short[] pool =
        "PT".equals(category) ? new short[] {6, 12, 24, 36} : new short[] {8, 12, 20, 30, 50};
    return pool[id % pool.length];
  }

  private static short resolveDurationDays(int id, boolean timeBased) {
    short[] pool = timeBased ? new short[] {30, 90, 180, 365} : new short[] {60, 90, 180, 270};
    return pool[id % pool.length];
  }

  private static BigDecimal resolveListPrice(
      String category, boolean timeBased, short sessions, short durationDays) {
    long base =
        switch (category) {
          case "GYM" -> timeBased ? durationDays * 22_000L : sessions * 90_000L;
          case "YOGA" -> timeBased ? durationDays * 28_000L : sessions * 130_000L;
          case "PILATES" -> sessions * 220_000L;
          case "PT" -> sessions * 450_000L;
          default -> durationDays * 45_000L;
        };
    return SeedDistributions.vnd(base);
  }

  private static BigDecimal resolveHourlyRate(String role, Random rng) {
    long rate =
        switch (role) {
          case "RECEPTIONIST" -> 60_000L + rng.nextInt(25) * 1_000L;
          case "TECHNICIAN" -> 80_000L + rng.nextInt(30) * 1_000L;
          case "GROUP_INSTRUCTOR" -> 160_000L + rng.nextInt(80) * 1_000L;
          case "PERSONAL_TRAINER" -> 200_000L + rng.nextInt(120) * 1_000L;
          default -> 140_000L + rng.nextInt(50) * 1_000L;
        };
    return SeedDistributions.vnd(rate);
  }

  /** Simple in-memory stream for small catalog/staff tables (<= 2,000 rows). */
  static final class ListBulkStream extends AbstractBulkDataStream {
    private final List<Object[]> rows;
    private int index = -1;

    ListBulkStream(List<ColumnDef> columns, List<Object[]> rows) {
      super(columns);
      this.rows = rows;
    }

    @Override
    public boolean next() {
      index++;
      return index < rows.size();
    }

    @Override
    public Object[] getRowData() {
      return rows.get(index);
    }
  }
}
