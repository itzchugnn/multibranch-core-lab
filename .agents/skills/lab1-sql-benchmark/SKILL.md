---
name: lab1-sql-benchmark
description: >-
  Reproducible procedure for running MS SQL Server Scenario B query benchmarks (Q1-Q4),
  collecting STATISTICS IO/TIME and .sqlplan Execution Plans before and after indexing,
  and updating docs/BENCHMARK.md strictly from measured artifacts.
---

# LAB 1 SQL Query & Index Benchmark Runbook

Use this skill when executing or verifying Scenario B (`Q1`–`Q4`) on the full ~4.5–5.0M row dataset.

## Prerequisites
1. Core stack is running (`make up`) and healthy (`make smoke`).
2. Full deterministic dataset is seeded (`make seed-full`, `SEED_RANDOM_SEED=20260401`).
3. Parameterized query scripts exist in `scripts/bench/queries/` (`q1_*.sql` through `q4_*.sql`).

## Procedure
1. **Capture Baseline (PK-only / no reporting non-clustered indexes):**
   ```bash
   make bench-baseline
   ```
   Confirm `01_drop_nonclustered_indexes.sql` ran cleanly and raw stats + plan files were saved under `docs/artifacts/plans/baseline_cold_<timestamp>/`.
2. **Analyze Baseline Bottlenecks:**
   - Extract `logical reads`, `CPU time`, and `elapsed time` from each `*_stats.txt`.
   - Inspect `*_raw_plan.txt` (or open `.sqlplan` in Azure Data Studio / SSMS) for Clustered Index Scans, Key Lookups, and Sort spills.
3. **Apply Tuned Indexes:**
   ```bash
   make bench-apply-indexes
   ```
   Verify index creation succeeded without errors and statistics are up to date (`UPDATE STATISTICS`).
4. **Capture Optimized Metrics (same cold-cache conditions):**
   ```bash
   make bench-optimized
   ```
   Optionally run warm-cache comparison via `./scripts/bench/run_query_benchmark.sh optimized warm`.
5. **Validate Targets & Record Evidence:**
   - Check whether heavy reporting queries dropped from `>1500 ms` to `<150 ms` and Logical Reads dropped by `>=80%`.
   - Copy **exact measured numbers** (no rounding up or guessing) and link the artifact paths in `docs/BENCHMARK.md` and `README.md`.
