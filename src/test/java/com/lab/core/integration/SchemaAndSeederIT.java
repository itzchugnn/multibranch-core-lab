package com.lab.core.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lab.core.seeder.DatabaseSeeder;
import com.lab.core.seeder.SeedProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * End-to-end Phase 1 verification against real MS SQL Server 2022: validates V2__core_schema.sql,
 * SMALL BulkCopy seeding, trusted constraints, domain invariants, and LAB 3 read-only view RBAC.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class SchemaAndSeederIT {

  @Container
  static final MSSQLServerContainer<?> MSSQL =
      new MSSQLServerContainer<>(
              DockerImageName.parse("mcr.microsoft.com/mssql/server:2022-CU16-ubuntu-22.04")
                  .asCompatibleSubstituteFor("mcr.microsoft.com/mssql/server"))
          .acceptLicense();

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(6379);

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", MSSQL::getJdbcUrl);
    registry.add("spring.datasource.username", MSSQL::getUsername);
    registry.add("spring.datasource.password", MSSQL::getPassword);
    registry.add("spring.data.redis.host", REDIS::getHost);
    registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
  }

  @Autowired private DatabaseSeeder databaseSeeder;

  @Autowired private JdbcClient jdbcClient;

  @Test
  void smallSeedShouldSatisfyAllInvariantsAndLab3ReadOnlyViewsContract() throws Exception {
    DatabaseSeeder.SeedSummary summary =
        databaseSeeder.seed(SeedProfile.SMALL, 20260401L, LocalDate.now(ZoneOffset.UTC), 10_000);

    assertThat(summary.totalRows()).isGreaterThan(95_000L);
    assertThat(summary.untrustedConstraints()).isZero();

    int bookedMismatches =
        jdbcClient
            .sql(
                """
                SELECT COUNT(*)
                FROM dbo.ScheduleSlots s
                LEFT JOIN (
                    SELECT slot_id, COUNT(*) AS active_cnt
                    FROM dbo.Bookings
                    WHERE status IN ('CONFIRMED', 'ATTENDED', 'NO_SHOW')
                    GROUP BY slot_id
                ) b ON b.slot_id = s.slot_id
                WHERE s.booked_count <> ISNULL(b.active_cnt, 0)
                """)
            .query(Integer.class)
            .single();
    assertThat(bookedMismatches).isZero();

    int failedWithSub =
        jdbcClient
            .sql(
                """
                SELECT COUNT(*) FROM dbo.PaymentTransactions
                WHERE (status = 'FAILED' AND subscription_id IS NOT NULL)
                   OR (status IN ('SUCCESS', 'REFUNDED') AND subscription_id IS NULL)
                """)
            .query(Integer.class)
            .single();
    assertThat(failedWithSub).isZero();

    int staleOpen =
        jdbcClient
            .sql(
                """
                SELECT COUNT(*) FROM dbo.CheckInLogs
                WHERE checkout_status = 'OPEN'
                  AND checkin_time < DATEADD(HOUR, -4, SYSUTCDATETIME())
                """)
            .query(Integer.class)
            .single();
    assertThat(staleOpen).isZero();

    applyLab3ViewsAndVerifyReadOnlyUser();
  }

  private void applyLab3ViewsAndVerifyReadOnlyUser() throws Exception {
    String roUser = "lab_ai_readonly";
    String roPass = "ReadOnly!Test2026";
    String script = Files.readString(Path.of("sql/views/readonly_views_lab3.sql"));
    String resolved = script.replace("$(READONLY_USER)", roUser);

    try (Connection adminConn =
            DriverManager.getConnection(
                MSSQL.getJdbcUrl(), MSSQL.getUsername(), MSSQL.getPassword());
        Statement stmt = adminConn.createStatement()) {
      stmt.execute(
          "IF SUSER_ID(N'"
              + roUser
              + "') IS NULL CREATE LOGIN ["
              + roUser
              + "] WITH PASSWORD = '"
              + roPass
              + "', CHECK_POLICY = OFF;");
      stmt.execute(
          "IF DATABASE_PRINCIPAL_ID(N'"
              + roUser
              + "') IS NULL CREATE USER ["
              + roUser
              + "] FOR LOGIN ["
              + roUser
              + "];");
      for (String batch : resolved.split("(?im)^\\s*GO\\s*$")) {
        if (!batch.isBlank()) {
          stmt.execute(batch);
        }
      }
    }

    verifyNoPiiInViews();

    try (Connection roConn = DriverManager.getConnection(MSSQL.getJdbcUrl(), roUser, roPass);
        Statement stmt = roConn.createStatement()) {
      for (String view :
          List.of(
              "dbo.vw_BranchRevenueMonthly",
              "dbo.vw_CheckInPeakHours",
              "dbo.vw_SubscriptionStatus",
              "dbo.vw_SlotUtilization")) {
        try (var rs = stmt.executeQuery("SELECT TOP 1 branch_id FROM " + view)) {
          assertThat(rs.next()).as("View %s should return rows", view).isTrue();
        }
      }
      assertThatThrownBy(() -> stmt.executeQuery("SELECT TOP 1 member_id FROM dbo.Members"))
          .isInstanceOf(SQLException.class)
          .satisfies(ex -> assertThat(((SQLException) ex).getErrorCode()).isEqualTo(229));
      assertThatThrownBy(
              () -> stmt.executeQuery("SELECT TOP 1 transaction_id FROM dbo.PaymentTransactions"))
          .isInstanceOf(SQLException.class)
          .satisfies(ex -> assertThat(((SQLException) ex).getErrorCode()).isEqualTo(229));
    }
  }

  private void verifyNoPiiInViews() {
    Set<String> forbiddenPii = Set.of("full_name", "phone", "email", "national_id", "gateway_ref");
    List<String> viewCols =
        jdbcClient
            .sql(
                """
                SELECT LOWER(c.name)
                FROM sys.columns c
                INNER JOIN sys.views v ON v.object_id = c.object_id
                WHERE v.name IN (
                    'vw_BranchRevenueMonthly',
                    'vw_CheckInPeakHours',
                    'vw_SubscriptionStatus',
                    'vw_SlotUtilization'
                )
                """)
            .query(String.class)
            .list();
    assertThat(viewCols).contains("branch_id");
    assertThat(viewCols).doesNotContainAnyElementsOf(forbiddenPii);
  }
}
