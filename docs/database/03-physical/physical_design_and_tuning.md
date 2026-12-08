# Phase 3B (`M1.5`–`M1.6`): Thiết kế Vật lý (PDM), Tối ưu SQL Server & Đối chiếu Ngược

> **Trạng thái:** Chờ chốt Phase 3A (`M1.4`).

## Cấu trúc nội dung sẽ ghi nhận tại Phase 3B
1. **Lựa chọn Kiểu dữ liệu Vật lý T-SQL, Clustered Index, Filtered Unique Index, `version INT` & RCSI**
2. **Chiến lược Đánh Chỉ mục (`Q1`–`Q4`):** Composite Index (`Equality → Range → Sort`), Covering Index (`INCLUDE`), Filtered Index cho tập nóng, Keyset Pagination và đánh giá Table Partitioning *(tách Baseline vs Optimized)*
3. **Thiết kế có chọn lọc các Đối tượng SQL Server & Phân tích Trade-off:**
   - **Read-Only Views & Least-Privilege RBAC** cho LAB 3
   - **Inline Table-Valued Functions (iTVF)** vs Scalar UDF
   - **Stored Procedures cho tác vụ bảo trì batch** (`usp_CleanupExpiredIdempotencyKeys`, `usp_AutoCloseStaleCheckInsBatch`)
   - **Trade-off: Vì sao KHÔNG dùng Trigger / Stored Procedure ôm trọn luồng ghi nóng (`Check-in` / `Booking`)** để bảo toàn đất diễn Concurrency Control ở Backend
4. **Đối chiếu Ngược (Reverse Audit `M1.6`) với `V2__core_schema.sql`, `readonly_views_lab3.sql` & `DatabaseSeeder`**
5. **Cập nhật Đồng bộ về [`../DATABASE_ARCHITECTURE.md`](../DATABASE_ARCHITECTURE.md)**
