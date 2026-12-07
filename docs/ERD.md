# Entity-Relationship Diagram & Schema Contract

> Status: **Pending Phase 1 (`V2__core_schema.sql`)**

## Planned Table Groups (~4.5M–5.0M rows target)
1. **Catalog:** `Branches`, `ServicePackages`, `BranchPackages`, `AccessDevices`
2. **People (LAB 2-ready):** `Members`, `Staff`, `StaffSkills`, `StaffEligibleBranches`
3. **Core Business:** `MemberSubscriptions` (with `version INT`), `ScheduleSlots` (with `version INT`), `Bookings`
4. **High-Volume Logs:** `CheckInLogs` (~2.5M rows), `PaymentTransactions` (~500k rows)
5. **Technical:** `IdempotencyKeys`
6. **LAB 3 Read-Only Views (No PII, includes `branch_id`):**
   - `vw_BranchRevenueMonthly`
   - `vw_CheckInPeakHours`
   - `vw_SubscriptionStatus`
   - `vw_SlotUtilization`
