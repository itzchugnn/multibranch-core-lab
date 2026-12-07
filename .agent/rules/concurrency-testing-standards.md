---
trigger: model_decision
description: Apply when writing JUnit 5 concurrency/idempotency/deadlock integration tests (*IT.java) or k6 load test scripts.
---

# Concurrency Testing & k6 Load Testing Standards

## 1. Concurrency Integration Tests (`*IT.java`)
- Run against real MS SQL Server 2022 + Redis containers via Testcontainers (with `READ_COMMITTED_SNAPSHOT ON` enabled on the test database).
- Synchronize worker threads using `CyclicBarrier` or dual `CountDownLatch` (`readyLatch` + `startLatch`) so all threads fire simultaneously rather than sequentially.
- Verify **both API outcomes and DB invariants** after all threads finish:
  - **Last-Slot Race (100 threads, 1 slot left):** Exactly `1` HTTP `201`, `99` HTTP `409`, DB `booked_count == max_capacity`, `Bookings` count == `max_capacity`.
  - **Session Deduction Race (30 threads, 1 session left):** Exactly `1` check-in created, `remaining_sessions == 0`, never negative.
  - **Concurrent Idempotent Retry (20 threads, same key):** Exactly `1` `PaymentTransactions` row and `1` `MemberSubscriptions` row; identical payload returns identical result; mismatched payload returns `422`.
  - **Deadlock Simulation & Mitigation:** Prove SQL Server error `1205` reproduces under intentionally inverted lock order, then prove `0` failures after Lock Ordering + Retry with Exponential Backoff.

## 2. k6 Load Testing (`scripts/k6/`)
- Always run k6 via Docker (`make load-read`, `make load-burst`) with container resource limits unchanged for comparable runs.
- Export raw summary JSON into `docs/artifacts/k6-results/` using descriptive filenames including mode and cache state (e.g., `read_heavy_baseline.json`, `read_heavy_indexed_redis.json`).
- Record `RPS`, `p50`, `p95`, `p99`, `5xx` error rate, and DB container CPU/RAM snapshot (`docker stats --no-stream`) alongside each run.
