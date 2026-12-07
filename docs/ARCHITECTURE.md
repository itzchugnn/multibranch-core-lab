# System Architecture (LAB 1)

> Status: **Scaffold ready** — Detailed sequence diagrams and component specs will be populated in Phase 1–3.

## Architectural Decisions Locked
- **Data Access:** Pure Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`) + Flyway SQL (no hidden ORM SQL).
- **Database Isolation:** MS SQL Server 2022 Developer Edition with `READ_COMMITTED_SNAPSHOT ON` (RCSI) + explicit `WITH (UPDLOCK, ROWLOCK)` for Pessimistic Locking.
- **Optimistic Concurrency:** Explicit `version INT NOT NULL DEFAULT 0` + bounded retry with exponential backoff.
- **Lock Strategy Switching:** Controlled via `APP_LOCK_STRATEGY` and optional `X-Lock-Strategy` header (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`) active **only** in `test` and `bench` profiles.
- **Idempotency:** Scoped by `(member_id, idempotency_key)` with SHA-256 request payload hash (`422` on mismatch, `409` + `Retry-After` while `IN_PROGRESS`).
- **Cross-LAB Reuse:** `Branches`, `Staff` (+ skills & eligible transfer branches) for LAB 2; 4 PII-free Read-Only Views exposing `branch_id` + least-privilege `lab_ai_readonly` login for LAB 3.
