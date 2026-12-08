# Tổng quan Kiến trúc Hệ thống (LAB 1)

> **Trạng thái:** Đang hoàn thiện chuyên sâu Chặng A (Thiết kế CSDL bài bản theo các giai đoạn Quan niệm → Logic → Vật lý). Phần Backend sẽ được đặc tả & triển khai chi tiết ở Chặng B (`M2`–`M4`).

---

## 1. Phân tách Tài liệu Kiến trúc
- **Đề bài chuỗi 3 LAB:** [`docs/specs/`](specs/) (`LAB1_SPEC.md`, `LAB2_SPEC.md`, `LAB3_SPEC.md`)
- **Kiến trúc Cơ sở dữ liệu (Database):**
  - Tài liệu tổng hợp cuối cùng (cập nhật liên tục): [`docs/database/DATABASE_ARCHITECTURE.md`](database/DATABASE_ARCHITECTURE.md)
  - Hồ sơ thiết kế theo từng giai đoạn:
    - Phase 0 — Yêu cầu & Ràng buộc: [`docs/database/00-requirements/`](database/00-requirements/requirements_and_constraints.md)
    - Phase 1 — Quan niệm (CDM/ERD): [`docs/database/01-conceptual/`](database/01-conceptual/conceptual_erd.md)
    - Phase 2 — Logic & Chuẩn hóa (LDM/3NF/BCNF): [`docs/database/02-logical/`](database/02-logical/logical_normalization.md)
    - Phase 3 — Vật lý, Tải & Tối ưu (PDM): [`docs/database/03-physical/`](database/03-physical/physical_design_and_tuning.md)
- **Kiến trúc Backend (Application & Caching):**
  - Thư mục đặc tả Backend (Chặng B): [`docs/backend/README.md`](backend/README.md)
- **Đánh đổi & Benchmark:**
  - Nhật ký đánh đổi kỹ thuật: [`docs/TRADE_OFFS.md`](TRADE_OFFS.md)
  - Báo cáo Benchmark thực nghiệm: [`docs/BENCHMARK.md`](BENCHMARK.md)

---

## 2. Bản đồ Cấu trúc Dự án (Repository Map)

| Đường dẫn | Vai trò chính |
| :--- | :--- |
| `docs/` | Toàn bộ tài liệu kiến trúc (`ARCHITECTURE.md`), đề bài (`specs/`), hồ sơ thiết kế CSDL (`database/`), đặc tả Backend (`backend/`), đánh đổi (`TRADE_OFFS.md`), báo cáo benchmark (`BENCHMARK.md`) và bằng chứng đo (`artifacts/`). |
| `src/main/java/com/lab/core/` | Mã nguồn Spring Boot phân lớp rõ: `api/`, `service/`, `repository/`, `cache/`, `config/`, `seeder/`. |
| `src/main/resources/db/migration/` | Flyway SQL migrations (`V1`, `V2`...) — tự động quản lý vòng đời schema lõi khi khởi động ứng dụng. |
| `src/test/` | Bộ kiểm thử đơn vị (`*Test.java`) và kiểm thử tích hợp / tranh chấp đồng thời trên Testcontainers (`*IT.java`). |
| `sql/` | Tập lệnh T-SQL quản trị & thực nghiệm ngoài Flyway: `views/` (LAB 3), `optimizations/` (Kịch bản B), `verification/` (kiểm chứng dữ liệu & RBAC). Chi tiết tại [`sql/README.md`](../sql/README.md). |
| `scripts/` | Tự động hóa thực nghiệm: `bench/` (thu thập `STATISTICS IO/TIME`, `.sqlplan`, XML Deadlock Graph, truy vấn `Q1`–`Q4`) và `k6/` (kịch bản load test). |
| `infra/` | Hạ tầng triển khai Docker (`app.Dockerfile`, `mssql-init/`) và stack giám sát tùy chọn (`prometheus.yml`, `grafana/`). |
| `config/` | Quy chuẩn kiểm tra tĩnh chất lượng mã nguồn (`checkstyle/checkstyle.xml`). |

---

## 3. Các Quyết định Kiến trúc Cốt lõi đã Khóa (Locked Decisions)
- **Truy xuất dữ liệu (Data Access):** Dùng thuần Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`) + Flyway SQL (không dùng Spring Data JPA / Hibernate).
- **Cô lập giao dịch & Khóa bi quan:** MS SQL Server 2022 Developer Edition bật `READ_COMMITTED_SNAPSHOT ON` (RCSI) kết hợp tường minh `WITH (UPDLOCK, ROWLOCK)`.
- **Khóa lạc quan:** Cột tường minh `version INT NOT NULL DEFAULT 0` + retry có giới hạn với Exponential Backoff + Jitter.
- **Chuyển đổi chiến lược khóa:** Mặc định từ `APP_LOCK_STRATEGY`; chỉ cho phép ghi đè qua HTTP header `X-Lock-Strategy` (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`) ở profile `test` và `bench`.
- **Tính lũy đẳng (Idempotency):** Phạm vi `(member_id, idempotency_key)` + SHA-256 request payload hash (`422` khi lệch payload, `409` + `Retry-After` khi đang `IN_PROGRESS`).
- **Tách ranh giới DB vs Backend:** Database đảm bảo tuyến phòng thủ toàn vẹn cuối cùng, đường truy xuất vật lý tối ưu, Read-Only Views RBAC và các tác vụ bảo trì batch; Backend điều phối Concurrency Strategy, Lock Ordering, Idempotency Engine, 7 quy tắc nghiệp vụ mềm và Redis Cache-Aside.
- **Tái sử dụng liên LAB:** Đủ schema nhân sự (`Staff`, `StaffSkills`, `StaffEligibleBranches`) cho **LAB 2**; đủ 4 Read-Only Views không PII, lộ `branch_id` cùng tài khoản `lab_ai_readonly` cho **LAB 3**.
