---
name: lab1-concurrency-lab
description: >-
  Reproducible procedure for executing Scenario A (Concurrency, Idempotency, Deadlock tests)
  and Scenario C (Redis Cache-Aside and k6 Read-Heavy / Burst Booking load tests) and recording
  verified metrics into docs/BENCHMARK.md.
---

# LAB 1 Concurrency, Deadlock & k6 Load-Testing Runbook

Use this skill when running Scenario A concurrency verification or Scenario C load benchmarks.

## Part 1: Scenario A — Concurrency, Idempotency & Deadlock Tests
1. Ensure code formatting and unit tests pass:
   ```bash
   make lint
   make test-unit
   ```
2. Run the full Testcontainers concurrency integration suite:
   ```bash
   make test-concurrency
   ```
3. To inspect real MS SQL Server XML Deadlock Graphs produced during deadlock simulation:
   ```bash
   make capture-deadlocks
   ```
   Verify the exported XML in `docs/artifacts/plans/deadlock_graphs_*.xml` contains `<deadlock>` victim/owner details.

## Part 2: Scenario C — Redis Caching & k6 Load Tests
1. Confirm the app is running with the `bench` profile (`SPRING_PROFILES_ACTIVE=bench`) and full dataset seeded.
2. **Read-Heavy Comparison (80% Read / 20% Write):**
   - Run baseline with `APP_CACHE_ENABLED=false` (and baseline indexes), capture `make load-read`, rename output in `docs/artifacts/k6-results/`.
   - Enable tuned indexes + `APP_CACHE_ENABLED=true`, restart `app`, re-run `make load-read`, and save output separately.
3. **Burst Booking Comparison (Pessimistic vs Optimistic):**
   - Run `make load-burst` with `APP_LOCK_STRATEGY=PESSIMISTIC`, capture summary + `docker stats --no-stream`.
   - Switch to `APP_LOCK_STRATEGY=OPTIMISTIC`, reset test slots, re-run `make load-burst`, and compare RPS, p50/p95/p99, retry rate, and `409`/`5xx` ratios.
4. Record only exact values from the saved JSON summaries into `docs/BENCHMARK.md`.
