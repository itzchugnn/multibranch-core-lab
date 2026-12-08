# Báo cáo Benchmark & Kết quả Thực nghiệm

> **Kỷ luật liêm chính số liệu:** Mọi con số trong tài liệu này BẮT BUỘC phải lấy nguyên bản từ một lần chạy thực tế trên máy, có ghi nhận thời điểm chạy, quy mô dữ liệu, giới hạn phần cứng/Docker và lưu đầy đủ file kết quả gốc trong thư mục `docs/artifacts/`. Tuyệt đối không điền số ước lượng thay cho số đo thật.

## 1. Thông số Môi trường Thực nghiệm
- **Máy chủ local:** Windows 11 + WSL2 Ubuntu (RAM vật lý 16 GB, giới hạn WSL2 tối đa 10 GB)
- **Giới hạn tài nguyên Container:** SQL Server 2022 CU16 (`4,5 GB` / `3 vCPU`, `MSSQL_MEMORY_LIMIT_MB=4096`), Spring Boot App (`1,5 GB` / `2 vCPU`), Redis 7.4 (`384 MB` / `0,5 vCPU`)
- **Bộ dữ liệu chuẩn hóa:** `SEED_RANDOM_SEED=20260401`, `SEED_PROFILE=FULL` (~4,8 triệu dòng)

## 2. Kịch bản A — Kiểm chứng Tranh chấp đồng thời, Idempotency & Deadlock
*(Sẽ cập nhật sau khi hoàn thành kiểm thử tích hợp ở Giai đoạn 2–3)*

## 3. Kịch bản B — Tối ưu Truy vấn & Chỉ mục (`Q1`–`Q4`)
*(Sẽ cập nhật sau khi chạy `make bench-baseline` so sánh với `make bench-optimized` ở Giai đoạn 3)*

## 4. Kịch bản C — So sánh Pessimistic vs Optimistic & Load Test k6 + Redis
*(Sẽ cập nhật sau khi chạy `make load-read` và `make load-burst` ở Giai đoạn 4)*
