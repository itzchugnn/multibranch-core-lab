# Entity-Relationship Diagram & Schema Contract (LAB 1)

> Status: **Implemented in `V2__core_schema.sql` & `sql/views/readonly_views_lab3.sql`**
> Database Engine: **MS SQL Server 2022 Developer Edition** (`READ_COMMITTED_SNAPSHOT ON`, Query Store enabled)

---

## 1. Entity-Relationship Diagram

```mermaid
erDiagram
    Branches ||--o{ BranchPackages : offers
    ServicePackages ||--o{ BranchPackages : available_at
    Branches ||--o{ AccessDevices : hosts
    Branches ||--o{ Members : home_branch
    Branches ||--o{ Staff : home_branch
    Branches ||--o{ StaffEligibleBranches : eligible_branch
    Staff ||--o{ StaffSkills : has_skill
    Staff ||--o{ StaffEligibleBranches : can_work_at

    Members ||--o{ MemberSubscriptions : owns
    ServicePackages ||--o{ MemberSubscriptions : defines
    Branches ||--o{ MemberSubscriptions : purchased_at

    Branches ||--o{ ScheduleSlots : hosts_slot
    Staff |o--o{ ScheduleSlots : instructs

    ScheduleSlots ||--o{ Bookings : receives
    Members ||--o{ Bookings : books
    MemberSubscriptions ||--o{ Bookings : funds
    Branches ||--o{ Bookings : branch_scope

    Members ||--o{ CheckInLogs : enters
    Branches ||--o{ CheckInLogs : checked_in_at
    MemberSubscriptions ||--o{ CheckInLogs : uses
    Bookings |o--o| CheckInLogs : gate_entry_for
    AccessDevices ||--o{ CheckInLogs : scanned_by

    Members ||--o{ PaymentTransactions : pays
    MemberSubscriptions |o--o{ PaymentTransactions : funded_by
    Branches ||--o{ PaymentTransactions : transacted_at
    ServicePackages ||--o{ PaymentTransactions : purchased_pkg

    Members ||--o{ IdempotencyKeys : scoped_to

    Branches {
        smallint branch_id PK
        varchar branch_code UK "VARCHAR(16)"
        nvarchar branch_name "NVARCHAR(100)"
        nvarchar city "NVARCHAR(50)"
        nvarchar address "NVARCHAR(200)"
        varchar tier "FLAGSHIP|STANDARD|COMPACT"
        varchar timezone "IANA default Asia/Ho_Chi_Minh"
        smallint utc_offset_minutes "Default 420"
        bit is_active
        datetime2 created_at "DATETIME2(0) UTC"
    }
    ServicePackages {
        smallint package_id PK
        varchar package_code UK "VARCHAR(24)"
        nvarchar package_name "NVARCHAR(120)"
        varchar service_category "GYM|YOGA|PILATES|PT|ALL_ACCESS"
        varchar billing_type "SESSION_BASED|TIME_BASED"
        smallint total_sessions "NULL if TIME_BASED"
        smallint duration_days
        decimal list_price "DECIMAL(12,2)"
        varchar scope_type "SINGLE|MULTI|ALL_BRANCHES"
        bit is_active
        datetime2 created_at "DATETIME2(0) UTC"
    }
    BranchPackages {
        smallint branch_id PK,FK
        smallint package_id PK,FK
        bit is_active
    }
    AccessDevices {
        smallint device_id PK
        smallint branch_id FK
        varchar device_code UK "VARCHAR(32)"
        varchar device_type "MAIN_GATE|STUDIO_SCANNER|RECEPTION_POS"
        varchar zone_category "GYM|YOGA|PILATES|PT|ALL"
        bit is_active
        datetime2 installed_at "DATETIME2(0) UTC"
    }
    Members {
        int member_id PK
        varchar member_code UK "VARCHAR(24)"
        nvarchar full_name "PII"
        varchar phone "PII"
        varchar email "PII"
        varchar national_id "PII"
        smallint home_branch_id FK
        varchar status "ACTIVE|SUSPENDED|INACTIVE"
        datetime2 created_at "DATETIME2(0) UTC"
    }
    Staff {
        int staff_id PK
        varchar staff_code UK "VARCHAR(24)"
        nvarchar full_name "PII"
        varchar email "PII"
        varchar phone "PII"
        varchar primary_role "LAB 2 role"
        smallint home_branch_id FK
        decimal hourly_rate "DECIMAL(10,2) LAB 2"
        decimal overtime_multiplier "DECIMAL(4,2) default 1.50"
        tinyint std_weekly_hours "Default 40"
        tinyint max_weekly_hours "Default 52"
        bit is_active
        date hired_at
    }
    StaffSkills {
        int staff_id PK,FK
        varchar skill_code PK "VARCHAR(32)"
        tinyint proficiency_level "1..5"
    }
    StaffEligibleBranches {
        int staff_id PK,FK
        smallint branch_id PK,FK
        bit is_home_branch
    }
    MemberSubscriptions {
        bigint subscription_id PK
        int member_id FK
        smallint package_id FK
        smallint purchased_branch_id FK
        varchar status "ACTIVE|EXPIRED|DEPLETED|CANCELED"
        date start_date "Branch local date"
        date end_date "Branch local date"
        smallint initial_sessions "NULL if TIME_BASED"
        smallint remaining_sessions "NULL if TIME_BASED, >= 0"
        int version "Optimistic lock"
        datetime2 created_at "DATETIME2(3) UTC"
        datetime2 updated_at "DATETIME2(3) UTC"
    }
    ScheduleSlots {
        bigint slot_id PK
        smallint branch_id FK
        int staff_id FK "Nullable"
        varchar service_category "GYM|YOGA|PILATES|PT|ALL_ACCESS"
        varchar slot_type "GROUP_CLASS|PT_ONE_ON_ONE|SMALL_GROUP"
        nvarchar title "NVARCHAR(100)"
        datetime2 start_time "DATETIME2(0) UTC"
        datetime2 end_time "DATETIME2(0) UTC"
        smallint max_capacity
        smallint booked_count "0..max_capacity"
        varchar status "OPEN|FULL|CANCELED|COMPLETED"
        int version "Optimistic lock"
        datetime2 created_at "DATETIME2(3) UTC"
    }
    Bookings {
        bigint booking_id PK
        bigint slot_id FK
        int member_id FK
        bigint subscription_id FK
        smallint branch_id FK
        varchar status "CONFIRMED|ATTENDED|CANCELED|NO_SHOW"
        bit session_deducted
        bit refunded "1 only when CANCELED >= 2h"
        datetime2 booked_at "DATETIME2(3) UTC"
        datetime2 attended_at "DATETIME2(3) UTC, NOT NULL iff ATTENDED"
        datetime2 canceled_at "DATETIME2(3) UTC, NOT NULL iff CANCELED"
    }
    CheckInLogs {
        bigint checkin_id PK
        int member_id FK
        smallint branch_id FK
        bigint subscription_id FK
        bigint booking_id FK "NULL if WALK_IN"
        smallint device_id FK
        varchar checkin_type "WALK_IN|BOOKING"
        bit session_deducted
        datetime2 checkin_time "DATETIME2(3) UTC"
        datetime2 checkout_time "DATETIME2(3) UTC, NULL iff OPEN"
        varchar checkout_status "OPEN|CHECKED_OUT|AUTO_CLOSED"
        smallint duration_minutes "NULL iff OPEN"
        datetime2 created_at "DATETIME2(3) UTC"
    }
    PaymentTransactions {
        bigint transaction_id PK
        int member_id FK
        bigint subscription_id FK "NULL iff FAILED"
        smallint branch_id FK
        smallint package_id FK
        varchar transaction_type "NEW_PURCHASE|RENEWAL|REFUND"
        decimal amount_paid "DECIMAL(12,2) frozen historical"
        char currency "CHAR(3) default VND"
        varchar payment_method "CARD|BANK_TRANSFER|E_WALLET|CASH"
        varchar status "SUCCESS|FAILED|REFUNDED"
        varchar gateway_ref "Sensitive, excluded from LAB 3 views"
        datetime2 paid_at "DATETIME2(3) UTC"
        datetime2 created_at "DATETIME2(3) UTC"
    }
    IdempotencyKeys {
        bigint idempotency_id PK
        int member_id FK,UK "Composite UK with idempotency_key"
        varchar idempotency_key UK "VARCHAR(128)"
        char request_hash "CHAR(64) SHA-256"
        varchar status "IN_PROGRESS|COMPLETED|FAILED"
        smallint http_status "Nullable"
        nvarchar response_body "NVARCHAR(MAX) Nullable"
        bigint resource_id "Nullable"
        datetime2 created_at "DATETIME2(3) UTC"
        datetime2 updated_at "DATETIME2(3) UTC"
        datetime2 expires_at "DATETIME2(3) UTC"
    }
```

---

## 2. Storage & T-SQL Type Optimization (~4.8M Rows within 4 GB MSSQL Limit)

- **Narrow integer keys:** `SMALLINT` (2 bytes) for `branch_id`, `package_id`, `device_id`, `total_sessions`, `remaining_sessions`, `max_capacity`, `booked_count`, `duration_minutes`, `utc_offset_minutes`; `INT` (4 bytes) for `member_id`, `staff_id`, and Optimistic Lock `version`; `BIGINT` (8 bytes) for high-volume transactional/log tables (`subscription_id`, `slot_id`, `booking_id`, `checkin_id`, `transaction_id`, `idempotency_id`).
- **ASCII vs Unicode strings:** `VARCHAR` for codes, enums, hashes, phone/email/national IDs; `NVARCHAR` only for multilingual display fields (`branch_name`, `city`, `address`, `package_name`, `full_name`, `title`).
- **Compact UTC timestamps:** `DATETIME2(0)` (6 bytes) for schedules/catalogs and `DATETIME2(3)` (7 bytes) for transactional logs/payments. All timestamps are stored in UTC.
- **Timezone & SARGability:** `Branches` stores both IANA `timezone` (`Asia/Ho_Chi_Minh` for Java `ZoneId`) and `utc_offset_minutes` (`420` for UTC+7). Queries use `DATEADD(MINUTE, b.utc_offset_minutes, ...)` **only** in `SELECT`/`GROUP BY` projections (and local-date expiry calculations), while every `WHERE` range filter compares directly against raw UTC timestamp columns to preserve index Seek SARGability in Scenario B.

---

## 3. Core Tables, Constraints & Integrity Indexes (`V2__core_schema.sql`)

### 3.1. Catalog & Access Control
1. **`dbo.Branches`**
   - PK: `PK_Branches (branch_id)` | Unique: `UQ_Branches_Code (branch_code)`
   - Checks: `tier IN ('FLAGSHIP', 'STANDARD', 'COMPACT')`, `utc_offset_minutes BETWEEN -720 AND 840`.
2. **`dbo.ServicePackages`**
   - PK: `PK_ServicePackages (package_id)` | Unique: `UQ_ServicePackages_Code (package_code)`
   - Checks: `service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')`, `billing_type IN ('SESSION_BASED', 'TIME_BASED')`, `(billing_type = 'SESSION_BASED' AND total_sessions > 0) OR (billing_type = 'TIME_BASED' AND total_sessions IS NULL)`, `duration_days > 0`, `list_price >= 0`, `scope_type IN ('SINGLE_BRANCH', 'MULTI_BRANCH', 'ALL_BRANCHES')`.
3. **`dbo.BranchPackages`**
   - PK: `PK_BranchPackages (branch_id, package_id)` | FKs -> `Branches`, `ServicePackages`
   - Contract: Even `ALL_BRANCHES` packages populate all 20 `(branch_id, package_id)` rows so branch eligibility checks always use a single uniform `JOIN` (no `OR` branch).
4. **`dbo.AccessDevices`**
   - PK: `PK_AccessDevices (device_id)` | Unique: `UQ_AccessDevices_Code (device_code)` | FK -> `Branches`
   - Checks: `device_type IN ('MAIN_GATE', 'STUDIO_SCANNER', 'RECEPTION_POS')`, `zone_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL')`.

### 3.2. People & LAB 2 Workforce Compatibility
5. **`dbo.Members`**
   - PK: `PK_Members (member_id)` | Unique: `UQ_Members_Code (member_code)` | FK -> `Branches(home_branch_id)`
   - PII columns (`full_name`, `phone`, `email`, `national_id`) are strictly excluded from all LAB 3 views.
   - Check: `status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')`.
6. **`dbo.Staff`** *(LAB 2 Contract)*
   - PK: `PK_Staff (staff_id)` | Unique: `UQ_Staff_Code (staff_code)` | FK -> `Branches(home_branch_id)`
   - Preserves LAB 2 scheduling fields: `home_branch_id`, `hourly_rate`, `overtime_multiplier`, `std_weekly_hours`, `max_weekly_hours`.
   - Checks: `primary_role IN ('RECEPTIONIST', 'PERSONAL_TRAINER', 'GROUP_INSTRUCTOR', 'TECHNICIAN', 'SHIFT_MANAGER')`, `hourly_rate > 0`, `overtime_multiplier BETWEEN 1.00 AND 3.00`, `std_weekly_hours > 0 AND std_weekly_hours <= 60`, `max_weekly_hours >= std_weekly_hours AND max_weekly_hours <= 72`.
7. **`dbo.StaffSkills`** *(LAB 2 Contract)*
   - PK: `PK_StaffSkills (staff_id, skill_code)` | FK -> `Staff`
   - Checks: `skill_code IN ('RECEPTION', 'PT_CERTIFIED', 'YOGA', 'PILATES', 'HIIT', 'SPINNING', 'EQUIPMENT_TECH', 'SHIFT_LEAD', 'FIRST_AID')`, `proficiency_level BETWEEN 1 AND 5`.
8. **`dbo.StaffEligibleBranches`** *(LAB 2 Contract)*
   - PK: `PK_StaffEligibleBranches (staff_id, branch_id)` | FKs -> `Staff`, `Branches`.

### 3.3. Core Transactional Tables
9. **`dbo.MemberSubscriptions`**
   - PK: `PK_MemberSubscriptions (subscription_id)` | FKs -> `Members`, `ServicePackages`, `Branches(purchased_branch_id)`
   - Optimistic Lock: `version INT NOT NULL DEFAULT 0`.
   - Checks:
     - `remaining_sessions >= 0` (passes when `NULL` for `TIME_BASED`, rejects negative values)
     - `(initial_sessions IS NULL AND remaining_sessions IS NULL) OR (initial_sessions IS NOT NULL AND remaining_sessions IS NOT NULL AND remaining_sessions <= initial_sessions)`
     - `end_date >= start_date` (branch-local inclusive dates)
     - `status IN ('ACTIVE', 'EXPIRED', 'DEPLETED', 'CANCELED')`
10. **`dbo.ScheduleSlots`**
    - PK: `PK_ScheduleSlots (slot_id)` | FKs -> `Branches`, `Staff`
    - Optimistic Lock: `version INT NOT NULL DEFAULT 0`.
    - Checks: `service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')`, `slot_type IN ('GROUP_CLASS', 'PT_ONE_ON_ONE', 'SMALL_GROUP')`, `end_time > start_time`, `max_capacity > 0`, `booked_count >= 0 AND booked_count <= max_capacity`, `status IN ('OPEN', 'FULL', 'CANCELED', 'COMPLETED')`.
11. **`dbo.Bookings`**
    - PK: `PK_Bookings (booking_id)` | FKs -> `ScheduleSlots`, `Members`, `MemberSubscriptions`, `Branches`
    - Checks:
      - `status IN ('CONFIRMED', 'ATTENDED', 'CANCELED', 'NO_SHOW')`
      - `(status = 'ATTENDED' AND attended_at IS NOT NULL) OR (status <> 'ATTENDED' AND attended_at IS NULL)`
      - `(status = 'CANCELED' AND canceled_at IS NOT NULL) OR (status <> 'CANCELED' AND canceled_at IS NULL)`
      - `refunded = 0 OR status = 'CANCELED'`
    - **Integrity Filtered Unique Index:**
      `UQ_Bookings_ActiveMemberSlot ON dbo.Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')`
      *(Allows re-booking after `CANCELED` while preventing duplicate active/attended bookings on the same slot.)*

### 3.4. High-Volume Logs & Idempotency
12. **`dbo.CheckInLogs`**
    - PK: `PK_CheckInLogs (checkin_id)` | FKs -> `Members`, `Branches`, `MemberSubscriptions`, `Bookings`, `AccessDevices`
    - Checks:
      - `checkin_type IN ('WALK_IN', 'BOOKING')`
      - `(checkin_type = 'BOOKING' AND booking_id IS NOT NULL) OR (checkin_type = 'WALK_IN' AND booking_id IS NULL)`
      - `checkout_status IN ('OPEN', 'CHECKED_OUT', 'AUTO_CLOSED')`
      - `(checkout_status = 'OPEN' AND checkout_time IS NULL AND duration_minutes IS NULL) OR (checkout_status IN ('CHECKED_OUT', 'AUTO_CLOSED') AND checkout_time IS NOT NULL AND duration_minutes IS NOT NULL)`
      - `checkout_time IS NULL OR checkout_time >= checkin_time`
      - `duration_minutes IS NULL OR duration_minutes >= 0`
    - **Integrity Filtered Unique Indexes:**
      - `UQ_CheckInLogs_OneOpenSessionPerMember ON dbo.CheckInLogs (member_id) WHERE checkout_time IS NULL`
      - `UQ_CheckInLogs_OneGateEntryPerBooking ON dbo.CheckInLogs (booking_id) WHERE booking_id IS NOT NULL`
13. **`dbo.PaymentTransactions`**
    - PK: `PK_PaymentTransactions (transaction_id)` | FKs -> `Members`, `MemberSubscriptions` (nullable), `Branches`, `ServicePackages`
    - Frozen historical amount: `amount_paid DECIMAL(12,2)` (never joined to live catalog `list_price` for revenue reporting).
    - Checks:
      - `amount_paid >= 0`
      - `transaction_type IN ('NEW_PURCHASE', 'RENEWAL', 'REFUND')`
      - `payment_method IN ('CARD', 'BANK_TRANSFER', 'E_WALLET', 'CASH')`
      - `status IN ('SUCCESS', 'FAILED', 'REFUNDED')`
      - `(status = 'FAILED' AND subscription_id IS NULL) OR (status IN ('SUCCESS', 'REFUNDED') AND subscription_id IS NOT NULL)`
14. **`dbo.IdempotencyKeys`**
    - PK: `PK_IdempotencyKeys (idempotency_id)` | FK -> `Members`
    - Unique: `UQ_IdempotencyKeys_MemberKey (member_id, idempotency_key)`
    - Check: `status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')`.

---

## 4. Why `V2__core_schema.sql` Excludes Non-Clustered Reporting Indexes (Scenario B Discipline)

`V2__core_schema.sql` intentionally creates **only**:
1. Clustered Primary Keys (`PK_*`) on all 14 tables.
2. Natural-key unique constraints (`UQ_*`) and **Integrity Filtered Unique Indexes** required to enforce correctness invariants at the DB layer (`UQ_Bookings_ActiveMemberSlot`, `UQ_CheckInLogs_OneOpenSessionPerMember`, `UQ_CheckInLogs_OneGateEntryPerBooking`, `UQ_IdempotencyKeys_MemberKey`).

All Non-Clustered Reporting / Lookup Indexes (`IX_*` Composite, Covering `INCLUDE`, and hot-subset Filtered Indexes) are deferred to `sql/optimizations/02_apply_tuned_indexes.sql` for three reasons:
1. **Clean Scenario B Baseline:** Guarantees `Q1`–`Q4` start in an authentic PK-only Baseline state (Clustered Index Scans) for apples-to-apples `STATISTICS IO/TIME` and `.sqlplan` before/after comparison.
2. **High-Throughput Bulk Seeding:** Loading ~4.8M rows via `SQLServerBulkCopy` without secondary reporting B-Trees avoids page splits and index write amplification.
3. **Reproducible Experiments:** `01_drop_nonclustered_indexes.sql` only drops `IX_*` tuning indexes while preserving all `PK_*` and `UQ_*` integrity structures.

---

## 5. LAB 3 Read-Only Views & Least-Privilege Security Contract

Defined in [sql/views/readonly_views_lab3.sql](file:///home/cong_chung/projects/multibranch-core-lab/sql/views/readonly_views_lab3.sql). All 4 views expose `branch_id` for SQL AST RBAC injection and strictly exclude PII (`full_name`, `phone`, `email`, `national_id`, `gateway_ref`):

| View | Purpose | Key Output Columns |
| :--- | :--- | :--- |
| `dbo.vw_BranchRevenueMonthly` | Monthly revenue by branch & category (`status = 'SUCCESS'` only, frozen `amount_paid`) | `branch_id`, `branch_code`, `branch_name`, `city`, `year_month`, `service_category`, `transaction_count`, `total_revenue`, `new_purchase_revenue`, `renewal_revenue` |
| `dbo.vw_CheckInPeakHours` | Branch-local hourly check-in density (feeds Q2, LAB 2 demand, LAB 3 ops Q&A) | `branch_id`, `branch_code`, `branch_name`, `checkin_date`, `day_of_week`, `is_weekend`, `hour_of_day`, `total_checkins`, `walkin_checkins`, `booking_checkins`, `auto_closed_count`, `avg_duration_minutes` |
| `dbo.vw_SubscriptionStatus` | Member subscription health & expiry monitoring (zero PII) | `subscription_id`, `branch_id`, `branch_code`, `branch_name`, `member_id`, `member_code`, `package_id`, `package_name`, `service_category`, `billing_type`, `status`, `start_date`, `end_date`, `days_remaining`, `initial_sessions`, `remaining_sessions` |
| `dbo.vw_SlotUtilization` | Slot capacity & occupancy analytics | `slot_id`, `branch_id`, `branch_code`, `branch_name`, `service_category`, `slot_type`, `title`, `slot_date`, `start_hour`, `start_time`, `end_time`, `max_capacity`, `booked_count`, `utilization_pct`, `status` |

- **Least-Privilege Account (`lab_ai_readonly`):** Granted `SELECT` exclusively on the 4 views above; zero permissions on base tables (verified by testing SQL Server error `229` on base-table `SELECT`).

---

## 6. Deterministic Seeder Profiles (`SQLServerBulkCopy`, `SEED_RANDOM_SEED=20260401`)

| Table | `SMALL` (~100k) | `FULL` (~4.8M) | Consistency & Realism Rules |
| :--- | ---: | ---: | :--- |
| `Branches` | 20 | 20 | 4 `FLAGSHIP` (~40% traffic), 10 `STANDARD` (~45%), 6 `COMPACT` (~15%), `Asia/Ho_Chi_Minh` (`+420`) |
| `ServicePackages` | 50 | 50 | All 5 `service_category` values, mix of `TIME_BASED` & `SESSION_BASED` |
| `BranchPackages` | 538 | 538 | Every `ALL_BRANCHES` package mapped to all 20 branches for uniform `JOIN` checks |
| `AccessDevices` | 200 | 200 | 10/branch: 2 `MAIN_GATE`, 6 `STUDIO_SCANNER`, 2 `RECEPTION_POS` |
| `Members` | 5,000 | 100,000 | ~92% `ACTIVE`, ~5% `INACTIVE`, ~3% `SUSPENDED` |
| `Staff` | 100 | 500 | Full LAB 2 roles, `hourly_rate`, `overtime_multiplier`, weekly hour caps |
| `StaffSkills` | 211 | ~1,100 | 2–3 skills/staff |
| `StaffEligibleBranches` | 244 | ~1,250 | Home branch + 1–2 transferable same-city branches |
| `MemberSubscriptions` | 10,000 | 300,000 | Multi-category combos (e.g., Gym + Yoga); ~35% `ACTIVE` (~7% expiring ≤14d or ≤3 sessions for Q3) |
| `ScheduleSlots` | 8,000 | 200,000 | 12-month history + 30-day future open slots |
| `Bookings` | 26,000 | 1,200,000 | `ScheduleSlots.booked_count` = exact count of `CONFIRMED` + `ATTENDED` + `NO_SHOW` |
| `CheckInLogs` | 40,000 | 2,500,000 | Local peak `17:00–20:00` (~45%), morning `06:00–09:00` (~20%), weekend ×1.35; `OPEN` (~0.5%) strictly within last 1–3 hours; older unclosed rows are `AUTO_CLOSED` with capped duration |
| `PaymentTransactions` | 10,000 | 500,000 | ~94% `SUCCESS`, ~4% `FAILED` (`subscription_id IS NULL`), ~2% `REFUNDED`; frozen historical `amount_paid` |
| `IdempotencyKeys` | 0 | 0 | Populated dynamically by Flow 3 & integration tests |
| **Total** | **100,363** | **~4,803,650** | Post-load runs `WITH CHECK CHECK CONSTRAINT ALL`, `DBCC CHECKIDENT`, and `UPDATE STATISTICS` |
