package com.lab.core.seeder;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Bound configuration for {@code app.seed.*} properties. */
@Component
@ConfigurationProperties(prefix = "app.seed")
public class SeedProperties {

  private boolean run = false;
  private SeedProfile profile = SeedProfile.SMALL;
  private long randomSeed = 20260401L;
  private String referenceDate = "";
  private int batchSize = 10_000;

  public boolean isRun() {
    return run;
  }

  public void setRun(boolean run) {
    this.run = run;
  }

  public SeedProfile getProfile() {
    return profile;
  }

  public void setProfile(SeedProfile profile) {
    this.profile = profile;
  }

  public long getRandomSeed() {
    return randomSeed;
  }

  public void setRandomSeed(long randomSeed) {
    this.randomSeed = randomSeed;
  }

  public String getReferenceDate() {
    return referenceDate;
  }

  public void setReferenceDate(String referenceDate) {
    this.referenceDate = referenceDate;
  }

  public int getBatchSize() {
    return batchSize;
  }

  public void setBatchSize(int batchSize) {
    this.batchSize = batchSize;
  }

  /**
   * Resolves the deterministic anchor UTC date. Defaults to current UTC date so live Q2/Q3 queries
   * and 2-hour booking cutoffs align with {@code SYSUTCDATETIME()}; can be pinned via {@code
   * SEED_REFERENCE_DATE=YYYY-MM-DD}.
   */
  public LocalDate resolvedReferenceUtcDate() {
    if (referenceDate != null && !referenceDate.isBlank()) {
      return LocalDate.parse(referenceDate.trim());
    }
    return LocalDate.now(ZoneOffset.UTC);
  }
}
