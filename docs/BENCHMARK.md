# Benchmark & Experimental Results

> **Integrity Rule:** Every figure in this file MUST come from an actual local run with recorded timestamp, dataset size, hardware/Docker limits, and raw artifacts stored under `docs/artifacts/`. Never insert placeholder estimates as measured results.

## 1. Test Environment Metadata
- **Host:** Windows 11 + WSL2 Ubuntu (16 GB host RAM, WSL2 capped at 10 GB)
- **Containers:** SQL Server 2022 CU16 (`4.5 GB` / `3 vCPU`, `MSSQL_MEMORY_LIMIT_MB=4096`), Spring Boot App (`1.5 GB` / `2 vCPU`), Redis 7.4 (`384 MB` / `0.5 vCPU`)
- **Dataset Seed:** `SEED_RANDOM_SEED=20260401`, `SEED_PROFILE=FULL` (~4.8M total rows)

## 2. Scenario A — Concurrency & Idempotency Verification
*(To be populated after Phase 2/3 integration tests)*

## 3. Scenario B — Query Optimization (`Q1`–`Q4`)
*(To be populated after Phase 3 `make bench-baseline` vs `make bench-optimized`)*

## 4. Scenario C — Pessimistic vs Optimistic & k6 + Redis Load Tests
*(To be populated after Phase 4 `make load-read` and `make load-burst`)*
