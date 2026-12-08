# Kiến trúc & Đặc tả Backend (LAB 1 — Sẽ triển khai ở Chặng B)

> **Trạng thái:** Tạm giữ cấu trúc chờ hoàn tất Chặng A (Thiết kế & Chuẩn hóa CSDL). Toàn bộ tài liệu chi tiết Backend sẽ được triển khai ở Giai đoạn 2–4 (`M2`–`M4`).

## Các tài liệu dự kiến trong thư mục `docs/backend/`
1. **`api_flows_and_contracts.md`** — Đặc tả REST API, DTO, mã lỗi HTTP (`201`, `409 + Retry-After`, `422`) và sơ đồ tuần tự cho 4 luồng nghiệp vụ (`F1`–`F4`).
2. **`concurrency_and_locking.md`** — Thiết kế Strategy Pattern (`NAIVE` | `PESSIMISTIC` | `OPTIMISTIC`), Lock Ordering chống Deadlock `1205`, Exponential Backoff + Jitter và Idempotency Engine (SHA-256).
3. **`caching_and_load_strategy.md`** — Thiết kế Redis Cache-Aside, cơ chế vô hiệu hóa cache sau commit (`TransactionSynchronization`), cấu hình HikariCP, Micrometer/Prometheus và kịch bản k6.
