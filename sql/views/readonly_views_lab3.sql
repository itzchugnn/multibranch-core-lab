-- LAB 3 Read-Only Views & Least-Privilege Grants (Decision 4A)
-- Contract:
--   1. Views required by LAB 3:
--      - dbo.vw_BranchRevenueMonthly
--      - dbo.vw_CheckInPeakHours
--      - dbo.vw_SubscriptionStatus
--      - dbo.vw_SlotUtilization
--   2. Every view MUST expose `branch_id` for SQL AST RBAC enforcement.
--   3. Every view MUST strictly exclude PII (phone, email, national ID, raw payment details).
--   4. Grant SELECT ONLY on these 4 views to $(READONLY_USER) (e.g., lab_ai_readonly).
--
-- Implemented in Phase 1 right after V2__core_schema.sql.
SET NOCOUNT ON;
PRINT '[views] LAB 3 Read-Only Views placeholder.';
