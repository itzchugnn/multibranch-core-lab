# Kiến trúc Hệ thống (LAB 1)

> Trạng thái: **Hoàn tất Giai đoạn 1** (`V2__core_schema.sql`, 4 Read-Only Views cho LAB 3 và bộ sinh dữ liệu `SQLServerBulkCopy` đã được kiểm chứng) — Sơ đồ tuần tự và đặc tả chi tiết các luồng API sẽ được bổ sung ở Giai đoạn 2–3.

## Các quyết định kiến trúc đã chốt (Locked Decisions)
- **Truy xuất dữ liệu (Data Access):** Dùng thuần Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`) + Flyway SQL để kiểm soát trực tiếp câu lệnh T-SQL, lock hint và Execution Plan (không dùng Spring Data JPA / Hibernate).
- **Cô lập giao dịch & Khóa bi quan (Isolation & Pessimistic Lock):** MS SQL Server 2022 Developer Edition bật `READ_COMMITTED_SNAPSHOT ON` (RCSI) kết hợp tường minh `WITH (UPDLOCK, ROWLOCK)` cho nhánh Pessimistic Locking.
- **Khóa lạc quan (Optimistic Concurrency):** Dùng cột tường minh `version INT NOT NULL DEFAULT 0` kết hợp cơ chế retry có giới hạn với Exponential Backoff + Jitter.
- **Chuyển đổi chiến lược khóa:** Mặc định đọc từ biến môi trường `APP_LOCK_STRATEGY`; chỉ cho phép ghi đè qua HTTP header `X-Lock-Strategy` (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`) ở profile `test` và `bench`.
- **Tính lũy đẳng (Idempotency):** Phạm vi theo `(member_id, idempotency_key)` kèm mã băm SHA-256 của request payload (trả `422 Unprocessable Entity` khi lệch payload, trả `409 Conflict` kèm header `Retry-After` nếu request đầu đang `IN_PROGRESS`).
- **Quy tắc toàn vẹn nghiệp vụ & Ca biên:**
  - Đối chiếu `AccessDevices` (`device_type`, `zone_category`) với `ServicePackages` / `ScheduleSlots` (`service_category`); tự động chọn gói ưu tiên `TIME_BASED` trước `SESSION_BASED`, sau đó chọn `end_date ASC`.
  - Tách bạch phiên hiện diện tòa nhà (`CheckInLogs`, tối đa 1 phiên mở/hội viên) với điểm danh lớp học (`Bookings.status = 'ATTENDED'`, `attended_at`) để xử lý trọn vẹn ca Combo Gym → Yoga mà không trừ lượt lần 2.
  - Tự động đóng phiên `CheckInLogs` mở quá hạn (> 12 giờ hoặc từ ngày địa phương trước đó) với `checkout_status = 'AUTO_CLOSED'` và thời lượng có trần trước khi mở phiên mới.
  - Cho phép hủy rồi đặt lại cùng slot nhờ Filtered Unique Index `Bookings (member_id, slot_id) WHERE status IN ('CONFIRMED', 'ATTENDED')`; hủy muộn (< 2 giờ) vẫn giải phóng `booked_count - 1` nhưng `refunded = false`; khi đặt lịch bắt buộc kiểm tra `subscription.end_date >= slot.start_time` theo ngày địa phương chi nhánh.
  - Đóng băng doanh thu lịch sử trong `PaymentTransactions.amount_paid` (`subscription_id` là `NULL` khi và chỉ khi `status = 'FAILED'`); toàn bộ mốc thời gian lưu ở UTC, chỉ dùng `Branches.timezone` + `utc_offset_minutes` ở mệnh đề `SELECT`/`GROUP BY` để giữ điều kiện `WHERE` SARGable.
- **Tái sử dụng liên LAB:** Giữ trọn vẹn schema `Branches`, `Staff` (+ `StaffSkills`, `StaffEligibleBranches`) cho LAB 2; cung cấp 4 Read-Only Views không chứa PII, lộ `branch_id` cùng tài khoản tối thiểu `lab_ai_readonly` cho LAB 3.
