# Phase 2 (`M1.3`): Thiết kế Mức Logic (LDM / Relational Model) & Chuẩn hóa 3NF / BCNF

> **Trạng thái:** Chờ chốt Phase 1 (`M1.2`).

## Cấu trúc nội dung sẽ ghi nhận tại Phase 2
1. **Quy tắc chuyển đổi từ CDM sang Lược đồ Quan hệ (RM)** *(tách quan hệ `N-N`, bổ sung thực thể kỹ thuật `IdempotencyKeys`, xác định `PK`, `FK`, `AK`, `CHECK`)*
2. **Tập Phụ thuộc hàm (Functional Dependencies — FDs) trọng yếu trên từng quan hệ**
3. **Kiểm định Dạng chuẩn (`1NF → 2NF → 3NF → BCNF`) & Phân rã bảo toàn thông tin (Lossless-Join)**
4. **Phân tích Phi chuẩn hóa có kiểm soát (Controlled Denormalization):** lý do đánh đổi và cơ chế duy trì nhất quán (ví dụ: `booked_count`, `Bookings.branch_id`, `PaymentTransactions.amount_paid`)
5. **Lược đồ Quan hệ chuẩn hóa hoàn chỉnh trước khi bước sang Thiết kế Vật lý**
