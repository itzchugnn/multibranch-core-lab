# System Architecture (LAB 1)

> Status: **Phase 1 Complete** (`V2__core_schema.sql`, LAB 3 Read-Only Views, and deterministic `SQLServerBulkCopy` Seeder verified) — Sequence diagrams and API flow specs will be added in Phase 2–3.

## Architectural Decisions Locked
- **Data Access:** Pure Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`) + Flyway SQL (no hidden ORM SQL).
- **Database Isolation:** MS SQL Server 2022 Developer Edition with `READ_COMMITTED_SNAPSHOT ON` (RCSI) + explicit `WITH (UPDLOCK, ROWLOCK)` for Pessimistic Locking.
- **Optimistic Concurrency:** Explicit `version INT NOT NULL DEFAULT 0` + bounded retry with exponential backoff.
- **Lock Strategy Switching:** Controlled via `APP_LOCK_STRATEGY` and optional `X-Lock-Strategy` header (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`) active **only** in `test` and `bench` profiles.
- **Idempotency:** Scoped by `(member_id, idempotency_key)` with SHA-256 request payload hash (`422` on mismatch, `409` + `Retry-After` while `IN_PROGRESS`).
- **Domain Integrity & Edge-Case Rules:**
  - `AccessDevices` (`device_type`, `zone_category`) matched against `ServicePackages`/`ScheduleSlots` (`service_category`); auto-subscription selection prioritizes `TIME_BASED` over `SESSION_BASED`, then `end_date ASC`.
  - Facility presence (`CheckInLogs`, unique open session per member) decoupled from class attendance (`Bookings.status = 'ATTENDED'`, `attended_at`) to support Gym→Yoga combos without double session deduction.
  - Stale open `CheckInLogs` (> 12h or prior branch-local day) auto-closed (`checkout_status = 'AUTO_CLOSED'`) with capped duration before opening a new session.
  - Re-booking after `CANCELED` supported via Filtered Unique Index `Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')`; late cancellations (< 2h) release `booked_count - 1` with `refunded = false`; bookings enforce `subscription.end_date >= slot.start_time` (branch-local date).
  - Historical revenue frozen in `PaymentTransactions.amount_paid` (`subscription_id NULL` iff `status = 'FAILED'`); all DB timestamps stored in UTC with `Branches.timezone` + `utc_offset_minutes` applied only in `SELECT`/`GROUP BY` to keep `WHERE` predicates SARGable.
- **Cross-LAB Reuse:** `Branches`, `Staff` (+ `StaffSkills`, `StaffEligibleBranches`) for LAB 2; 4 PII-free Read-Only Views exposing `branch_id` + least-privilege `lab_ai_readonly` login for LAB 3.
