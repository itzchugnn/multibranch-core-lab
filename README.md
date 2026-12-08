# LAB 1: Hệ thống Backend & MS SQL Server Chịu tải cao cho Chuỗi Đa chi nhánh

Dự án thực nghiệm thiết kế Backend & Cơ sở dữ liệu chuẩn production, mô phỏng **chuỗi trung tâm dịch vụ / phòng tập 15–20 chi nhánh phục vụ 100.000+ hội viên với ~4,5–5,0 triệu bản ghi giao dịch**.

---

## Tech Stack

- **Backend:** Java 21 LTS, Spring Boot 3.4, Spring JDBC (`JdbcClient` + `NamedParameterJdbcTemplate`), HikariCP
- **Cơ sở dữ liệu:** MS SQL Server 2022 Developer Edition (bật RCSI, bật Query Store), Flyway
- **Cache:** Redis 7.4 (Spring Data Redis / Lettuce)
- **Kiểm thử & Benchmark:** JUnit 5, Testcontainers (MSSQL + Redis), `sqlcmd` (`STATISTICS IO/TIME` & `.sqlplan`), Grafana k6
- **Giám sát (Profile tùy chọn):** Spring Actuator, Micrometer, Prometheus, Grafana

---

## Danh mục Tài liệu
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Tổng quan kiến trúc hệ thống & bản đồ cấu trúc dự án
- [`docs/specs/`](docs/specs/) — Đặc tả các bài LAB
- [`docs/database/DATABASE_ARCHITECTURE.md`](docs/database/DATABASE_ARCHITECTURE.md) — Kiến trúc CSDL
- [`docs/backend/README.md`](docs/backend/README.md) — Kiến trúc & đặc tả Backend
- [`docs/BENCHMARK.md`](docs/BENCHMARK.md) — Phương pháp thực nghiệm và bảng kết quả benchmark đo thực tế
- [`docs/TRADE_OFFS.md`](docs/TRADE_OFFS.md) — Phân tích các đánh đổi kỹ thuật và ranh giới phạm vi
- [`sql/README.md`](sql/README.md) — Phân định vai trò các tập lệnh SQL
