-- V2: Core Domain Schema for LAB 1 (High-Concurrency Multi-Branch Operations)
-- Compatible with LAB 2 (Workforce Scheduling) and LAB 3 (AI Ops Assistant Read-Only Views).
--
-- Scenario B Baseline Integrity:
--   This migration creates ONLY Clustered Primary Keys, Foreign Keys, CHECK constraints,
--   natural-key UNIQUE constraints, and mandatory Integrity Filtered Unique Indexes.
--   Non-Clustered Reporting / Lookup Indexes (IX_*) are intentionally deferred to
--   sql/optimizations/02_apply_tuned_indexes.sql to preserve a clean Baseline state.

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;

-- ============================================================================
-- 1. CATALOG & ACCESS CONTROL
-- ============================================================================

CREATE TABLE dbo.Branches (
    branch_id           SMALLINT       IDENTITY(1,1) NOT NULL,
    branch_code         VARCHAR(16)    NOT NULL,
    branch_name         NVARCHAR(100)  NOT NULL,
    city                NVARCHAR(50)   NOT NULL,
    address             NVARCHAR(200)  NOT NULL,
    tier                VARCHAR(16)    NOT NULL,
    timezone            VARCHAR(64)    NOT NULL CONSTRAINT DF_Branches_Timezone DEFAULT 'Asia/Ho_Chi_Minh',
    utc_offset_minutes  SMALLINT       NOT NULL CONSTRAINT DF_Branches_UtcOffsetMinutes DEFAULT 420,
    is_active           BIT            NOT NULL CONSTRAINT DF_Branches_IsActive DEFAULT 1,
    created_at          DATETIME2(0)   NOT NULL CONSTRAINT DF_Branches_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_Branches PRIMARY KEY CLUSTERED (branch_id),
    CONSTRAINT UQ_Branches_Code UNIQUE NONCLUSTERED (branch_code),
    CONSTRAINT CK_Branches_Tier CHECK (tier IN ('FLAGSHIP', 'STANDARD', 'COMPACT')),
    CONSTRAINT CK_Branches_UtcOffset CHECK (utc_offset_minutes BETWEEN -720 AND 840)
);

CREATE TABLE dbo.ServicePackages (
    package_id          SMALLINT       IDENTITY(1,1) NOT NULL,
    package_code        VARCHAR(24)    NOT NULL,
    package_name        NVARCHAR(120)  NOT NULL,
    service_category    VARCHAR(16)    NOT NULL,
    billing_type        VARCHAR(16)    NOT NULL,
    total_sessions      SMALLINT       NULL,
    duration_days       SMALLINT       NOT NULL,
    list_price          DECIMAL(12,2)  NOT NULL,
    scope_type          VARCHAR(16)    NOT NULL,
    is_active           BIT            NOT NULL CONSTRAINT DF_ServicePackages_IsActive DEFAULT 1,
    created_at          DATETIME2(0)   NOT NULL CONSTRAINT DF_ServicePackages_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_ServicePackages PRIMARY KEY CLUSTERED (package_id),
    CONSTRAINT UQ_ServicePackages_Code UNIQUE NONCLUSTERED (package_code),
    CONSTRAINT CK_ServicePackages_Category CHECK (service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')),
    CONSTRAINT CK_ServicePackages_BillingType CHECK (billing_type IN ('SESSION_BASED', 'TIME_BASED')),
    CONSTRAINT CK_ServicePackages_TotalSessions CHECK (
        (billing_type = 'SESSION_BASED' AND total_sessions IS NOT NULL AND total_sessions > 0)
        OR (billing_type = 'TIME_BASED' AND total_sessions IS NULL)
    ),
    CONSTRAINT CK_ServicePackages_DurationDays CHECK (duration_days > 0),
    CONSTRAINT CK_ServicePackages_ListPrice CHECK (list_price >= 0),
    CONSTRAINT CK_ServicePackages_ScopeType CHECK (scope_type IN ('SINGLE_BRANCH', 'MULTI_BRANCH', 'ALL_BRANCHES'))
);

CREATE TABLE dbo.BranchPackages (
    branch_id           SMALLINT       NOT NULL,
    package_id          SMALLINT       NOT NULL,
    is_active           BIT            NOT NULL CONSTRAINT DF_BranchPackages_IsActive DEFAULT 1,
    CONSTRAINT PK_BranchPackages PRIMARY KEY CLUSTERED (branch_id, package_id),
    CONSTRAINT FK_BranchPackages_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT FK_BranchPackages_Package FOREIGN KEY (package_id) REFERENCES dbo.ServicePackages (package_id)
);

CREATE TABLE dbo.AccessDevices (
    device_id           SMALLINT       IDENTITY(1,1) NOT NULL,
    branch_id           SMALLINT       NOT NULL,
    device_code         VARCHAR(32)    NOT NULL,
    device_type         VARCHAR(20)    NOT NULL,
    zone_category       VARCHAR(16)    NOT NULL,
    is_active           BIT            NOT NULL CONSTRAINT DF_AccessDevices_IsActive DEFAULT 1,
    installed_at        DATETIME2(0)   NOT NULL CONSTRAINT DF_AccessDevices_InstalledAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_AccessDevices PRIMARY KEY CLUSTERED (device_id),
    CONSTRAINT UQ_AccessDevices_Code UNIQUE NONCLUSTERED (device_code),
    CONSTRAINT FK_AccessDevices_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT CK_AccessDevices_Type CHECK (device_type IN ('MAIN_GATE', 'STUDIO_SCANNER', 'RECEPTION_POS')),
    CONSTRAINT CK_AccessDevices_Zone CHECK (zone_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL'))
);

-- ============================================================================
-- 2. MEMBERS & LAB 2 WORKFORCE SCHEMA
-- ============================================================================

CREATE TABLE dbo.Members (
    member_id           INT            IDENTITY(1,1) NOT NULL,
    member_code         VARCHAR(24)    NOT NULL,
    full_name           NVARCHAR(100)  NOT NULL,
    phone               VARCHAR(20)    NOT NULL,
    email               VARCHAR(120)   NOT NULL,
    national_id         VARCHAR(20)    NOT NULL,
    home_branch_id      SMALLINT       NOT NULL,
    status              VARCHAR(16)    NOT NULL CONSTRAINT DF_Members_Status DEFAULT 'ACTIVE',
    created_at          DATETIME2(0)   NOT NULL CONSTRAINT DF_Members_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_Members PRIMARY KEY CLUSTERED (member_id),
    CONSTRAINT UQ_Members_Code UNIQUE NONCLUSTERED (member_code),
    CONSTRAINT FK_Members_HomeBranch FOREIGN KEY (home_branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT CK_Members_Status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE'))
);

CREATE TABLE dbo.Staff (
    staff_id            INT            IDENTITY(1,1) NOT NULL,
    staff_code          VARCHAR(24)    NOT NULL,
    full_name           NVARCHAR(100)  NOT NULL,
    email               VARCHAR(120)   NOT NULL,
    phone               VARCHAR(20)    NOT NULL,
    primary_role        VARCHAR(24)    NOT NULL,
    home_branch_id      SMALLINT       NOT NULL,
    hourly_rate         DECIMAL(10,2)  NOT NULL,
    overtime_multiplier DECIMAL(4,2)   NOT NULL CONSTRAINT DF_Staff_OvertimeMultiplier DEFAULT 1.50,
    std_weekly_hours    TINYINT        NOT NULL CONSTRAINT DF_Staff_StdWeeklyHours DEFAULT 40,
    max_weekly_hours    TINYINT        NOT NULL CONSTRAINT DF_Staff_MaxWeeklyHours DEFAULT 52,
    is_active           BIT            NOT NULL CONSTRAINT DF_Staff_IsActive DEFAULT 1,
    hired_at            DATE           NOT NULL,
    CONSTRAINT PK_Staff PRIMARY KEY CLUSTERED (staff_id),
    CONSTRAINT UQ_Staff_Code UNIQUE NONCLUSTERED (staff_code),
    CONSTRAINT FK_Staff_HomeBranch FOREIGN KEY (home_branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT CK_Staff_PrimaryRole CHECK (
        primary_role IN ('RECEPTIONIST', 'PERSONAL_TRAINER', 'GROUP_INSTRUCTOR', 'TECHNICIAN', 'SHIFT_MANAGER')
    ),
    CONSTRAINT CK_Staff_HourlyRate CHECK (hourly_rate > 0),
    CONSTRAINT CK_Staff_OvertimeMultiplier CHECK (overtime_multiplier BETWEEN 1.00 AND 3.00),
    CONSTRAINT CK_Staff_StdWeeklyHours CHECK (std_weekly_hours > 0 AND std_weekly_hours <= 60),
    CONSTRAINT CK_Staff_MaxWeeklyHours CHECK (max_weekly_hours >= std_weekly_hours AND max_weekly_hours <= 72)
);

CREATE TABLE dbo.StaffSkills (
    staff_id            INT            NOT NULL,
    skill_code          VARCHAR(32)    NOT NULL,
    proficiency_level   TINYINT        NOT NULL CONSTRAINT DF_StaffSkills_Proficiency DEFAULT 1,
    CONSTRAINT PK_StaffSkills PRIMARY KEY CLUSTERED (staff_id, skill_code),
    CONSTRAINT FK_StaffSkills_Staff FOREIGN KEY (staff_id) REFERENCES dbo.Staff (staff_id),
    CONSTRAINT CK_StaffSkills_Code CHECK (
        skill_code IN (
            'RECEPTION', 'PT_CERTIFIED', 'YOGA', 'PILATES',
            'HIIT', 'SPINNING', 'EQUIPMENT_TECH', 'SHIFT_LEAD', 'FIRST_AID'
        )
    ),
    CONSTRAINT CK_StaffSkills_Proficiency CHECK (proficiency_level BETWEEN 1 AND 5)
);

CREATE TABLE dbo.StaffEligibleBranches (
    staff_id            INT            NOT NULL,
    branch_id           SMALLINT       NOT NULL,
    is_home_branch      BIT            NOT NULL CONSTRAINT DF_StaffEligibleBranches_IsHome DEFAULT 0,
    CONSTRAINT PK_StaffEligibleBranches PRIMARY KEY CLUSTERED (staff_id, branch_id),
    CONSTRAINT FK_StaffEligibleBranches_Staff FOREIGN KEY (staff_id) REFERENCES dbo.Staff (staff_id),
    CONSTRAINT FK_StaffEligibleBranches_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id)
);

-- ============================================================================
-- 3. CORE TRANSACTIONAL ENTITIES (SUBSCRIPTIONS, SLOTS, BOOKINGS)
-- ============================================================================

CREATE TABLE dbo.MemberSubscriptions (
    subscription_id     BIGINT         IDENTITY(1,1) NOT NULL,
    member_id           INT            NOT NULL,
    package_id          SMALLINT       NOT NULL,
    purchased_branch_id SMALLINT       NOT NULL,
    status              VARCHAR(16)    NOT NULL CONSTRAINT DF_MemberSubscriptions_Status DEFAULT 'ACTIVE',
    start_date          DATE           NOT NULL,
    end_date            DATE           NOT NULL,
    initial_sessions    SMALLINT       NULL,
    remaining_sessions  SMALLINT       NULL,
    version             INT            NOT NULL CONSTRAINT DF_MemberSubscriptions_Version DEFAULT 0,
    created_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_MemberSubscriptions_CreatedAt DEFAULT SYSUTCDATETIME(),
    updated_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_MemberSubscriptions_UpdatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_MemberSubscriptions PRIMARY KEY CLUSTERED (subscription_id),
    CONSTRAINT FK_MemberSubscriptions_Member FOREIGN KEY (member_id) REFERENCES dbo.Members (member_id),
    CONSTRAINT FK_MemberSubscriptions_Package FOREIGN KEY (package_id) REFERENCES dbo.ServicePackages (package_id),
    CONSTRAINT FK_MemberSubscriptions_Branch FOREIGN KEY (purchased_branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT CK_MemberSubscriptions_Status CHECK (status IN ('ACTIVE', 'EXPIRED', 'DEPLETED', 'CANCELED')),
    CONSTRAINT CK_MemberSubscriptions_DateRange CHECK (end_date >= start_date),
    CONSTRAINT CK_MemberSubscriptions_RemainingNonNeg CHECK (remaining_sessions >= 0),
    CONSTRAINT CK_MemberSubscriptions_SessionConsistency CHECK (
        (initial_sessions IS NULL AND remaining_sessions IS NULL)
        OR (
            initial_sessions IS NOT NULL
            AND initial_sessions > 0
            AND remaining_sessions IS NOT NULL
            AND remaining_sessions <= initial_sessions
        )
    )
);

CREATE TABLE dbo.ScheduleSlots (
    slot_id             BIGINT         IDENTITY(1,1) NOT NULL,
    branch_id           SMALLINT       NOT NULL,
    staff_id            INT            NULL,
    service_category    VARCHAR(16)    NOT NULL,
    slot_type           VARCHAR(16)    NOT NULL,
    title               NVARCHAR(100)  NOT NULL,
    start_time          DATETIME2(0)   NOT NULL,
    end_time            DATETIME2(0)   NOT NULL,
    max_capacity        SMALLINT       NOT NULL,
    booked_count        SMALLINT       NOT NULL CONSTRAINT DF_ScheduleSlots_BookedCount DEFAULT 0,
    status              VARCHAR(16)    NOT NULL CONSTRAINT DF_ScheduleSlots_Status DEFAULT 'OPEN',
    version             INT            NOT NULL CONSTRAINT DF_ScheduleSlots_Version DEFAULT 0,
    created_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_ScheduleSlots_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_ScheduleSlots PRIMARY KEY CLUSTERED (slot_id),
    CONSTRAINT FK_ScheduleSlots_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT FK_ScheduleSlots_Staff FOREIGN KEY (staff_id) REFERENCES dbo.Staff (staff_id),
    CONSTRAINT CK_ScheduleSlots_Category CHECK (service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')),
    CONSTRAINT CK_ScheduleSlots_Type CHECK (slot_type IN ('GROUP_CLASS', 'PT_ONE_ON_ONE', 'SMALL_GROUP')),
    CONSTRAINT CK_ScheduleSlots_TimeRange CHECK (end_time > start_time),
    CONSTRAINT CK_ScheduleSlots_MaxCapacity CHECK (max_capacity > 0),
    CONSTRAINT CK_ScheduleSlots_BookedCapacity CHECK (booked_count >= 0 AND booked_count <= max_capacity),
    CONSTRAINT CK_ScheduleSlots_Status CHECK (status IN ('OPEN', 'FULL', 'CANCELED', 'COMPLETED'))
);

CREATE TABLE dbo.Bookings (
    booking_id          BIGINT         IDENTITY(1,1) NOT NULL,
    slot_id             BIGINT         NOT NULL,
    member_id           INT            NOT NULL,
    subscription_id     BIGINT         NOT NULL,
    branch_id           SMALLINT       NOT NULL,
    status              VARCHAR(16)    NOT NULL CONSTRAINT DF_Bookings_Status DEFAULT 'CONFIRMED',
    session_deducted    BIT            NOT NULL CONSTRAINT DF_Bookings_SessionDeducted DEFAULT 1,
    refunded            BIT            NOT NULL CONSTRAINT DF_Bookings_Refunded DEFAULT 0,
    booked_at           DATETIME2(3)   NOT NULL CONSTRAINT DF_Bookings_BookedAt DEFAULT SYSUTCDATETIME(),
    attended_at         DATETIME2(3)   NULL,
    canceled_at         DATETIME2(3)   NULL,
    CONSTRAINT PK_Bookings PRIMARY KEY CLUSTERED (booking_id),
    CONSTRAINT FK_Bookings_Slot FOREIGN KEY (slot_id) REFERENCES dbo.ScheduleSlots (slot_id),
    CONSTRAINT FK_Bookings_Member FOREIGN KEY (member_id) REFERENCES dbo.Members (member_id),
    CONSTRAINT FK_Bookings_Subscription FOREIGN KEY (subscription_id) REFERENCES dbo.MemberSubscriptions (subscription_id),
    CONSTRAINT FK_Bookings_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT CK_Bookings_Status CHECK (status IN ('CONFIRMED', 'ATTENDED', 'CANCELED', 'NO_SHOW')),
    CONSTRAINT CK_Bookings_AttendedAt CHECK (
        (status = 'ATTENDED' AND attended_at IS NOT NULL)
        OR (status <> 'ATTENDED' AND attended_at IS NULL)
    ),
    CONSTRAINT CK_Bookings_CanceledAt CHECK (
        (status = 'CANCELED' AND canceled_at IS NOT NULL)
        OR (status <> 'CANCELED' AND canceled_at IS NULL)
    ),
    CONSTRAINT CK_Bookings_RefundedOnlyWhenCanceled CHECK (refunded = 0 OR status = 'CANCELED')
);

-- Integrity Filtered Unique Index: permits re-booking after CANCELED while blocking duplicate CONFIRMED/ATTENDED
CREATE UNIQUE NONCLUSTERED INDEX UQ_Bookings_ActiveMemberSlot
    ON dbo.Bookings (member_id, slot_id)
    WHERE status IN ('CONFIRMED', 'ATTENDED');

-- ============================================================================
-- 4. HIGH-VOLUME LOGS & FINANCIAL TRANSACTIONS
-- ============================================================================

CREATE TABLE dbo.CheckInLogs (
    checkin_id          BIGINT         IDENTITY(1,1) NOT NULL,
    member_id           INT            NOT NULL,
    branch_id           SMALLINT       NOT NULL,
    subscription_id     BIGINT         NOT NULL,
    booking_id          BIGINT         NULL,
    device_id           SMALLINT       NOT NULL,
    checkin_type        VARCHAR(12)    NOT NULL,
    session_deducted    BIT            NOT NULL,
    checkin_time        DATETIME2(3)   NOT NULL,
    checkout_time       DATETIME2(3)   NULL,
    checkout_status     VARCHAR(16)    NOT NULL CONSTRAINT DF_CheckInLogs_CheckoutStatus DEFAULT 'OPEN',
    duration_minutes    SMALLINT       NULL,
    created_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_CheckInLogs_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_CheckInLogs PRIMARY KEY CLUSTERED (checkin_id),
    CONSTRAINT FK_CheckInLogs_Member FOREIGN KEY (member_id) REFERENCES dbo.Members (member_id),
    CONSTRAINT FK_CheckInLogs_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT FK_CheckInLogs_Subscription FOREIGN KEY (subscription_id) REFERENCES dbo.MemberSubscriptions (subscription_id),
    CONSTRAINT FK_CheckInLogs_Booking FOREIGN KEY (booking_id) REFERENCES dbo.Bookings (booking_id),
    CONSTRAINT FK_CheckInLogs_Device FOREIGN KEY (device_id) REFERENCES dbo.AccessDevices (device_id),
    CONSTRAINT CK_CheckInLogs_Type CHECK (checkin_type IN ('WALK_IN', 'BOOKING')),
    CONSTRAINT CK_CheckInLogs_BookingLink CHECK (
        (checkin_type = 'BOOKING' AND booking_id IS NOT NULL)
        OR (checkin_type = 'WALK_IN' AND booking_id IS NULL)
    ),
    CONSTRAINT CK_CheckInLogs_CheckoutStatus CHECK (checkout_status IN ('OPEN', 'CHECKED_OUT', 'AUTO_CLOSED')),
    CONSTRAINT CK_CheckInLogs_CheckoutConsistency CHECK (
        (checkout_status = 'OPEN' AND checkout_time IS NULL AND duration_minutes IS NULL)
        OR (
            checkout_status IN ('CHECKED_OUT', 'AUTO_CLOSED')
            AND checkout_time IS NOT NULL
            AND duration_minutes IS NOT NULL
        )
    ),
    CONSTRAINT CK_CheckInLogs_CheckoutAfterCheckin CHECK (checkout_time IS NULL OR checkout_time >= checkin_time),
    CONSTRAINT CK_CheckInLogs_DurationNonNeg CHECK (duration_minutes IS NULL OR duration_minutes >= 0)
);

-- Integrity Filtered Unique Index: at most 1 open facility session per member at any time
CREATE UNIQUE NONCLUSTERED INDEX UQ_CheckInLogs_OneOpenSessionPerMember
    ON dbo.CheckInLogs (member_id)
    WHERE checkout_time IS NULL;

-- Integrity Filtered Unique Index: at most 1 facility gate-entry check-in row per booking
CREATE UNIQUE NONCLUSTERED INDEX UQ_CheckInLogs_OneGateEntryPerBooking
    ON dbo.CheckInLogs (booking_id)
    WHERE booking_id IS NOT NULL;

CREATE TABLE dbo.PaymentTransactions (
    transaction_id      BIGINT         IDENTITY(1,1) NOT NULL,
    member_id           INT            NOT NULL,
    subscription_id     BIGINT         NULL,
    branch_id           SMALLINT       NOT NULL,
    package_id          SMALLINT       NOT NULL,
    transaction_type    VARCHAR(16)    NOT NULL,
    amount_paid         DECIMAL(12,2)  NOT NULL,
    currency            CHAR(3)        NOT NULL CONSTRAINT DF_PaymentTransactions_Currency DEFAULT 'VND',
    payment_method      VARCHAR(20)    NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    gateway_ref         VARCHAR(64)    NULL,
    paid_at             DATETIME2(3)   NOT NULL,
    created_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_PaymentTransactions_CreatedAt DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_PaymentTransactions PRIMARY KEY CLUSTERED (transaction_id),
    CONSTRAINT FK_PaymentTransactions_Member FOREIGN KEY (member_id) REFERENCES dbo.Members (member_id),
    CONSTRAINT FK_PaymentTransactions_Subscription FOREIGN KEY (subscription_id) REFERENCES dbo.MemberSubscriptions (subscription_id),
    CONSTRAINT FK_PaymentTransactions_Branch FOREIGN KEY (branch_id) REFERENCES dbo.Branches (branch_id),
    CONSTRAINT FK_PaymentTransactions_Package FOREIGN KEY (package_id) REFERENCES dbo.ServicePackages (package_id),
    CONSTRAINT CK_PaymentTransactions_Type CHECK (transaction_type IN ('NEW_PURCHASE', 'RENEWAL', 'REFUND')),
    CONSTRAINT CK_PaymentTransactions_AmountPaid CHECK (amount_paid >= 0),
    CONSTRAINT CK_PaymentTransactions_Method CHECK (payment_method IN ('CARD', 'BANK_TRANSFER', 'E_WALLET', 'CASH')),
    CONSTRAINT CK_PaymentTransactions_Status CHECK (status IN ('SUCCESS', 'FAILED', 'REFUNDED')),
    CONSTRAINT CK_PaymentTransactions_SubscriptionLink CHECK (
        (status = 'FAILED' AND subscription_id IS NULL)
        OR (status IN ('SUCCESS', 'REFUNDED') AND subscription_id IS NOT NULL)
    )
);

-- ============================================================================
-- 5. TECHNICAL: IDEMPOTENCY KEYS
-- ============================================================================

CREATE TABLE dbo.IdempotencyKeys (
    idempotency_id      BIGINT         IDENTITY(1,1) NOT NULL,
    member_id           INT            NOT NULL,
    idempotency_key     VARCHAR(128)   NOT NULL,
    request_hash        CHAR(64)       NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    http_status         SMALLINT       NULL,
    response_body       NVARCHAR(MAX)  NULL,
    resource_id         BIGINT         NULL,
    created_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_IdempotencyKeys_CreatedAt DEFAULT SYSUTCDATETIME(),
    updated_at          DATETIME2(3)   NOT NULL CONSTRAINT DF_IdempotencyKeys_UpdatedAt DEFAULT SYSUTCDATETIME(),
    expires_at          DATETIME2(3)   NOT NULL,
    CONSTRAINT PK_IdempotencyKeys PRIMARY KEY CLUSTERED (idempotency_id),
    CONSTRAINT FK_IdempotencyKeys_Member FOREIGN KEY (member_id) REFERENCES dbo.Members (member_id),
    CONSTRAINT UQ_IdempotencyKeys_MemberKey UNIQUE NONCLUSTERED (member_id, idempotency_key),
    CONSTRAINT CK_IdempotencyKeys_Status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED'))
);

INSERT INTO dbo.SystemMetadata (MetaKey, MetaValue)
VALUES ('core_schema_version', 'V2__core_schema');
