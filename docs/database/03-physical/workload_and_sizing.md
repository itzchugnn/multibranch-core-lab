# Phase 3A (`M1.4`): Phân tích Tải, Bảng Truy xuất Dữ liệu & Ước lượng Dung lượng

> **Trạng thái:** Chờ chốt Phase 2 (`M1.3`).

## Cấu trúc nội dung sẽ ghi nhận tại Phase 3A
1. **Danh mục Truy vấn Chính của Hệ thống** *(OLTP nóng: F1–F3; OLAP nặng: `Q1`–`Q4`; truy vấn liên kết LAB 2 & LAB 3)*
2. **Bảng Truy xuất Dữ liệu (Data Access Matrix — CRUD × Bảng × Tần suất giờ cao điểm)**
3. **Ước lượng Quy mô Dữ liệu & Dung lượng Vật lý (~4,8 triệu dòng):** kích thước 1 dòng (`bytes/row`), mật độ trang 8KB (`rows/page`), tổng dung lượng bảng & chỉ mục
4. **Đánh giá Áp lực Bộ nhớ (Buffer Pool 4 GB RAM SQL Server) & Nhận diện Nút cổ chai**
5. **Phân tích Chi tiết từng Câu Truy vấn Chính (Predicate, SARGability, Join Order, Sort/Spill Risk)**
