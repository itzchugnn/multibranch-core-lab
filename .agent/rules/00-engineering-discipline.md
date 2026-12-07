---
trigger: always_on
description: Core engineering discipline, locked architectural constraints, and strict benchmark integrity for LAB 1.
---

# Engineering Discipline & Benchmark Integrity (Always On)

## 1. Locked Architectural Decisions (Do Not Drift)
- **Data Access:** Use pure Spring JDBC (`JdbcClient` / `NamedParameterJdbcTemplate`) + Flyway SQL migrations. Do not add Spring Data JPA or Hibernate.
- **Database Engine:** MS SQL Server 2022 Developer Edition with `READ_COMMITTED_SNAPSHOT ON` (RCSI) and Query Store enabled.
- **Optimistic Locking:** Use explicit `version INT NOT NULL DEFAULT 0` columns (not binary `ROWVERSION`).
- **Lock Strategy Override:** Default comes from `APP_LOCK_STRATEGY`. HTTP header `X-Lock-Strategy` (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`) may only be honored when `app.concurrency.allow-header-override=true` (`test` and `bench` profiles only).
- **Idempotency Contract:** Scope `Idempotency-Key` by `(member_id, idempotency_key)`, validate SHA-256 hash of request payload (`422 Unprocessable Entity` on mismatch), and return `409 Conflict` with `Retry-After` if the initial request is still `IN_PROGRESS`.
- **Session Deduction Rule:** Booking deducts 1 session immediately (refunded if canceled >= 2 hours before start). Check-in with a `booking_id` confirms attendance without deducting a second time; walk-in check-in deducts 1 session.
- **Cross-LAB Contracts:** Preserve full LAB 2 `Staff`/`StaffSkills`/`StaffEligibleBranches` schema and all 4 PII-free LAB 3 Read-Only Views exposing `branch_id`.

## 2. Strict Benchmark & Measurement Integrity
- **NEVER fabricate, guess, or extrapolate benchmark metrics** (elapsed ms, Logical Reads, RPS, p50/p95/p99 latency, error rate, CPU/RAM usage, or test counts).
- Every metric added to `README.md` or `docs/BENCHMARK.md` MUST come verbatim from an executed local run with raw output saved under `docs/artifacts/`.
- If an experiment has not been run yet, write `Pending` — never fill placeholder numbers that look like real measurements.

## 3. Execution & Verification Hygiene
- Run `make lint` and relevant tests (`make test-unit` / `make test-concurrency`) before claiming any task is complete.
- Keep all scripts (`*.sh`, `*.sql`, `Makefile`) with LF line endings for WSL2/Docker compatibility.
- Keep Docker resource limits intact so benchmarks remain stable on a 16 GB RAM host.
