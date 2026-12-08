---
trigger: model_decision
description: Apply when writing or modifying T-SQL migrations, indexes, views, JDBC repositories, or MS SQL Server locking logic.
---

# MS SQL Server & T-SQL Standards

## 1. Integrity & Constraints at the Database Level
- Enforce critical invariants inside MS SQL Server, never in Java alone:
  - `CHECK (remaining_sessions >= 0)` on `MemberSubscriptions`.
  - `CHECK (booked_count >= 0 AND booked_count <= max_capacity)` on `ScheduleSlots`.
  - Filtered Unique Index `Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')`.
  - Filtered Unique Indexes on `CheckInLogs`: `(member_id) WHERE checkout_time IS NULL` and `(booking_id) WHERE booking_id IS NOT NULL`.
  - `PaymentTransactions` nullable `subscription_id` check: `(status = 'FAILED' AND subscription_id IS NULL) OR (status IN ('SUCCESS', 'REFUNDED') AND subscription_id IS NOT NULL)`.
  - Unique constraint on `IdempotencyKeys (member_id, idempotency_key)`.
  - After bulk loads (`SQLServerBulkCopy`), always run `ALTER TABLE ... WITH CHECK CHECK CONSTRAINT ALL` (ensuring `is_not_trusted = 0`) and `UPDATE STATISTICS`.

## 2. Concurrency & Locking Discipline
- Under RCSI, plain `SELECT` does not acquire shared locks. For Pessimistic Locking paths, explicitly use `WITH (UPDLOCK, ROWLOCK)`.
- Enforce consistent **Lock Ordering** across multi-row transactions: `Member` (or `sp_getapplock` on `member_id`) -> `ScheduleSlot` -> `MemberSubscription` to eliminate circular wait deadlocks.
- In Optimistic Locking paths, perform atomic conditional updates (`WHERE id = :id AND version = :expectedVersion`), increment `version = version + 1`, and retry only on 0-row conflict with bounded exponential backoff + jitter.
- Treat SQL Server error `1205` (Deadlock Victim) as retryable with bounded exponential backoff; log retry count as a metric.

## 3. Query & Index Design (Scenario B)
- Never concatenate user input into SQL; always use bound named parameters via `JdbcClient`.
- Design Composite Indexes following **Equality -> Range -> Sort**, and use `INCLUDE (...)` columns to eliminate Key Lookups on `Q1`–`Q4`.
- Use Filtered Indexes for hot subsets (e.g., open check-ins, active subscriptions).
- For deep pagination (`Q4`), implement Keyset/Cursor pagination keyed on a deterministic tie-breaker `(created_at DESC, id DESC)`.
- Keep Baseline vs Optimized index changes isolated under `sql/optimizations/` so experiments stay 100% reproducible.

## 4. LAB 3 Read-Only Views Contract
- All 4 views (`vw_BranchRevenueMonthly`, `vw_CheckInPeakHours`, `vw_SubscriptionStatus`, `vw_SlotUtilization`) MUST expose `branch_id` and MUST NOT expose PII (`phone`, `email`, `national_id`, raw card/payment tokens).
- Grant `SELECT` to `lab_ai_readonly` exclusively on those 4 views — never on base tables.
