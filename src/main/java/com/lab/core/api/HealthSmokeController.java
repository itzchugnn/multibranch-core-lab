package com.lab.core.api;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Minimal infrastructure smoke-test endpoint to verify MS SQL Server (including RCSI), Flyway
 * migration state, and Redis round-trip connectivity before business-flow development begins.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthSmokeController {

  private final JdbcClient jdbcClient;
  private final StringRedisTemplate redisTemplate;
  private final String lockStrategy;
  private final boolean cacheEnabled;

  public HealthSmokeController(
      JdbcClient jdbcClient,
      StringRedisTemplate redisTemplate,
      @Value("${app.concurrency.default-lock-strategy:PESSIMISTIC}") String lockStrategy,
      @Value("${app.cache.enabled:true}") boolean cacheEnabled) {
    this.jdbcClient = jdbcClient;
    this.redisTemplate = redisTemplate;
    this.lockStrategy = lockStrategy;
    this.cacheEnabled = cacheEnabled;
  }

  @GetMapping("/smoke")
  public ResponseEntity<Map<String, Object>> smokeCheck() {
    Map<String, Object> dbStatus = checkDatabase();
    Map<String, Object> flywayStatus = checkFlyway();
    Map<String, Object> redisStatus = checkRedis();

    boolean allUp =
        "UP".equals(dbStatus.get("status"))
            && "UP".equals(flywayStatus.get("status"))
            && "UP".equals(redisStatus.get("status"));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("status", allUp ? "UP" : "DEGRADED");
    response.put("timestamp", Instant.now().toString());
    response.put("defaultLockStrategy", lockStrategy);
    response.put("cacheEnabled", cacheEnabled);
    response.put("database", dbStatus);
    response.put("flyway", flywayStatus);
    response.put("redis", redisStatus);

    return ResponseEntity.status(allUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
        .body(response);
  }

  private Map<String, Object> checkDatabase() {
    Map<String, Object> result = new LinkedHashMap<>();
    try {
      Map<String, Object> row =
          jdbcClient
              .sql(
                  """
                  SELECT
                      DB_NAME() AS database_name,
                      CAST(SERVERPROPERTY('ProductVersion') AS VARCHAR(50)) AS sql_version,
                      CAST(SERVERPROPERTY('Edition') AS VARCHAR(100)) AS sql_edition,
                      d.is_read_committed_snapshot_on AS rcsi_enabled,
                      d.is_query_store_on AS query_store_enabled
                  FROM sys.databases d
                  WHERE d.database_id = DB_ID()
                  """)
              .query()
              .singleRow();
      result.put("status", "UP");
      result.put("databaseName", row.get("database_name"));
      result.put("sqlVersion", row.get("sql_version"));
      result.put("sqlEdition", row.get("sql_edition"));
      result.put("rcsiEnabled", row.get("rcsi_enabled"));
      result.put("queryStoreEnabled", row.get("query_store_enabled"));
    } catch (Exception ex) {
      result.put("status", "DOWN");
      result.put("error", ex.getMessage());
    }
    return result;
  }

  private Map<String, Object> checkFlyway() {
    Map<String, Object> result = new LinkedHashMap<>();
    try {
      Map<String, Object> row =
          jdbcClient
              .sql(
                  """
                  SELECT TOP 1
                      version,
                      description,
                      success
                  FROM dbo.flyway_schema_history
                  WHERE success = 1
                  ORDER BY installed_rank DESC
                  """)
              .query()
              .singleRow();
      result.put("status", "UP");
      result.put("latestVersion", row.get("version"));
      result.put("latestDescription", row.get("description"));
    } catch (Exception ex) {
      result.put("status", "DOWN");
      result.put("error", ex.getMessage());
    }
    return result;
  }

  private Map<String, Object> checkRedis() {
    Map<String, Object> result = new LinkedHashMap<>();
    String probeKey = "health:smoke:" + UUID.randomUUID();
    try {
      redisTemplate.opsForValue().set(probeKey, "ok", Duration.ofSeconds(10));
      String value = redisTemplate.opsForValue().get(probeKey);
      redisTemplate.delete(probeKey);
      result.put("status", "ok".equals(value) ? "UP" : "DOWN");
    } catch (Exception ex) {
      result.put("status", "DOWN");
      result.put("error", ex.getMessage());
    }
    return result;
  }
}
