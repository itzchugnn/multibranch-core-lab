-- Idempotent MS SQL Server bootstrap for LAB 1 (and LAB 2 / LAB 3 compatibility)
SET NOCOUNT ON;

-- 1. Create target database if missing
IF DB_ID(N'$(DB_NAME)') IS NULL
BEGIN
    DECLARE @createDbSql NVARCHAR(MAX) = N'CREATE DATABASE ' + QUOTENAME(N'$(DB_NAME)') + N';';
    EXEC sp_executesql @createDbSql;
    PRINT 'Created database $(DB_NAME).';
END
GO

-- 2. Enable RCSI (Decision 3A), Snapshot Isolation, and Query Store for Execution Plan tracking
DECLARE @dbSettingsSql NVARCHAR(MAX) = N'
ALTER DATABASE ' + QUOTENAME(N'$(DB_NAME)') + N' SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
ALTER DATABASE ' + QUOTENAME(N'$(DB_NAME)') + N' SET ALLOW_SNAPSHOT_ISOLATION ON;
ALTER DATABASE ' + QUOTENAME(N'$(DB_NAME)') + N' SET QUERY_STORE = ON (
    OPERATION_MODE = READ_WRITE,
    CLEANUP_POLICY = (STALE_QUERY_THRESHOLD_DAYS = 30),
    DATA_FLUSH_INTERVAL_SECONDS = 60,
    INTERVAL_LENGTH_MINUTES = 10,
    MAX_STORAGE_SIZE_MB = 256,
    QUERY_CAPTURE_MODE = ALL
);';
EXEC sp_executesql @dbSettingsSql;
PRINT 'Configured RCSI, Snapshot Isolation, and Query Store.';
GO

-- 3. Create server logins (App login + Least-Privilege Read-Only login for LAB 3)
IF SUSER_ID(N'$(APP_USER)') IS NULL
BEGIN
    DECLARE @createAppLogin NVARCHAR(MAX) =
        N'CREATE LOGIN ' + QUOTENAME(N'$(APP_USER)') +
        N' WITH PASSWORD = ' + QUOTENAME(N'$(APP_PASSWORD)', '''') +
        N', CHECK_POLICY = OFF, DEFAULT_DATABASE = ' + QUOTENAME(N'$(DB_NAME)') + N';';
    EXEC sp_executesql @createAppLogin;
    PRINT 'Created server login $(APP_USER).';
END

IF SUSER_ID(N'$(READONLY_USER)') IS NULL
BEGIN
    DECLARE @createRoLogin NVARCHAR(MAX) =
        N'CREATE LOGIN ' + QUOTENAME(N'$(READONLY_USER)') +
        N' WITH PASSWORD = ' + QUOTENAME(N'$(READONLY_PASSWORD)', '''') +
        N', CHECK_POLICY = OFF, DEFAULT_DATABASE = ' + QUOTENAME(N'$(DB_NAME)') + N';';
    EXEC sp_executesql @createRoLogin;
    PRINT 'Created server login $(READONLY_USER).';
END
GO

-- 4. Map database users and grant scoped roles inside $(DB_NAME)
USE [$(DB_NAME)];
GO

IF DATABASE_PRINCIPAL_ID(N'$(APP_USER)') IS NULL
BEGIN
    DECLARE @createAppUser NVARCHAR(MAX) =
        N'CREATE USER ' + QUOTENAME(N'$(APP_USER)') + N' FOR LOGIN ' + QUOTENAME(N'$(APP_USER)') + N';';
    EXEC sp_executesql @createAppUser;
    EXEC sp_addrolemember N'db_owner', N'$(APP_USER)';
    PRINT 'Mapped $(APP_USER) with db_owner for Flyway migrations and app execution.';
END

IF DATABASE_PRINCIPAL_ID(N'$(READONLY_USER)') IS NULL
BEGIN
    -- Least-privilege user for LAB 3: NO base-table permissions; only explicit GRANT SELECT on approved Read-Only Views
    DECLARE @createRoUser NVARCHAR(MAX) =
        N'CREATE USER ' + QUOTENAME(N'$(READONLY_USER)') + N' FOR LOGIN ' + QUOTENAME(N'$(READONLY_USER)') + N';';
    EXEC sp_executesql @createRoUser;
    PRINT 'Mapped $(READONLY_USER) with zero base-table privileges (views granted via sql/views/).';
END
GO
