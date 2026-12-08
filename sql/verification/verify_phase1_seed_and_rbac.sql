-- Phase 1 Verification Script:
--   1. Table row counts
--   2. Trusted constraints check (is_not_trusted = 0 for all FKs and CHECKs)
--   3. Core invariants (ScheduleSlots.booked_count, PaymentTransactions FAILED/NULL, OPEN check-ins, ALL_BRANCHES)
--   4. Distribution verification (Branch tiers, Local peak hours 17:00-19:59, Weekend vs Weekday)
--   5. LAB 3 Read-Only Views accessibility & RBAC denial test for $(READONLY_USER)

SET NOCOUNT ON;

PRINT '=== 1. TABLE ROW COUNTS ===';
SELECT
    t.name AS table_name,
    SUM(p.rows) AS row_count
FROM sys.tables t
INNER JOIN sys.schemas s ON s.schema_id = t.schema_id
INNER JOIN sys.partitions p ON p.object_id = t.object_id AND p.index_id IN (0, 1)
WHERE s.name = 'dbo' AND t.name NOT IN ('flyway_schema_history', 'SystemMetadata')
GROUP BY t.name
ORDER BY t.name;

PRINT '=== 2. UNTRUSTED CONSTRAINTS CHECK (EXPECT 0) ===';
SELECT
    (SELECT COUNT(*) FROM sys.foreign_keys WHERE is_not_trusted = 1) AS untrusted_fks,
    (SELECT COUNT(*) FROM sys.check_constraints WHERE is_not_trusted = 1) AS untrusted_checks;

PRINT '=== 3. DATA INVARIANTS CHECK (EXPECT ALL 0) ===';
SELECT
    (
        SELECT COUNT(*)
        FROM dbo.ScheduleSlots s
        LEFT JOIN (
            SELECT slot_id, COUNT(*) AS active_cnt
            FROM dbo.Bookings
            WHERE status IN ('CONFIRMED', 'ATTENDED', 'NO_SHOW')
            GROUP BY slot_id
        ) b ON b.slot_id = s.slot_id
        WHERE s.booked_count <> ISNULL(b.active_cnt, 0)
    ) AS booked_count_mismatches,
    (
        SELECT COUNT(*)
        FROM dbo.PaymentTransactions
        WHERE (status = 'FAILED' AND subscription_id IS NOT NULL)
           OR (status IN ('SUCCESS', 'REFUNDED') AND subscription_id IS NULL)
    ) AS payment_sub_link_violations,
    (
        SELECT COUNT(*)
        FROM dbo.CheckInLogs
        WHERE checkout_status = 'OPEN'
          AND checkin_time < DATEADD(HOUR, -4, SYSUTCDATETIME())
    ) AS stale_open_checkins,
    (
        SELECT COUNT(*)
        FROM dbo.ServicePackages sp
        WHERE sp.scope_type = 'ALL_BRANCHES'
          AND (SELECT COUNT(*) FROM dbo.BranchPackages bp WHERE bp.package_id = sp.package_id)
              <> (SELECT COUNT(*) FROM dbo.Branches)
    ) AS incomplete_all_branch_mappings;

PRINT '=== 4A. CHECK-IN DISTRIBUTION BY BRANCH TIER ===';
SELECT
    b.tier,
    COUNT(*) AS checkins,
    CAST(100.0 * COUNT(*) / SUM(COUNT(*)) OVER () AS DECIMAL(5,2)) AS pct
FROM dbo.CheckInLogs c
INNER JOIN dbo.Branches b ON b.branch_id = c.branch_id
GROUP BY b.tier
ORDER BY checkins DESC;

PRINT '=== 4B. CHECK-IN DISTRIBUTION BY LOCAL HOUR BUCKET ===';
SELECT
    CASE
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 6 AND 8 THEN '06-08 Morning'
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 9 AND 16 THEN '09-16 Midday'
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 17 AND 19 THEN '17-19 Evening Peak'
        ELSE '20-21 Late Evening'
    END AS hour_bucket,
    COUNT(*) AS checkins,
    CAST(100.0 * COUNT(*) / SUM(COUNT(*)) OVER () AS DECIMAL(5,2)) AS pct
FROM dbo.CheckInLogs c
INNER JOIN dbo.Branches b ON b.branch_id = c.branch_id
WHERE c.checkin_type = 'WALK_IN' AND c.checkout_status <> 'OPEN'
GROUP BY
    CASE
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 6 AND 8 THEN '06-08 Morning'
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 9 AND 16 THEN '09-16 Midday'
        WHEN DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) BETWEEN 17 AND 19 THEN '17-19 Evening Peak'
        ELSE '20-21 Late Evening'
    END
ORDER BY checkins DESC;

PRINT '=== 4C. WEEKEND VS WEEKDAY DAILY AVERAGE CHECK-INS ===';
WITH Daily AS (
    SELECT
        CAST(DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time) AS DATE) AS local_date,
        CASE
            WHEN (DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) >= 5
                THEN 'WEEKEND'
            ELSE 'WEEKDAY'
        END AS day_type,
        COUNT(*) AS cnt
    FROM dbo.CheckInLogs c
    INNER JOIN dbo.Branches b ON b.branch_id = c.branch_id
    WHERE c.checkin_type = 'WALK_IN' AND c.checkout_status <> 'OPEN'
    GROUP BY
        CAST(DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time) AS DATE),
        CASE
            WHEN (DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) >= 5
                THEN 'WEEKEND'
            ELSE 'WEEKDAY'
        END
)
SELECT
    day_type,
    COUNT(*) AS num_days,
    AVG(CAST(cnt AS DECIMAL(10,2))) AS avg_daily_checkins
FROM Daily
GROUP BY day_type;

PRINT '=== 5. LAB 3 READONLY USER RBAC VERIFICATION ===';
IF DATABASE_PRINCIPAL_ID(N'$(READONLY_USER)') IS NOT NULL
BEGIN
    EXECUTE AS USER = '$(READONLY_USER)';
    BEGIN TRY
        DECLARE @v1 INT = (SELECT COUNT(*) FROM (SELECT TOP 1 branch_id FROM dbo.vw_BranchRevenueMonthly) t);
        DECLARE @v2 INT = (SELECT COUNT(*) FROM (SELECT TOP 1 branch_id FROM dbo.vw_CheckInPeakHours) t);
        DECLARE @v3 INT = (SELECT COUNT(*) FROM (SELECT TOP 1 branch_id FROM dbo.vw_SubscriptionStatus) t);
        DECLARE @v4 INT = (SELECT COUNT(*) FROM (SELECT TOP 1 branch_id FROM dbo.vw_SlotUtilization) t);
        PRINT 'PASS: $(READONLY_USER) read all 4 LAB 3 views successfully.';
    END TRY
    BEGIN CATCH
        REVERT;
        THROW;
    END CATCH;

    BEGIN TRY
        DECLARE @blocked INT;
        SELECT TOP 1 @blocked = member_id FROM dbo.Members;
        REVERT;
        RAISERROR('FAIL: $(READONLY_USER) was unexpectedly allowed to SELECT dbo.Members!', 16, 1);
    END TRY
    BEGIN CATCH
        PRINT 'PASS: $(READONLY_USER) blocked from dbo.Members with error ' + CAST(ERROR_NUMBER() AS VARCHAR(10)) + ': ' + ERROR_MESSAGE();
    END CATCH;

    BEGIN TRY
        DECLARE @blockedTx BIGINT;
        SELECT TOP 1 @blockedTx = transaction_id FROM dbo.PaymentTransactions;
        REVERT;
        RAISERROR('FAIL: $(READONLY_USER) was unexpectedly allowed to SELECT dbo.PaymentTransactions!', 16, 1);
    END TRY
    BEGIN CATCH
        PRINT 'PASS: $(READONLY_USER) blocked from dbo.PaymentTransactions with error ' + CAST(ERROR_NUMBER() AS VARCHAR(10)) + ': ' + ERROR_MESSAGE();
    END CATCH;
    REVERT;
END
ELSE
BEGIN
    PRINT 'SKIP: Principal $(READONLY_USER) not found.';
END
GO
