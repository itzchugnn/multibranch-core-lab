-- V1: Bootstrap metadata table to verify Flyway + MS SQL Server pipeline on smoke test.
-- Full core ERD (Branches, Staff/Skills/EligibleBranches, Members, Subscriptions,
-- ScheduleSlots, Bookings, CheckInLogs, PaymentTransactions, IdempotencyKeys, and
-- LAB 3 Read-Only Views) will be authored in Phase 1 (V2__core_schema.sql onward).

CREATE TABLE dbo.SystemMetadata (
    MetaKey       NVARCHAR(64)  NOT NULL,
    MetaValue     NVARCHAR(255) NOT NULL,
    UpdatedAtUtc  DATETIME2(3)  NOT NULL CONSTRAINT DF_SystemMetadata_UpdatedAtUtc DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_SystemMetadata PRIMARY KEY CLUSTERED (MetaKey)
);

INSERT INTO dbo.SystemMetadata (MetaKey, MetaValue)
VALUES
    ('project', 'multibranch-core-lab'),
    ('bootstrap_stage', 'scaffold_smoke_ready');
