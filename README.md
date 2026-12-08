# Multi-Branch High-Concurrency Core Backend & MS SQL Server Lab (LAB 1)

Production-grade backend and database engineering lab simulating a **15–20 branch service/fitness chain serving 100,000+ members and ~4.5–5.0 million transactional records**.

Designed around reproducible experiments with quantitative before/after evidence across three pillars:
1. **Concurrency & Data Integrity:** Preventing double booking, lost updates on session deduction, duplicate payments (`Idempotency-Key`), and resolving deadlocks (Lock Ordering + Exponential Backoff), comparing **Pessimistic (`UPDLOCK, ROWLOCK`)** vs **Optimistic (`version INT`)** locking.
2. **MS SQL Server Query & Index Tuning:** Optimizing 4 heavy multi-branch reporting and deep-pagination queries (`Q1`–`Q4`) from **>1,500 ms to <150 ms** and **≥80% Logical Reads reduction** using Composite, Covering (`INCLUDE`), Filtered Indexes, and Keyset Pagination.
3. **Redis Caching & k6 Load Testing:** Cache-Aside with deterministic invalidation verified under Read-Heavy (80/20) and Burst Booking (200–500 VUs) workloads.

---

## Key Benchmark Highlights

> *Status: Phase 1 complete (`V2__core_schema.sql`, LAB 3 Read-Only Views, and `SQLServerBulkCopy` Seeder verified). Benchmark rows below remain `Pending` until Scenarios A–C are executed with raw evidence saved in [`docs/artifacts/`](docs/artifacts/).*

| Experiment | Metric | Baseline | Optimized | Evidence |
| :--- | :--- | :---: | :---: | :--- |
| Scenario A: Last-Slot Booking Race (100 concurrent) | Overbooking count | Pending | Pending (`0` target) | `mvn verify` |
| Scenario B: `Q1`–`Q4` Analytical & Deep Pagination | Elapsed / Logical Reads | Pending | Pending (`<150ms`, `-80%` reads) | [`docs/BENCHMARK.md`](docs/BENCHMARK.md) |
| Scenario C: k6 Read-Heavy + Burst Booking | RPS / p95 / 5xx Rate | Pending | Pending | [`docs/artifacts/k6-results/`](docs/artifacts/k6-results/) |

---

## Tech Stack

- **Backend:** Java 21 LTS, Spring Boot 3.4, Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`), HikariCP
- **Database:** MS SQL Server 2022 Developer Edition (RCSI enabled, Query Store enabled), Flyway
- **Cache:** Redis 7.4 (Spring Data Redis / Lettuce)
- **Testing & Benchmarking:** JUnit 5, Testcontainers (MSSQL + Redis), `sqlcmd` (`STATISTICS IO/TIME` & `.sqlplan`), Grafana k6
- **Observability (Optional Profile):** Spring Actuator, Micrometer, Prometheus, Grafana

---

## Quickstart & Environment Smoke Test

> **Windows 11 + WSL2 Tip:** Clone this repository inside your native WSL2 filesystem (e.g., `~/projects/multibranch-core-lab`) instead of `/mnt/c/...` (NTFS/OneDrive) to avoid 5–10x I/O slowdown during Docker builds and 5M-row benchmarks.

### Prerequisites
- Docker Desktop (WSL2 backend enabled)
- WSL2 Ubuntu with OpenJDK 21, `make`, `git`, `curl`, `jq` (optional local `mvn`)
- Azure Data Studio or SSMS (to visually inspect exported `.sqlplan` files)

### 1. Boot the Core Stack
```bash
cp .env.example .env
make up
```

### 2. Run the Infrastructure Smoke Check
```bash
make smoke
```
Expected verification:
- `/actuator/health` returns `"status": "UP"` with both `db` and `redis` healthy.
- `/api/v1/health/smoke` confirms MS SQL Server 2022 Developer Edition, `rcsiEnabled: true`, `queryStoreEnabled: true`, Flyway migrations `V1`–`V2` applied, and Redis read/write round-trip `UP`.

### 3. Seed Data, Apply LAB 3 Views & Verify Invariants
```bash
make seed-small    # ~100k deterministic rows + LAB 3 views (use `make seed-full` for ~4.8M benchmark dataset)
make verify-seed   # Verifies row counts, is_not_trusted=0, distributions, and lab_ai_readonly RBAC
```

### 4. Verify k6 Runner & Teardown
```bash
make load-smoke
make down
```

---

## Cross-LAB Compatibility
- **LAB 2 (Workforce Scheduling):** Pre-structured `Branches`, `Staff`, `StaffSkills`, `StaffEligibleBranches`, and check-in hourly density logs.
- **LAB 3 (Secure Ops AI Assistant):** 4 PII-free Read-Only Views (`vw_BranchRevenueMonthly`, `vw_CheckInPeakHours`, `vw_SubscriptionStatus`, `vw_SlotUtilization`) exposing `branch_id`, backed by the least-privilege `lab_ai_readonly` SQL login.

---

## Documentation
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — System design, concurrency strategies, and locked decisions
- [`docs/ERD.md`](docs/ERD.md) — Core schema, DB constraints, and LAB 2/3 contract
- [`docs/BENCHMARK.md`](docs/BENCHMARK.md) — Full experimental methodology and measured results
- [`docs/TRADE_OFFS.md`](docs/TRADE_OFFS.md) — Engineering trade-off analysis
