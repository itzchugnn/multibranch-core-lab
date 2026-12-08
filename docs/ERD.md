# Sơ đồ ERD & Hợp đồng Lược đồ CSDL (LAB 1)

> Trạng thái: **Đã triển khai trong `V2__core_schema.sql` & `sql/views/readonly_views_lab3.sql`**
> Hệ quản trị CSDL: **MS SQL Server 2022 Developer Edition** (bật `READ_COMMITTED_SNAPSHOT ON`, bật Query Store)

---

## 1. Sơ đồ Thực thể — Mối quan hệ (Entity-Relationship Diagram)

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

## 2. Tối ưu Lưu trữ & Kiểu dữ liệu T-SQL (~4,8 triệu dòng trong giới hạn 4 GB RAM MSSQL)

- **Khóa số nguyên gọn:** Dùng `SMALLINT` (2 byte) cho `branch_id`, `package_id`, `device_id`, `total_sessions`, `remaining_sessions`, `max_capacity`, `booked_count`, `duration_minutes`, `utc_offset_minutes`; `INT` (4 byte) cho `member_id`, `staff_id` và cột khóa lạc quan `version`; `BIGINT` (8 byte) cho các bảng giao dịch/nhật ký quy mô lớn (`subscription_id`, `slot_id`, `booking_id`, `checkin_id`, `transaction_id`, `idempotency_id`).
- **Tách chuỗi ASCII và Unicode:** Dùng `VARCHAR` cho mã code, enum, mã băm, SĐT/email/CCCD; chỉ dùng `NVARCHAR` cho các cột hiển thị tiếng Việt có dấu (`branch_name`, `city`, `address`, `package_name`, `full_name`, `title`).
- **Mốc thời gian UTC gọn:** Dùng `DATETIME2(0)` (6 byte) cho lịch/danh mục và `DATETIME2(3)` (7 byte) cho nhật ký/thanh toán. Toàn bộ mốc thời gian lưu theo UTC.
- **Múi giờ & tính SARGable:** `Branches` lưu đồng thời tên múi giờ IANA `timezone` (`Asia/Ho_Chi_Minh` cho Java `ZoneId`) và `utc_offset_minutes` (`420` cho UTC+7). Các truy vấn chỉ dùng `DATEADD(MINUTE, b.utc_offset_minutes, ...)` trong mệnh đề `SELECT`/`GROUP BY` (và tính ngày hết hạn địa phương), còn mọi điều kiện lọc khoảng thời gian trong `WHERE` so sánh trực tiếp trên cột UTC gốc để bảo toàn khả năng Index Seek ở Kịch bản B.

---

## 3. Chi tiết 14 Bảng lõi, Ràng buộc & Integrity Indexes (`V2__core_schema.sql`)

### 3.1. Danh mục & Kiểm soát ra vào
1. **`dbo.Branches`**
   - PK: `PK_Branches (branch_id)` | Unique: `UQ_Branches_Code (branch_code)`
   - Check: `tier IN ('FLAGSHIP', 'STANDARD', 'COMPACT')`, `utc_offset_minutes BETWEEN -720 AND 840`.
2. **`dbo.ServicePackages`**
   - PK: `PK_ServicePackages (package_id)` | Unique: `UQ_ServicePackages_Code (package_code)`
   - Check: `service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')`, `billing_type IN ('SESSION_BASED', 'TIME_BASED')`, `(billing_type = 'SESSION_BASED' AND total_sessions > 0) OR (billing_type = 'TIME_BASED' AND total_sessions IS NULL)`, `duration_days > 0`, `list_price >= 0`, `scope_type IN ('SINGLE_BRANCH', 'MULTI_BRANCH', 'ALL_BRANCHES')`.
3. **`dbo.BranchPackages`**
   - PK: `PK_BranchPackages (branch_id, package_id)` | FK -> `Branches`, `ServicePackages`
   - Quy ước: Gói `ALL_BRANCHES` vẫn nạp đủ 20 dòng `(branch_id, package_id)` để truy vấn kiểm tra quyền chi nhánh dùng 1 phép `JOIN` đồng nhất (không dùng `OR`).
4. **`dbo.AccessDevices`**
   - PK: `PK_AccessDevices (device_id)` | Unique: `UQ_AccessDevices_Code (device_code)` | FK -> `Branches`
   - Check: `device_type IN ('MAIN_GATE', 'STUDIO_SCANNER', 'RECEPTION_POS')`, `zone_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL')`.

### 3.2. Hội viên & Nhân sự tương thích LAB 2
5. **`dbo.Members`**
   - PK: `PK_Members (member_id)` | Unique: `UQ_Members_Code (member_code)` | FK -> `Branches(home_branch_id)`
   - Các cột PII (`full_name`, `phone`, `email`, `national_id`) bị loại bỏ hoàn toàn khỏi 4 View LAB 3.
   - Check: `status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')`.
6. **`dbo.Staff`** *(Hợp đồng LAB 2)*
   - PK: `PK_Staff (staff_id)` | Unique: `UQ_Staff_Code (staff_code)` | FK -> `Branches(home_branch_id)`
   - Lưu đủ các cột phục vụ xếp ca LAB 2: `home_branch_id`, `hourly_rate`, `overtime_multiplier`, `std_weekly_hours`, `max_weekly_hours`.
   - Check: `primary_role IN ('RECEPTIONIST', 'PERSONAL_TRAINER', 'GROUP_INSTRUCTOR', 'TECHNICIAN', 'SHIFT_MANAGER')`, `hourly_rate > 0`, `overtime_multiplier BETWEEN 1.00 AND 3.00`, `std_weekly_hours > 0 AND std_weekly_hours <= 60`, `max_weekly_hours >= std_weekly_hours AND max_weekly_hours <= 72`.
7. **`dbo.StaffSkills`** *(Hợp đồng LAB 2)*
   - PK: `PK_StaffSkills (staff_id, skill_code)` | FK -> `Staff`
   - Check: `skill_code IN ('RECEPTION', 'PT_CERTIFIED', 'YOGA', 'PILATES', 'HIIT', 'SPINNING', 'EQUIPMENT_TECH', 'SHIFT_LEAD', 'FIRST_AID')`, `proficiency_level BETWEEN 1 AND 5`.
8. **`dbo.StaffEligibleBranches`** *(Hợp đồng LAB 2)*
   - PK: `PK_StaffEligibleBranches (staff_id, branch_id)` | FK -> `Staff`, `Branches`.

### 3.3. Bảng Nghiệp vụ giao dịch lõi
9. **`dbo.MemberSubscriptions`**
   - PK: `PK_MemberSubscriptions (subscription_id)` | FK -> `Members`, `ServicePackages`, `Branches(purchased_branch_id)`
   - Khóa lạc quan: `version INT NOT NULL DEFAULT 0`.
   - Check:
     - `remaining_sessions >= 0` (cho phép `NULL` với `TIME_BASED`, chặn mọi giá trị âm)
     - `(initial_sessions IS NULL AND remaining_sessions IS NULL) OR (initial_sessions IS NOT NULL AND remaining_sessions IS NOT NULL AND remaining_sessions <= initial_sessions)`
     - `end_date >= start_date` (ngày địa phương chi nhánh)
     - `status IN ('ACTIVE', 'EXPIRED', 'DEPLETED', 'CANCELED')`
10. **`dbo.ScheduleSlots`**
    - PK: `PK_ScheduleSlots (slot_id)` | FK -> `Branches`, `Staff`
    - Khóa lạc quan: `version INT NOT NULL DEFAULT 0`.
    - Check: `service_category IN ('GYM', 'YOGA', 'PILATES', 'PT', 'ALL_ACCESS')`, `slot_type IN ('GROUP_CLASS', 'PT_ONE_ON_ONE', 'SMALL_GROUP')`, `end_time > start_time`, `max_capacity > 0`, `booked_count >= 0 AND booked_count <= max_capacity`, `status IN ('OPEN', 'FULL', 'CANCELED', 'COMPLETED')`.
11. **`dbo.Bookings`**
    - PK: `PK_Bookings (booking_id)` | FK -> `ScheduleSlots`, `Members`, `MemberSubscriptions`, `Branches`
    - Check:
      - `status IN ('CONFIRMED', 'ATTENDED', 'CANCELED', 'NO_SHOW')`
      - `(status = 'ATTENDED' AND attended_at IS NOT NULL) OR (status <> 'ATTENDED' AND attended_at IS NULL)`
      - `(status = 'CANCELED' AND canceled_at IS NOT NULL) OR (status <> 'CANCELED' AND canceled_at IS NULL)`
      - `refunded = 0 OR status = 'CANCELED'`
    - **Integrity Filtered Unique Index:**
      `UQ_Bookings_ActiveMemberSlot ON dbo.Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')`
      *(Cho phép đặt lại sau khi hủy `CANCELED`, đồng thời chặn đặt trùng khi đang `CONFIRMED` hoặc đã `ATTENDED`.)*

### 3.4. Nhật ký Tải lớn & Khóa lũy đẳng
12. **`dbo.CheckInLogs`**
    - PK: `PK_CheckInLogs (checkin_id)` | FK -> `Members`, `Branches`, `MemberSubscriptions`, `Bookings`, `AccessDevices`
    - Check:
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
    - PK: `PK_PaymentTransactions (transaction_id)` | FK -> `Members`, `MemberSubscriptions` (nullable), `Branches`, `ServicePackages`
    - Số tiền đóng băng lịch sử: `amount_paid DECIMAL(12,2)` (không nối sang giá niêm yết `list_price` khi làm báo cáo doanh thu).
    - Check:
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

## 4. Vì sao `V2__core_schema.sql` chưa tạo Non-Clustered Reporting Index (Kỷ luật Baseline Kịch bản B)

`V2__core_schema.sql` cố ý chỉ tạo:
1. Clustered Primary Key (`PK_*`) trên toàn bộ 14 bảng.
2. Các ràng buộc duy nhất theo khóa tự nhiên (`UQ_*`) và **Integrity Filtered Unique Indexes** bắt buộc để bảo vệ tính đúng đắn nghiệp vụ ở tầng DB (`UQ_Bookings_ActiveMemberSlot`, `UQ_CheckInLogs_OneOpenSessionPerMember`, `UQ_CheckInLogs_OneGateEntryPerBooking`, `UQ_IdempotencyKeys_MemberKey`).

Toàn bộ Non-Clustered Reporting / Lookup Indexes (`IX_*` Composite, Covering `INCLUDE` và Filtered Index cho tập nóng) được tách riêng sang `sql/optimizations/02_apply_tuned_indexes.sql` vì 3 lý do:
1. **Giữ sạch trạng thái Baseline cho Kịch bản B:** Đảm bảo `Q1`–`Q4` bắt đầu ở trạng thái chỉ có PK (Clustered Index Scan) để so sánh công bằng `STATISTICS IO/TIME` và `.sqlplan` trước/sau tối ưu.
2. **Tối đa tốc độ Bulk Seeding:** Nạp ~4,8 triệu dòng bằng `SQLServerBulkCopy` khi chưa có các cây B-Tree báo cáo phụ giúp tránh phân trang (page splits) và khuếch đại ghi đĩa.
3. **Tái lập thực nghiệm dễ dàng:** `01_drop_nonclustered_indexes.sql` chỉ gỡ các chỉ mục tối ưu `IX_*` mà vẫn bảo toàn tuyệt đối các cấu trúc toàn vẹn `PK_*` và `UQ_*`.

---

## 5. Hợp đồng 4 Read-Only Views & Phân quyền tối thiểu cho LAB 3

Định nghĩa tại [sql/views/readonly_views_lab3.sql](file:///home/cong_chung/projects/multibranch-core-lab/sql/views/readonly_views_lab3.sql). Cả 4 views đều lộ `branch_id` phục vụ bơm điều kiện RBAC theo AST và tuyệt đối loại bỏ PII (`full_name`, `phone`, `email`, `national_id`, `gateway_ref`):

| View | Mục đích | Các cột đầu ra chính |
| :--- | :--- | :--- |
| `dbo.vw_BranchRevenueMonthly` | Doanh thu theo tháng, chi nhánh & danh mục (chỉ lấy `status = 'SUCCESS'` trên `amount_paid` đóng băng) | `branch_id`, `branch_code`, `branch_name`, `city`, `year_month`, `service_category`, `transaction_count`, `total_revenue`, `new_purchase_revenue`, `renewal_revenue` |
| `dbo.vw_CheckInPeakHours` | Mật độ check-in theo giờ địa phương chi nhánh (phục vụ Q2, đầu vào LAB 2, hỏi-đáp LAB 3) | `branch_id`, `branch_code`, `branch_name`, `checkin_date`, `day_of_week`, `is_weekend`, `hour_of_day`, `total_checkins`, `walkin_checkins`, `booking_checkins`, `auto_closed_count`, `avg_duration_minutes` |
| `dbo.vw_SubscriptionStatus` | Theo dõi tình trạng & thời hạn gói hội viên (không PII) | `subscription_id`, `branch_id`, `branch_code`, `branch_name`, `member_id`, `member_code`, `package_id`, `package_name`, `service_category`, `billing_type`, `status`, `start_date`, `end_date`, `days_remaining`, `initial_sessions`, `remaining_sessions` |
| `dbo.vw_SlotUtilization` | Phân tích sức chứa & tỷ lệ lấp đầy lớp học | `slot_id`, `branch_id`, `branch_code`, `branch_name`, `service_category`, `slot_type`, `title`, `slot_date`, `start_hour`, `start_time`, `end_time`, `max_capacity`, `booked_count`, `utilization_pct`, `status` |

- **Tài khoản tối thiểu quyền (`lab_ai_readonly`):** Chỉ được cấp `SELECT` trên đúng 4 views trên; không có bất kỳ quyền nào trên bảng gốc (đã kiểm chứng chặn bằng lỗi SQL Server `229`).

---

## 6. Cấu hình Bộ sinh dữ liệu (`SQLServerBulkCopy`, `SEED_RANDOM_SEED=20260401`)

| Bảng | `SMALL` (~100k) | `FULL` (~4,8M) | Quy tắc nhất quán & phân phối thực tế |
| :--- | ---: | ---: | :--- |
| `Branches` | 20 | 20 | 4 `FLAGSHIP` (~40% tải), 10 `STANDARD` (~45%), 6 `COMPACT` (~15%), `Asia/Ho_Chi_Minh` (`+420`) |
| `ServicePackages` | 50 | 50 | Đủ 5 `service_category`, kết hợp `TIME_BASED` & `SESSION_BASED` |
| `BranchPackages` | 538 | 538 | Gói `ALL_BRANCHES` nạp đủ 20 chi nhánh cho phép `JOIN` đồng nhất |
| `AccessDevices` | 200 | 200 | 10 thiết bị/chi nhánh: 2 `MAIN_GATE`, 6 `STUDIO_SCANNER`, 2 `RECEPTION_POS` |
| `Members` | 5.000 | 100.000 | ~92% `ACTIVE`, ~5% `INACTIVE`, ~3% `SUSPENDED` |
| `Staff` | 100 | 500 | Đủ 5 vai trò LAB 2, `hourly_rate`, `overtime_multiplier`, trần giờ tuần |
| `StaffSkills` | 211 | ~1.100 | 2–3 kỹ năng/nhân sự |
| `StaffEligibleBranches` | 244 | ~1.250 | Chi nhánh gốc + 1–2 chi nhánh lân cận cùng thành phố |
| `MemberSubscriptions` | 10.000 | 300.000 | Có hội viên giữ song song nhiều gói khác loại (vd: Gym + Yoga); ~35% `ACTIVE` (~7% sắp hết hạn ≤14 ngày hoặc ≤3 lượt cho Q3) |
| `ScheduleSlots` | 8.000 | 200.000 | 12 tháng lịch sử + 30 ngày tương lai mở sẵn |
| `Bookings` | 26.000 | 1.200.000 | `ScheduleSlots.booked_count` = đúng tổng số bản ghi `CONFIRMED` + `ATTENDED` + `NO_SHOW` |
| `CheckInLogs` | 40.000 | 2.500.000 | Cao điểm tối địa phương `17:00–20:00` (~45%), sáng `06:00–09:00` (~20%), cuối tuần ×1,35; `OPEN` (~0,5%) chỉ nằm trong 1–3 giờ gần nhất; phiên quá hạn cũ sinh `AUTO_CLOSED` có trần thời lượng |
| `PaymentTransactions` | 10.000 | 500.000 | ~94% `SUCCESS`, ~4% `FAILED` (`subscription_id IS NULL`), ~2% `REFUNDED`; đóng băng `amount_paid` lịch sử |
| `IdempotencyKeys` | 0 | 0 | Sinh động bởi Luồng 3 & kiểm thử tích hợp |
| **Tổng cộng** | **100.363** | **~4.803.650** | Sau khi nạp chạy `WITH CHECK CHECK CONSTRAINT ALL`, `DBCC CHECKIDENT` và `UPDATE STATISTICS` |
