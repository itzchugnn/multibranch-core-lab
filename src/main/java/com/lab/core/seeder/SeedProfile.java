package com.lab.core.seeder;

/** Deterministic dataset scale profiles for local/CI testing (SMALL) and benchmarks (FULL). */
public enum SeedProfile {
  SMALL(20, 50, 5_000, 100, 10_000, 8_000, 26_000, 40_000, 10_000),
  FULL(20, 50, 100_000, 500, 300_000, 200_000, 1_200_000, 2_500_000, 500_000);

  private final int branches;
  private final int packages;
  private final int members;
  private final int staff;
  private final int subscriptions;
  private final int scheduleSlots;
  private final int bookings;
  private final int checkIns;
  private final int paymentTransactions;

  SeedProfile(
      int branches,
      int packages,
      int members,
      int staff,
      int subscriptions,
      int scheduleSlots,
      int bookings,
      int checkIns,
      int paymentTransactions) {
    this.branches = branches;
    this.packages = packages;
    this.members = members;
    this.staff = staff;
    this.subscriptions = subscriptions;
    this.scheduleSlots = scheduleSlots;
    this.bookings = bookings;
    this.checkIns = checkIns;
    this.paymentTransactions = paymentTransactions;
  }

  public int branches() {
    return branches;
  }

  public int packages() {
    return packages;
  }

  public int members() {
    return members;
  }

  public int staff() {
    return staff;
  }

  public int subscriptions() {
    return subscriptions;
  }

  public int scheduleSlots() {
    return scheduleSlots;
  }

  public int bookings() {
    return bookings;
  }

  public int checkIns() {
    return checkIns;
  }

  public int paymentTransactions() {
    return paymentTransactions;
  }
}
