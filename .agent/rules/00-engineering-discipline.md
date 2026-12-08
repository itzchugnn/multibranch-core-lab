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
- **Session Deduction & Domain Rules (Locked):**
  - **Device/Zone & Category Matching:** `AccessDevices` carries `device_type` (`MAIN_GATE` | `STUDIO_SCANNER` | `RECEPTION_POS`) and `zone_category` (`GYM` | `YOGA` | `PILATES` | `PT` | `ALL`). `ServicePackages` and `ScheduleSlots` carry `service_category` (`GYM` | `YOGA` | `PILATES` | `PT` | `ALL_ACCESS`). Auto-selecting a subscription (when `subscription_id` is omitted) filters by branch, active validity, remaining sessions, and matching `service_category` (or `ALL_ACCESS`), prioritizing `TIME_BASED` over `SESSION_BASED`, then `end_date ASC`.
  - **Facility Presence vs Class Attendance:** `CheckInLogs` tracks facility presence (enforcing `WHERE checkout_time IS NULL` unique per `member_id`). Booking deducts 1 session immediately; class check-in (`booking_id` or `STUDIO_SCANNER` in `[start_time - 30m, start_time + 15m]`) sets `Bookings.status = 'ATTENDED'` (`attended_at`) without deducting again. If the member already has an open `CheckInLogs` (e.g., Gym→Yoga combo), `STUDIO_SCANNER` only marks the booking `ATTENDED` without creating a second `CheckInLogs` row.
  - **Stale Open Session Auto-Close:** If an open `CheckInLogs` session is > 12 hours old or from a prior branch-local day at check-in, auto-close it (`checkout_status = 'AUTO_CLOSED'`) with a capped `checkout_time` before opening the new session; return `409 Conflict` only for recent duplicate check-ins.
  - **Cancellation & Re-booking:** Use Filtered Unique Index `Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')` so members can re-book after `CANCELED` while blocking duplicates after attendance. Late cancellations (< 2h before `start_time`) still release `booked_count - 1` with `refunded = false`; cancellations >= 2h refund 1 session (`refunded = true`).
  - **Slot Expiry Boundary:** Booking must verify `subscription.end_date >= slot.start_time` (in branch local date), not only `end_date >= NOW()`.
  - **Historical Revenue & Branch Timezone:** `PaymentTransactions` freezes `amount_paid` with `status` (`SUCCESS` | `FAILED` | `REFUNDED`) and enforces nullable `subscription_id` (`NULL` iff `status = 'FAILED'`); `Q1` and `vw_BranchRevenueMonthly` aggregate `amount_paid` for `SUCCESS` rows only. Persist DB timestamps in UTC (`DATETIME2`) and use `Branches.timezone` (default `Asia/Ho_Chi_Minh`) + `utc_offset_minutes` for local-day expiry and `SELECT`/`GROUP BY` peak-hour bucketing while keeping all `WHERE` predicates SARGable on raw UTC columns.
- **Cross-LAB Contracts:** Preserve full LAB 2 `Staff`/`StaffSkills`/`StaffEligibleBranches` schema and all 4 PII-free LAB 3 Read-Only Views exposing `branch_id`.

## 2. Strict Benchmark & Measurement Integrity
- **NEVER fabricate, guess, or extrapolate benchmark metrics** (elapsed ms, Logical Reads, RPS, p50/p95/p99 latency, error rate, CPU/RAM usage, or test counts).
- Every metric added to `README.md` or `docs/BENCHMARK.md` MUST come verbatim from an executed local run with raw output saved under `docs/artifacts/`.
- If an experiment has not been run yet, write `Pending` — never fill placeholder numbers that look like real measurements.

## 3. Execution & Verification Hygiene
- Run `make lint` and relevant tests (`make test-unit` / `make test-concurrency`) before claiming any task is complete.
- Keep all scripts (`*.sh`, `*.sql`, `Makefile`) with LF line endings for WSL2/Docker compatibility.
- Keep Docker resource limits intact so benchmarks remain stable on a 16 GB RAM host.
