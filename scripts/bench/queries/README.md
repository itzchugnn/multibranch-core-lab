# Tập lệnh Truy vấn Benchmark SQL (`Q1`–`Q4`)

Đặt các file truy vấn T-SQL có tham số hóa cho Kịch bản B tại thư mục này ở Giai đoạn 2–3:

- `q1_revenue.sql` — Báo cáo doanh thu đa chi nhánh & số lượng gói bán ra theo khoảng thời gian.
- `q2_peak_hours.sql` — Thống kê mật độ check-in theo khung giờ địa phương của một chi nhánh trong 90 ngày gần nhất.
- `q3_expiring_members.sql` — Danh sách hội viên sắp hết hạn gói hoặc sắp hết lượt theo chi nhánh.
- `q4_deep_pagination_offset.sql` — Phân trang sâu trạng thái Baseline (`OFFSET 500000 FETCH NEXT 50 ROWS ONLY`).
- `q4_deep_pagination_keyset.sql` — Phân trang tối ưu bằng Keyset/Cursor trên cùng bộ lọc và độ sâu trang.
