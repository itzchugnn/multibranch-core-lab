package com.lab.core.seeder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * CLI entry point triggered when {@code APP_SEED_RUN=true} (e.g., via {@code make seed-small} or
 * {@code make seed-full}).
 */
@Component
@ConditionalOnProperty(name = "app.seed.run", havingValue = "true")
public class SeedCommandLineRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(SeedCommandLineRunner.class);

  private final DatabaseSeeder databaseSeeder;
  private final SeedProperties seedProperties;

  public SeedCommandLineRunner(DatabaseSeeder databaseSeeder, SeedProperties seedProperties) {
    this.databaseSeeder = databaseSeeder;
    this.seedProperties = seedProperties;
  }

  @Override
  public void run(ApplicationArguments args) throws Exception {
    DatabaseSeeder.SeedSummary summary =
        databaseSeeder.seed(
            seedProperties.getProfile(),
            seedProperties.getRandomSeed(),
            seedProperties.resolvedReferenceUtcDate(),
            seedProperties.getBatchSize());

    LOG.info("=== Seed Summary ({}) ===", summary.profile());
    summary.tableRowCounts().forEach((table, count) -> LOG.info("  {}: {}", table, count));
    LOG.info("  TOTAL ROWS: {}", summary.totalRows());
    LOG.info("  UNTRUSTED CONSTRAINTS: {}", summary.untrustedConstraints());
    LOG.info("  ELAPSED: {} ms", summary.elapsedMs());
  }
}
