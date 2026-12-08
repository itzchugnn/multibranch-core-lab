# Kiến trúc Cơ sở dữ liệu Cuối cùng (Living Database Architecture — LAB 1)

> **Vai trò tài liệu:** Đây là tài liệu sống duy nhất (**Single Source of Truth**) nắm giữ phiên bản kiến trúc CSDL mới nhất của hệ thống, được cập nhật liên tục sau mỗi cột mốc thiết kế (`M1.1` → `M1.6`) và đồng bộ 1-1 với `V2__core_schema.sql` cùng `sql/views/readonly_views_lab3.sql`.
>
> **Phiên bản hiện hành:** **`V2 (Pre-Audit)`** — phản ánh schema `V2__core_schema.sql` đang chạy trong repo; sẽ được rà soát, đối chiếu ngược và cập nhật chính thức sau khi hoàn tất quy trình thiết kế học thuật `M1.1 → M1.6`.
>
> **Hệ quản trị CSDL:** MS SQL Server 2022 Developer Edition (bật `READ_COMMITTED_SNAPSHOT ON`, bật Query Store)

---

## Bản đồ các Giai đoạn Thiết kế CSDL

| Giai đoạn | Thư mục / Tài liệu | Trạng thái |
| :--- | :--- | :---: |
| **Phase 0 — Yêu cầu & Ràng buộc (`M1.1`)** | [`00-requirements/requirements_and_constraints.md`](00-requirements/requirements_and_constraints.md) | Đang thảo luận |
| **Phase 1 — Thiết kế Quan niệm (`M1.2`)** | [`01-conceptual/conceptual_erd.md`](01-conceptual/conceptual_erd.md) | Chờ chốt `M1.1` |
| **Phase 2 — Thiết kế Logic & Chuẩn hóa (`M1.3`)** | [`02-logical/logical_normalization.md`](02-logical/logical_normalization.md) | Chờ chốt `M1.2` |
| **Phase 3A — Phân tích Tải & Bảng Truy xuất (`M1.4`)** | [`03-physical/workload_and_sizing.md`](03-physical/workload_and_sizing.md) | Chờ chốt `M1.3` |
| **Phase 3B — Thiết kế Vật lý, Tối ưu & Đối chiếu (`M1.5`–`M1.6`)** | [`03-physical/physical_design_and_tuning.md`](03-physical/physical_design_and_tuning.md) | Chờ chốt `M1.4` |

---

## 1. Sơ đồ Thực thể — Mối quan hệ Hiện hành (Current Physical ERD — `V2__core_schema.sql`)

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
        varchar timezone "IANA mac dinh Asia/Ho_Chi_Minh"
        smallint utc_offset_minutes "Mac dinh 420"
        bit is_active
        datetime2 created_at "DATETIME2(0) UTC"
    }
    ServicePackages {
        smallint package_id PK
        varchar package_code UK "VARCHAR(24)"
        nvarchar package_name "NVARCHAR(120)"
        varchar service_category "GYM|YOGA|PILATES|PT|ALL_ACCESS"
        varchar billing_type "SESSION_BASED|TIME_BASED"
        smallint total_sessions "NULL neu TIME_BASED"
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
        varchar primary_role "Vai tro LAB 2"
        smallint home_branch_id FK
        decimal hourly_rate "DECIMAL(10,2) LAB 2"
        decimal overtime_multiplier "DECIMAL(4,2) mac dinh 1.50"
        tinyint std_weekly_hours "Mac dinh 40"
        tinyint max_weekly_hours "Mac dinh 52"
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
        date start_date "Ngay dia phuong chi nhanh"
        date end_date "Ngay dia phuong chi nhanh"
        smallint initial_sessions "NULL neu TIME_BASED"
        smallint remaining_sessions "NULL neu TIME_BASED, >= 0"
        int version "Khoa lac quan Optimistic lock"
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
        int version "Khoa lac quan Optimistic lock"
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
        bit refunded "1 chi khi CANCELED >= 2h"
        datetime2 booked_at "DATETIME2(3) UTC"
        datetime2 attended_at "DATETIME2(3) UTC, NOT NULL khi ATTENDED"
        datetime2 canceled_at "DATETIME2(3) UTC, NOT NULL khi CANCELED"
    }
    CheckInLogs {
        bigint checkin_id PK
        int member_id FK
        smallint branch_id FK
        bigint subscription_id FK
        bigint booking_id FK "NULL neu WALK_IN"
        smallint device_id FK
        varchar checkin_type "WALK_IN|BOOKING"
        bit session_deducted
        datetime2 checkin_time "DATETIME2(3) UTC"
        datetime2 checkout_time "DATETIME2(3) UTC, NULL khi OPEN"
        varchar checkout_status "OPEN|CHECKED_OUT|AUTO_CLOSED"
        smallint duration_minutes "NULL khi OPEN"
        datetime2 created_at "DATETIME2(3) UTC"
    }
    PaymentTransactions {
        bigint transaction_id PK
        int member_id FK
        bigint subscription_id FK "NULL khi va chi khi FAILED"
        smallint branch_id FK
        smallint package_id FK
        varchar transaction_type "NEW_PURCHASE|RENEWAL|REFUND"
        decimal amount_paid "DECIMAL(12,2) dong bang lich su"
        char currency "CHAR(3) mac dinh VND"
        varchar payment_method "CARD|BANK_TRANSFER|E_WALLET|CASH"
        varchar status "SUCCESS|FAILED|REFUNDED"
        varchar gateway_ref "Nhay cam, an khoi LAB 3 views"
        datetime2 paid_at "DATETIME2(3) UTC"
        datetime2 created_at "DATETIME2(3) UTC"
    }
    IdempotencyKeys {
        bigint idempotency_id PK
        int member_id FK,UK "UK to hop cung idempotency_key"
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

## 2. Tối ưu Lưu trữ & Kiểu dữ liệu T-SQL (~4,8 triệu dòng / 4 GB RAM MSSQL)

- **Khóa số nguyên gọn:** `SMALLINT` (2B) cho `branch_id`, `package_id`, `device_id`, số lượt, sức chứa, thời lượng, `utc_offset_minutes`; `INT` (4B) cho `member_id`, `staff_id`, `version`; `BIGINT` (8B) cho các bảng giao dịch/nhật ký quy mô lớn.
- **Tách chuỗi ASCII và Unicode:** `VARCHAR` cho mã code, enum, hash, SĐT/email/CCCD; `NVARCHAR` chỉ dùng cho cột hiển thị tiếng Việt có dấu.
- **Mốc thời gian UTC gọn & SARGable:** `DATETIME2(0)` (6B) cho lịch/danh mục, `DATETIME2(3)` (7B) cho log/thanh toán (lưu UTC). Chỉ dùng `DATEADD(MINUTE, b.utc_offset_minutes, ...)` ở `SELECT`/`GROUP BY` (và tính ngày hết hạn địa phương); mọi điều kiện `WHERE` theo thời gian so sánh trực tiếp trên cột UTC gốc.

---

## 3. Tóm tắt 14 Bảng lõi, Ràng buộc & Integrity Indexes (`V2__core_schema.sql`)

### 3.1. Danh mục & Kiểm soát ra vào
1. **`dbo.Branches`**: `PK(branch_id)`, `UQ(branch_code)`, `CK(tier IN ('FLAGSHIP','STANDARD','COMPACT'))`, `CK(utc_offset_minutes BETWEEN -720 AND 840)`.
2. **`dbo.ServicePackages`**: `PK(package_id)`, `UQ(package_code)`, `CK(service_category IN ('GYM','YOGA','PILATES','PT','ALL_ACCESS'))`, `CK(billing_type IN ('SESSION_BASED','TIME_BASED'))`, `CK` đồng bộ `billing_type`/`total_sessions`, `CK(duration_days > 0)`, `CK(list_price >= 0)`, `CK(scope_type IN ('SINGLE_BRANCH','MULTI_BRANCH','ALL_BRANCHES'))`.
3. **`dbo.BranchPackages`**: `PK(branch_id, package_id)`, FK -> `Branches`, `ServicePackages`. Gói `ALL_BRANCHES` nạp đủ 20 chi nhánh để kiểm tra bằng 1 `JOIN` đồng nhất (không `OR`).
4. **`dbo.AccessDevices`**: `PK(device_id)`, `UQ(device_code)`, FK -> `Branches`, `CK(device_type IN ('MAIN_GATE','STUDIO_SCANNER','RECEPTION_POS'))`, `CK(zone_category IN ('GYM','YOGA','PILATES','PT','ALL'))`.

### 3.2. Hội viên & Nhân sự tương thích LAB 2
5. **`dbo.Members`**: `PK(member_id)`, `UQ(member_code)`, FK -> `Branches(home_branch_id)`, `CK(status IN ('ACTIVE','SUSPENDED','INACTIVE'))`. Cột PII (`full_name`, `phone`, `email`, `national_id`) ẩn hoàn toàn khỏi LAB 3 Views.
6. **`dbo.Staff`** *(LAB 2)*: `PK(staff_id)`, `UQ(staff_code)`, FK -> `Branches(home_branch_id)`, đủ cột `hourly_rate`, `overtime_multiplier`, `std_weekly_hours`, `max_weekly_hours` kèm CHECK hợp lệ.
7. **`dbo.StaffSkills`** *(LAB 2)*: `PK(staff_id, skill_code)`, FK -> `Staff`, `CK(proficiency_level BETWEEN 1 AND 5)`.
8. **`dbo.StaffEligibleBranches`** *(LAB 2)*: `PK(staff_id, branch_id)`, FK -> `Staff`, `Branches`.

### 3.3. Bảng Nghiệp vụ giao dịch lõi
9. **`dbo.MemberSubscriptions`**: `PK(subscription_id)`, `version INT DEFAULT 0`, `CK(remaining_sessions >= 0)`, `CK` đồng bộ `initial_sessions`/`remaining_sessions`, `CK(end_date >= start_date)`, `CK(status IN ('ACTIVE','EXPIRED','DEPLETED','CANCELED'))`.
10. **`dbo.ScheduleSlots`**: `PK(slot_id)`, `version INT DEFAULT 0`, `CK(end_time > start_time)`, `CK(max_capacity > 0)`, `CK(booked_count >= 0 AND booked_count <= max_capacity)`, `CK(status IN ('OPEN','FULL','CANCELED','COMPLETED'))`.
11. **`dbo.Bookings`**: `PK(booking_id)`, `CK(status IN ('CONFIRMED','ATTENDED','CANCELED','NO_SHOW'))`, `CK` đồng bộ `attended_at`/`canceled_at`/`refunded`, **Filtered Unique Index** `UQ_Bookings_ActiveMemberSlot (member_id, slot_id) WHERE status IN ('CONFIRMED','ATTENDED')`.

### 3.4. Nhật ký Tải lớn & Khóa lũy đẳng
12. **`dbo.CheckInLogs`**: `PK(checkin_id)`, `CK` đồng bộ `checkin_type`/`booking_id` và `checkout_status`/`checkout_time`/`duration_minutes`, **Filtered Unique Indexes** `UQ_CheckInLogs_OneOpenSessionPerMember (member_id) WHERE checkout_time IS NULL` và `UQ_CheckInLogs_OneGateEntryPerBooking (booking_id) WHERE booking_id IS NOT NULL`.
13. **`dbo.PaymentTransactions`**: `PK(transaction_id)`, `subscription_id BIGINT NULL`, `amount_paid` đóng băng lịch sử, `CK((status = 'FAILED' AND subscription_id IS NULL) OR (status IN ('SUCCESS','REFUNDED') AND subscription_id IS NOT NULL))`.
14. **`dbo.IdempotencyKeys`**: `PK(idempotency_id)`, `UQ_IdempotencyKeys_MemberKey (member_id, idempotency_key)`, `CK(status IN ('IN_PROGRESS','COMPLETED','FAILED'))`.

---

## 4. Kỷ luật Baseline (Chưa tạo Reporting Index trong `V2`)
`V2__core_schema.sql` chỉ tạo Clustered PK và các Integrity Unique / Filtered Unique Index (`UQ_*`). Toàn bộ Non-Clustered Reporting Index (`IX_*`) tách riêng sang `sql/optimizations/02_apply_tuned_indexes.sql` để giữ sạch Baseline cho Kịch bản B và tối đa tốc độ nạp `SQLServerBulkCopy`.

---

## 5. Hợp đồng 4 Read-Only Views & Phân quyền LAB 3
Định nghĩa tại [`sql/views/readonly_views_lab3.sql`](../../sql/views/readonly_views_lab3.sql). Cả 4 views đều lộ `branch_id`, loại bỏ hoàn toàn PII và chỉ `GRANT SELECT` cho `lab_ai_readonly`:
- `dbo.vw_BranchRevenueMonthly`
- `dbo.vw_CheckInPeakHours`
- `dbo.vw_SubscriptionStatus`
- `dbo.vw_SlotUtilization`

---

## 6. Cấu hình Bộ sinh dữ liệu (`SQLServerBulkCopy`, `SEED_RANDOM_SEED=20260401`)

| Bảng | `SMALL` (~100k) | `FULL` (~4,8M) | Quy tắc nhất quán & phân phối |
| :--- | ---: | ---: | :--- |
| `Branches` | 20 | 20 | 4 `FLAGSHIP` (~40%), 10 `STANDARD` (~45%), 6 `COMPACT` (~15%), `Asia/Ho_Chi_Minh` (`+420`) |
| `ServicePackages` | 50 | 50 | Đủ 5 `service_category`, cả `TIME_BASED` & `SESSION_BASED` |
| `BranchPackages` | 538 | 538 | Gói `ALL_BRANCHES` nạp đủ 20 chi nhánh |
| `AccessDevices` | 200 | 200 | 10/chi nhánh (`MAIN_GATE`, `STUDIO_SCANNER`, `RECEPTION_POS`) |
| `Members` | 5.000 | 100.000 | ~92% `ACTIVE`, ~5% `INACTIVE`, ~3% `SUSPENDED` |
| `Staff` (+ Skills/Eligible) | 100 (+455) | 500 (+~2.350) | Đủ 5 vai trò LAB 2 + lương/overtime/giờ tuần |
| `MemberSubscriptions` | 10.000 | 300.000 | Có combo nhiều gói; ~35% `ACTIVE` (~7% cảnh báo Q3) |
| `ScheduleSlots` | 8.000 | 200.000 | 12 tháng lịch sử + 30 ngày tương lai |
| `Bookings` | 26.000 | 1.200.000 | `booked_count` = tổng `CONFIRMED` + `ATTENDED` + `NO_SHOW` |
| `CheckInLogs` | 40.000 | 2.500.000 | Cao điểm `17:00–20:00` (~45%), cuối tuần ×1,35; `OPEN` chỉ trong 1–3h gần nhất; `AUTO_CLOSED` có trần thời lượng |
| `PaymentTransactions` | 10.000 | 500.000 | ~94% `SUCCESS`, ~4% `FAILED` (`subscription_id NULL`), ~2% `REFUNDED`; đóng băng `amount_paid` |
| `IdempotencyKeys` | 0 | 0 | Sinh động bởi Luồng 3 & kiểm thử |
| **Tổng cộng** | **100.363** | **~4.803.650** | Sau nạp chạy `WITH CHECK CHECK CONSTRAINT ALL`, `DBCC CHECKIDENT` & `UPDATE STATISTICS` |
