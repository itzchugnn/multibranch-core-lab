-- LAB 3 Read-Only Views & Least-Privilege Grants
-- Contract:
--   1. Views required by LAB 3:
--      - dbo.vw_BranchRevenueMonthly
--      - dbo.vw_CheckInPeakHours
--      - dbo.vw_SubscriptionStatus
--      - dbo.vw_SlotUtilization
--   2. Every view MUST expose `branch_id` for SQL AST RBAC enforcement (`WHERE branch_id IN (...)`).
--   3. Every view MUST strictly exclude PII (full_name, phone, email, national_id, gateway_ref).
--   4. Local timezone conversion (`DATEADD(MINUTE, b.utc_offset_minutes, ...)`) is applied ONLY in
--      SELECT/GROUP BY projections and local-date `days_remaining` calculation; WHERE filters stay
--      on raw UTC columns or indexed predicates to preserve SARGability.
--   5. Grant SELECT ONLY on these 4 views to $(READONLY_USER) (e.g., lab_ai_readonly).

SET NOCOUNT ON;
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

-- 1. Monthly Revenue by Branch & Service Category (frozen amount_paid, SUCCESS only)
CREATE OR ALTER VIEW dbo.vw_BranchRevenueMonthly AS
SELECT
    pt.branch_id,
    b.branch_code,
    b.branch_name,
    b.city,
    CONVERT(CHAR(7), DATEADD(MINUTE, b.utc_offset_minutes, pt.paid_at), 120) AS year_month,
    sp.service_category,
    COUNT_BIG(*) AS transaction_count,
    SUM(pt.amount_paid) AS total_revenue,
    SUM(CASE WHEN pt.transaction_type = 'NEW_PURCHASE' THEN pt.amount_paid ELSE CAST(0.00 AS DECIMAL(12,2)) END)
        AS new_purchase_revenue,
    SUM(CASE WHEN pt.transaction_type = 'RENEWAL' THEN pt.amount_paid ELSE CAST(0.00 AS DECIMAL(12,2)) END)
        AS renewal_revenue
FROM dbo.PaymentTransactions pt
INNER JOIN dbo.Branches b ON b.branch_id = pt.branch_id
INNER JOIN dbo.ServicePackages sp ON sp.package_id = pt.package_id
WHERE pt.status = 'SUCCESS'
GROUP BY
    pt.branch_id,
    b.branch_code,
    b.branch_name,
    b.city,
    CONVERT(CHAR(7), DATEADD(MINUTE, b.utc_offset_minutes, pt.paid_at), 120),
    sp.service_category;
GO

-- 2. Branch-Local Check-In Density by Date & Hour (ISO day_of_week: 1=Mon..7=Sun, DATEFIRST-independent)
CREATE OR ALTER VIEW dbo.vw_CheckInPeakHours AS
SELECT
    c.branch_id,
    b.branch_code,
    b.branch_name,
    CAST(DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time) AS DATE) AS checkin_date,
    CAST(((DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) + 1) AS TINYINT)
        AS day_of_week,
    CASE
        WHEN (DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) >= 5
            THEN CAST(1 AS BIT)
        ELSE CAST(0 AS BIT)
    END AS is_weekend,
    CAST(DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) AS TINYINT) AS hour_of_day,
    COUNT_BIG(*) AS total_checkins,
    SUM(CASE WHEN c.checkin_type = 'WALK_IN' THEN 1 ELSE 0 END) AS walkin_checkins,
    SUM(CASE WHEN c.checkin_type = 'BOOKING' THEN 1 ELSE 0 END) AS booking_checkins,
    SUM(CASE WHEN c.checkout_status = 'AUTO_CLOSED' THEN 1 ELSE 0 END) AS auto_closed_count,
    CAST(AVG(CAST(c.duration_minutes AS DECIMAL(10,2))) AS DECIMAL(10,2)) AS avg_duration_minutes
FROM dbo.CheckInLogs c
INNER JOIN dbo.Branches b ON b.branch_id = c.branch_id
GROUP BY
    c.branch_id,
    b.branch_code,
    b.branch_name,
    CAST(DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time) AS DATE),
    CAST(((DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) + 1) AS TINYINT),
    CASE
        WHEN (DATEDIFF(DAY, '19000101', DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) % 7) >= 5
            THEN CAST(1 AS BIT)
        ELSE CAST(0 AS BIT)
    END,
    CAST(DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, c.checkin_time)) AS TINYINT);
GO

-- 3. Member Subscription Status (Zero PII: excludes full_name, phone, email, national_id)
CREATE OR ALTER VIEW dbo.vw_SubscriptionStatus AS
SELECT
    ms.subscription_id,
    ms.purchased_branch_id AS branch_id,
    b.branch_code,
    b.branch_name,
    ms.member_id,
    m.member_code,
    ms.package_id,
    sp.package_name,
    sp.service_category,
    sp.billing_type,
    ms.status,
    ms.start_date,
    ms.end_date,
    DATEDIFF(DAY, CAST(DATEADD(MINUTE, b.utc_offset_minutes, SYSUTCDATETIME()) AS DATE), ms.end_date)
        AS days_remaining,
    ms.initial_sessions,
    ms.remaining_sessions
FROM dbo.MemberSubscriptions ms
INNER JOIN dbo.Members m ON m.member_id = ms.member_id
INNER JOIN dbo.Branches b ON b.branch_id = ms.purchased_branch_id
INNER JOIN dbo.ServicePackages sp ON sp.package_id = ms.package_id;
GO

-- 4. Schedule Slot Capacity & Utilization (UTC timestamps preserved for SARGable WHERE filters)
CREATE OR ALTER VIEW dbo.vw_SlotUtilization AS
SELECT
    s.slot_id,
    s.branch_id,
    b.branch_code,
    b.branch_name,
    s.service_category,
    s.slot_type,
    s.title,
    CAST(DATEADD(MINUTE, b.utc_offset_minutes, s.start_time) AS DATE) AS slot_date,
    CAST(DATEPART(HOUR, DATEADD(MINUTE, b.utc_offset_minutes, s.start_time)) AS TINYINT) AS start_hour,
    s.start_time,
    s.end_time,
    s.max_capacity,
    s.booked_count,
    CAST(ROUND(100.0 * s.booked_count / NULLIF(s.max_capacity, 0), 2) AS DECIMAL(5,2)) AS utilization_pct,
    s.status
FROM dbo.ScheduleSlots s
INNER JOIN dbo.Branches b ON b.branch_id = s.branch_id;
GO

-- Least-Privilege Grants: ONLY SELECT on the 4 approved LAB 3 Read-Only Views
IF DATABASE_PRINCIPAL_ID(N'$(READONLY_USER)') IS NOT NULL
BEGIN
    DECLARE @grantSql NVARCHAR(MAX) = N'
        GRANT SELECT ON dbo.vw_BranchRevenueMonthly TO ' + QUOTENAME(N'$(READONLY_USER)') + N';
        GRANT SELECT ON dbo.vw_CheckInPeakHours TO ' + QUOTENAME(N'$(READONLY_USER)') + N';
        GRANT SELECT ON dbo.vw_SubscriptionStatus TO ' + QUOTENAME(N'$(READONLY_USER)') + N';
        GRANT SELECT ON dbo.vw_SlotUtilization TO ' + QUOTENAME(N'$(READONLY_USER)') + N';';
    EXEC sp_executesql @grantSql;
    PRINT '[views] Granted SELECT on 4 LAB 3 Read-Only Views to $(READONLY_USER).';
END
ELSE
BEGIN
    PRINT '[views] Warning: principal $(READONLY_USER) not found; skipped GRANT.';
END
GO
