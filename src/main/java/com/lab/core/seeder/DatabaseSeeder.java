package com.lab.core.seeder;

import com.microsoft.sqlserver.jdbc.SQLServerConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Deterministic SQL Server BulkCopy seeder supporting SMALL (~100k rows) and FULL (~4.8M rows)
 * profiles. Performs idempotent cleanup, streaming bulk loads, trusted constraint re-validation
 * ({@code WITH CHECK CHECK CONSTRAINT ALL}), identity reseeding, and {@code UPDATE STATISTICS}.
 */
@Component
public class DatabaseSeeder {

  private static final Logger LOG = LoggerFactory.getLogger(DatabaseSeeder.class);

  private static final List<String> DELETE_ORDER =
      List.of(
          "dbo.IdempotencyKeys",
          "dbo.PaymentTransactions",
          "dbo.CheckInLogs",
          "dbo.Bookings",
          "dbo.ScheduleSlots",
          "dbo.MemberSubscriptions",
          "dbo.StaffEligibleBranches",
          "dbo.StaffSkills",
          "dbo.Staff",
          "dbo.Members",
          "dbo.AccessDevices",
          "dbo.BranchPackages",
          "dbo.ServicePackages",
          "dbo.Branches");

  private static final List<String> IDENTITY_TABLES =
      List.of(
          "dbo.Branches",
          "dbo.ServicePackages",
          "dbo.AccessDevices",
          "dbo.Members",
          "dbo.Staff",
          "dbo.MemberSubscriptions",
          "dbo.ScheduleSlots",
          "dbo.Bookings",
          "dbo.CheckInLogs",
          "dbo.PaymentTransactions");

  private final DataSource dataSource;

  public DatabaseSeeder(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  public SeedSummary seed(
      SeedProfile profile, long randomSeed, LocalDate referenceUtcDate, int batchSize)
      throws SQLException {
    long totalStart = System.nanoTime();
    LocalDateTime referenceNowUtc = resolveReferenceNowUtc(referenceUtcDate);
    LOG.info(
        "[seed] Starting deterministic seed: profile={}, randomSeed={}, referenceNowUtc={}, batchSize={}",
        profile,
        randomSeed,
        referenceNowUtc,
        batchSize);

    Random rng = new Random(randomSeed);
    SeedContext ctx = new SeedContext(profile, referenceNowUtc);

    try (Connection conn = dataSource.getConnection()) {
      SQLServerConnection sqlConn = conn.unwrap(SQLServerConnection.class);
      clearExistingData(sqlConn);
      CatalogSeeder.seedAll(sqlConn, ctx, rng, batchSize);
      TransactionalSeeder.seedAll(sqlConn, ctx, rng, batchSize);
      finalizeConstraintsAndStatistics(sqlConn);
      Map<String, Long> counts = collectTableCounts(sqlConn);
      int untrustedConstraints = countUntrustedConstraints(sqlConn);
      long elapsedMs = (System.nanoTime() - totalStart) / 1_000_000L;

      long totalRows = counts.values().stream().mapToLong(Long::longValue).sum();
      LOG.info(
          "[seed] Completed {} seed: totalRows={}, untrustedConstraints={}, elapsedMs={}",
          profile,
          totalRows,
          untrustedConstraints,
          elapsedMs);
      return new SeedSummary(profile, totalRows, untrustedConstraints, elapsedMs, counts);
    }
  }

  private LocalDateTime resolveReferenceNowUtc(LocalDate referenceUtcDate) {
    LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
    if (referenceUtcDate.equals(todayUtc)) {
      return LocalDateTime.now(ZoneOffset.UTC).withNano(0);
    }
    return referenceUtcDate.atTime(12, 0, 0);
  }

  private void clearExistingData(SQLServerConnection conn) throws SQLException {
    for (String table : DELETE_ORDER) {
      if (!hasRows(conn, table)) {
        continue;
      }
      long deletedTotal = 0L;
      try (Statement stmt = conn.createStatement()) {
        int deleted;
        do {
          deleted = stmt.executeUpdate("DELETE TOP (100000) FROM " + table);
          deletedTotal += deleted;
        } while (deleted > 0);
      }
      LOG.info("[seed] Cleared {} existing rows from {}", deletedTotal, table);
    }
  }

  private boolean hasRows(SQLServerConnection conn, String table) throws SQLException {
    try (Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("SELECT TOP 1 1 FROM " + table)) {
      return rs.next();
    }
  }

  private void finalizeConstraintsAndStatistics(SQLServerConnection conn) throws SQLException {
    long start = System.nanoTime();
    try (Statement stmt = conn.createStatement()) {
      for (String table : DELETE_ORDER) {
        stmt.execute("ALTER TABLE " + table + " WITH CHECK CHECK CONSTRAINT ALL;");
        stmt.execute("UPDATE STATISTICS " + table + ";");
      }
      for (String table : IDENTITY_TABLES) {
        stmt.execute("DBCC CHECKIDENT ('" + table + "', RESEED) WITH NO_INFOMSGS;");
      }
      stmt.execute("DBCC CHECKIDENT ('dbo.IdempotencyKeys', RESEED, 0) WITH NO_INFOMSGS;");
    }
    long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
    LOG.info(
        "[seed] Validated constraints (is_not_trusted=0), reseeded identities, and updated statistics in {} ms",
        elapsedMs);
  }

  private Map<String, Long> collectTableCounts(SQLServerConnection conn) throws SQLException {
    Map<String, Long> counts = new LinkedHashMap<>();
    String sql =
        """
        SELECT s.name + '.' + t.name AS table_name, SUM(p.rows) AS row_cnt
        FROM sys.tables t
        INNER JOIN sys.schemas s ON s.schema_id = t.schema_id
        INNER JOIN sys.partitions p ON p.object_id = t.object_id AND p.index_id IN (0, 1)
        WHERE s.name = 'dbo' AND t.name <> 'flyway_schema_history' AND t.name <> 'SystemMetadata'
        GROUP BY s.name, t.name
        ORDER BY t.name
        """;
    try (PreparedStatement ps = conn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        counts.put(rs.getString("table_name"), rs.getLong("row_cnt"));
      }
    }
    return counts;
  }

  private int countUntrustedConstraints(SQLServerConnection conn) throws SQLException {
    String sql =
        """
        SELECT
            (SELECT COUNT(*) FROM sys.foreign_keys WHERE is_not_trusted = 1)
            + (SELECT COUNT(*) FROM sys.check_constraints WHERE is_not_trusted = 1) AS untrusted
        """;
    try (PreparedStatement ps = conn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      return rs.next() ? rs.getInt("untrusted") : -1;
    }
  }

  /** Summary returned after a completed deterministic seeding run. */
  public record SeedSummary(
      SeedProfile profile,
      long totalRows,
      int untrustedConstraints,
      long elapsedMs,
      Map<String, Long> tableRowCounts) {}
}
