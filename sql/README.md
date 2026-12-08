# Thư mục Tập lệnh SQL Quản trị & Thực nghiệm (`sql/`)

Thư mục này chứa các script T-SQL **chạy có chủ đích bên ngoài Flyway** (quản trị, phân quyền, benchmark và kiểm chứng), được mount chỉ đọc vào container `lab1-mssql` tại `/workspace/sql`.

> **Phân biệt vai trò:** Các file khởi tạo/thay đổi cấu trúc bảng lõi (DDL chạy tự động khi ứng dụng khởi động) nằm tại [`src/main/resources/db/migration/`](../src/main/resources/db/migration/) do **Flyway** quản lý.

## Phân tách thư mục con

| Thư mục | Vai trò | Lệnh chạy chuẩn |
| :--- | :--- | :--- |
| **`sql/views/`** | Định nghĩa 4 Read-Only Views cho LAB 3 và cấp quyền `SELECT` tối thiểu cho `lab_ai_readonly`. | `make db-views` |
| **`sql/optimizations/`** | Kịch bản B: tách riêng thao tác gỡ chỉ mục báo cáo (`01_drop_nonclustered_indexes.sql`), áp dụng chỉ mục tối ưu (`02_apply_tuned_indexes.sql`) và Partitioning tùy chọn (`03_partitioning_checkin_logs.sql`). | `make bench-baseline`, `make bench-apply-indexes` |
| **`sql/verification/`** | Kiểm chứng sau khi seed: đếm dòng, kiểm tra `is_not_trusted = 0`, bất biến nghiệp vụ, phân phối giờ cao điểm và xác minh chặn quyền RBAC (`error 229`). | `make verify-seed` |
| **`sql/procedures/`** *(dự kiến M1.5)* | Stored Procedures bảo trì theo batch chọn lọc (`usp_CleanupExpiredIdempotencyKeys`, `usp_AutoCloseStaleCheckInsBatch`) và Inline TVF nếu áp dụng. | Sẽ bổ sung sau khi chốt `M1.5` |
