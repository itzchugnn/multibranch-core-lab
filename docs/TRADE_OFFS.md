# Engineering Trade-Offs Log

> Captures concrete technical trade-offs made across LAB 1 for architectural review and interviews.

1. **Spring JDBC (`JdbcClient`) vs Spring Data JPA:** Chosen pure Spring JDBC to maintain 1-to-1 visibility into T-SQL locking hints (`UPDLOCK`, `ROWLOCK`), execution plans, and Keyset Pagination without Hibernate proxy/cache side effects.
2. **RCSI (`READ_COMMITTED_SNAPSHOT ON`) vs Default SQL Server `READ COMMITTED`:** Enabled RCSI so analytical reads (`Q1`–`Q4`) do not acquire shared locks that block check-in/booking writes, while hot write transactions opt into explicit row update locks.
3. **Explicit `version INT` vs SQL Server `ROWVERSION`:** Chosen `INT` for transparent debugging, clean JSON/JDBC assertions in tests, and portability without binary byte-array conversions.
4. **Java `SQLServerBulkCopy` vs Python + `bcp`:** Chosen in-repo Java BulkCopy to keep a single runtime toolchain and stream ~4.8M deterministic rows directly into SQL Server without multi-GB intermediate CSV files.
5. **Facility Presence (`CheckInLogs`) vs Class Attendance (`Bookings.status = 'ATTENDED'`):** Decoupled physical gate entry from studio class attendance so multi-package members (e.g., Gym + Yoga combo) keep a single active facility check-in while still confirming studio classes without double-deducting sessions or violating the open-session unique index.
6. **Stale Open Session Auto-Close (> 12h or Prior Branch-Local Day):** Automatically closes forgotten check-outs (`checkout_status = 'AUTO_CLOSED'`) with a bounded synthetic `checkout_time` on next check-in rather than permanently locking out the member or skewing average session duration analytics.
7. **Frozen `PaymentTransactions.amount_paid` + UTC Storage with `Branches.timezone` & `utc_offset_minutes`:** Storing historical paid amounts directly on transactions (with `subscription_id NULL` iff `status = 'FAILED'`) guarantees immutable revenue reporting (`Q1`, `vw_BranchRevenueMonthly`) even when catalog `list_price` changes. Persisting timestamps in UTC while storing IANA `timezone` (for Java `ZoneId`) and `utc_offset_minutes` (used only in `SELECT`/`GROUP BY` projections) keeps all time-range `WHERE` predicates SARGable for Scenario B index seeks.
8. **Uniform `BranchPackages` Expansion & Post-BulkCopy Trusted Constraints:** Populating all 20 branch mappings in `BranchPackages` for `ALL_BRANCHES` packages eliminates `OR` branches in eligibility `JOIN`s. Running `ALTER TABLE ... WITH CHECK CHECK CONSTRAINT ALL` and `UPDATE STATISTICS` after `SQLServerBulkCopy` guarantees `is_not_trusted = 0` and fresh histograms for the SQL Server Query Optimizer.

## Explicit Scope Boundaries (Assumptions / Future Scope Outside LAB 1)
To stay focused on high-concurrency DB engineering, indexing, and caching without over-engineering business workflows, the following edge cases are intentionally deferred outside LAB 1:
- **Mistake Grace Period:** Refunding a walk-in session if a member checks out within 5–10 minutes of entering by mistake.
- **Anti-Fraud Impossible Travel:** Detecting shared membership cards checked in at two distant branches within an impossible travel window.
- **Subscription Lifecycle Extensions:** Subscription freeze/hold (`FROZEN`), plan upgrades/downgrades, ownership transfers, and early-renewal date stacking.
- **Mass Class Cancellation:** Instructor-initiated sudden class cancellation triggering bulk booking cancellations and session refunds.
- **Cross-Branch Travel Buffer:** Enforcing minimum travel-time gaps between two consecutive bookings at different branches.
