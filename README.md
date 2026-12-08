# LAB 1: Hệ thống Backend & MS SQL Server Chịu tải cao cho Chuỗi Đa chi nhánh

Dự án thực nghiệm thiết kế Backend & Cơ sở dữ liệu chuẩn production, mô phỏng **chuỗi trung tâm dịch vụ / phòng tập 15–20 chi nhánh phục vụ 100.000+ hội viên với ~4,5–5,0 triệu bản ghi giao dịch**.

Hệ thống được xây dựng xoay quanh các kịch bản thực nghiệm có thể tái lập 100%, kèm số liệu đo đạc định lượng trước/sau tối ưu trên 3 trụ cột chính:
1. **Kiểm soát đồng thời & Toàn vẹn dữ liệu (Concurrency & Data Integrity):** Ngăn chặn đặt trùng chỗ (Double Booking), mất cập nhật khi trừ lượt (Lost Update), giao dịch thanh toán kép (`Idempotency-Key`) và khắc phục Deadlock (chuẩn hóa thứ tự khóa + Exponential Backoff); đối chiếu thực nghiệm giữa **Pessimistic Locking (`UPDLOCK, ROWLOCK`)** và **Optimistic Locking (`version INT`)**.
2. **Tối ưu truy vấn & Chỉ mục MS SQL Server (Query & Index Tuning):** Tối ưu 4 truy vấn báo cáo đa chi nhánh & phân trang sâu (`Q1`–`Q4`) từ **>1.500 ms xuống <150 ms** và giảm **≥80% Logical Reads** bằng Composite Index, Covering Index (`INCLUDE`), Filtered Index và Keyset Pagination.
3. **Redis Caching & Kiểm thử chịu tải k6 (Caching & Load Testing):** Áp dụng chiến lược Cache-Aside kèm vô hiệu hóa cache nhất quán, kiểm chứng dưới tải Đọc nhiều (80/20) và tải Bùng nổ đặt lịch (200–500 VUs).

---

## Điểm nhấn Kết quả Benchmark

> *Trạng thái: Đã hoàn tất Giai đoạn 1 (`V2__core_schema.sql`, 4 Read-Only Views cho LAB 3 và Java `SQLServerBulkCopy` Seeder đã được kiểm chứng). Các chỉ số benchmark bên dưới giữ nguyên trạng thái `Pending` cho đến khi thực thi Kịch bản A–C và lưu bằng chứng đo gốc tại [`docs/artifacts/`](docs/artifacts/).*

| Kịch bản thực nghiệm | Chỉ số đo lường | Trước tối ưu (Baseline) | Sau tối ưu (Optimized) | Bằng chứng |
| :--- | :--- | :---: | :---: | :--- |
| Kịch bản A: Tranh chấp chỗ cuối (100 request đồng thời) | Số lượt đặt vượt sức chứa | Pending | Pending (mục tiêu `0`) | `mvn verify` |
| Kịch bản B: Truy vấn báo cáo & phân trang sâu (`Q1`–`Q4`) | Thời gian / Logical Reads | Pending | Pending (mục tiêu `<150ms`, `-80%` reads) | [`docs/BENCHMARK.md`](docs/BENCHMARK.md) |
| Kịch bản C: k6 Read-Heavy + Burst Booking | RPS / p95 / Tỷ lệ lỗi 5xx | Pending | Pending | [`docs/artifacts/k6-results/`](docs/artifacts/k6-results/) |

---

## Ngăn xếp Công nghệ (Tech Stack)

- **Backend:** Java 21 LTS, Spring Boot 3.4, Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`), HikariCP
- **Cơ sở dữ liệu:** MS SQL Server 2022 Developer Edition (bật RCSI, bật Query Store), Flyway
- **Cache:** Redis 7.4 (Spring Data Redis / Lettuce)
- **Kiểm thử & Benchmark:** JUnit 5, Testcontainers (MSSQL + Redis), `sqlcmd` (`STATISTICS IO/TIME` & `.sqlplan`), Grafana k6
- **Giám sát (Profile tùy chọn):** Spring Actuator, Micrometer, Prometheus, Grafana

---

## Hướng dẫn Khởi chạy nhanh & Kiểm tra Hạ tầng (Quickstart)

> **Mẹo cho Windows 11 + WSL2:** Hãy clone repository vào hệ thống tệp gốc của WSL2 (ví dụ: `~/projects/multibranch-core-lab`) thay vì `/mnt/c/...` (NTFS/OneDrive) để tránh suy giảm tốc độ I/O 5–10 lần khi build Docker và benchmark 5 triệu dòng.

### Yêu cầu môi trường
- Docker Desktop (đã bật WSL2 backend)
- WSL2 Ubuntu có sẵn OpenJDK 21, `make`, `git`, `curl`, `jq` (tùy chọn cài thêm `mvn` cục bộ)
- Azure Data Studio hoặc SSMS (để mở trực quan file Execution Plan `.sqlplan`)

### 1. Khởi chạy bộ dịch vụ lõi
```bash
cp .env.example .env
make up
```

### 2. Kiểm tra trạng thái hạ tầng (Smoke Check)
```bash
make smoke
```
Kết quả kỳ vọng:
- `/actuator/health` trả về `"status": "UP"` với cả `db` và `redis` hoạt động khỏe mạnh.
- `/api/v1/health/smoke` xác nhận MS SQL Server 2022 Developer Edition, `rcsiEnabled: true`, `queryStoreEnabled: true`, Flyway đã áp dụng `V1`–`V2`, và kiểm tra đọc/ghi Redis `UP`.

### 3. Nạp dữ liệu mẫu, áp dụng Views LAB 3 & kiểm chứng bất biến
```bash
make seed-small    # Nạp ~100k dòng định danh ổn định + áp dụng Views LAB 3 (dùng `make seed-full` cho bộ ~4,8M dòng benchmark)
make verify-seed   # Kiểm chứng số dòng, is_not_trusted=0, phân phối giờ cao điểm và quyền RBAC của lab_ai_readonly
```

### 4. Kiểm tra k6 Runner & Dừng hạ tầng
```bash
make load-smoke
make down
```

---

## Tính tương thích liên LAB (Cross-LAB Compatibility)
- **LAB 2 (Xếp ca nhân sự đa chi nhánh):** Thiết kế sẵn cấu trúc bảng `Branches`, `Staff`, `StaffSkills`, `StaffEligibleBranches` cùng lịch sử mật độ check-in theo khung giờ.
- **LAB 3 (Trợ lý AI Vận hành an toàn):** Cung cấp sẵn 4 Read-Only Views không chứa PII (`vw_BranchRevenueMonthly`, `vw_CheckInPeakHours`, `vw_SubscriptionStatus`, `vw_SlotUtilization`), mọi view đều lộ `branch_id` cho RBAC và chỉ cấp quyền `SELECT` cho tài khoản tối thiểu `lab_ai_readonly`.

---

## Danh mục Tài liệu
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Kiến trúc hệ thống, chiến lược khóa đồng thời và các quyết định kỹ thuật đã chốt
- [`docs/ERD.md`](docs/ERD.md) — Sơ đồ ERD lõi, ràng buộc CSDL và hợp đồng liên kết LAB 2/3
- [`docs/BENCHMARK.md`](docs/BENCHMARK.md) — Phương pháp thực nghiệm và bảng kết quả benchmark đo thực tế
- [`docs/TRADE_OFFS.md`](docs/TRADE_OFFS.md) — Phân tích các đánh đổi kỹ thuật và ranh giới phạm vi
