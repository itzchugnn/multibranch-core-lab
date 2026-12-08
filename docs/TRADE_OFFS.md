# Nhật ký Đánh đổi Kỹ thuật (Engineering Trade-Offs)

> Ghi nhận các quyết định đánh đổi kiến trúc cụ thể xuyên suốt LAB 1 phục vụ rà soát thiết kế và bảo vệ kỹ thuật / phỏng vấn.

1. **Spring JDBC (`JdbcClient`) so với Spring Data JPA:** Chọn thuần Spring JDBC để nhìn rõ 1-1 từng câu lệnh T-SQL, lock hint (`UPDLOCK`, `ROWLOCK`), Execution Plan và Keyset Pagination mà không bị các hiệu ứng ngầm từ proxy/cache của Hibernate.
2. **RCSI (`READ_COMMITTED_SNAPSHOT ON`) so với `READ COMMITTED` mặc định của SQL Server:** Bật RCSI để các truy vấn đọc báo cáo (`Q1`–`Q4`) không giữ Shared Lock gây chặn luồng ghi Check-in/Booking, trong khi các giao dịch ghi nóng chủ động xin khóa cập nhật cấp dòng tường minh.
3. **Cột `version INT` tường minh so với `ROWVERSION` của SQL Server:** Chọn `INT` để dễ đọc khi debug, kiểm tra trực quan qua JSON/JDBC trong test và không phải xử lý chuyển đổi mảng byte nhị phân.
4. **Java `SQLServerBulkCopy` so với Python + `bcp`:** Viết bộ sinh dữ liệu trực tiếp bằng Java BulkCopy trong cùng repo để thống nhất một toolchain duy nhất và đẩy trực tiếp ~4,8 triệu dòng có seed cố định vào SQL Server mà không cần sinh file CSV trung gian hàng GB.
5. **Tách Hiện diện tòa nhà (`CheckInLogs`) với Điểm danh lớp (`Bookings.status = 'ATTENDED'`):** Tách hành vi qua cổng chính khỏi điểm danh phòng tập để hội viên dùng combo nhiều gói (ví dụ Gym + Yoga) vẫn chỉ giữ đúng 1 phiên hiện diện tòa nhà đang mở, đồng thời điểm danh lớp mà không trừ lượt lần 2 hay vi phạm Filtered Unique Index.
6. **Tự động đóng phiên mở quá hạn (> 12 giờ hoặc qua ngày địa phương mới):** Tự đóng các phiên khách quên check-out (`checkout_status = 'AUTO_CLOSED'`) với thời lượng có trần ngay ở lần check-in tiếp theo thay vì khóa cứng hội viên vĩnh viễn hoặc làm méo thống kê thời lượng tập trung bình.
7. **Đóng băng `PaymentTransactions.amount_paid` + Lưu UTC kèm `Branches.timezone` & `utc_offset_minutes`:** Lưu cứng số tiền thực trả ngay trên giao dịch (với `subscription_id` là `NULL` khi và chỉ khi `status = 'FAILED'`) giúp báo cáo doanh thu (`Q1`, `vw_BranchRevenueMonthly`) bất biến ngay cả khi giá niêm yết `list_price` thay đổi. Lưu toàn bộ timestamp ở UTC kết hợp lưu IANA `timezone` (cho Java `ZoneId`) và `utc_offset_minutes` (chỉ dùng trong `SELECT`/`GROUP BY`) giúp mọi điều kiện lọc thời gian trong `WHERE` luôn giữ SARGable cho Index Seek ở Kịch bản B.
8. **Nạp đủ 20 dòng `BranchPackages` cho gói `ALL_BRANCHES` & Tái xác thực ràng buộc sau BulkCopy:** Nạp đầy đủ ánh xạ 20 chi nhánh vào `BranchPackages` giúp truy vấn kiểm tra quyền chi nhánh chỉ cần 1 phép `JOIN` đồng nhất (không dùng nhánh `OR`). Chạy `ALTER TABLE ... WITH CHECK CHECK CONSTRAINT ALL` và `UPDATE STATISTICS` ngay sau `SQLServerBulkCopy` đảm bảo `is_not_trusted = 0` và biểu đồ phân phối (histogram) luôn mới cho Query Optimizer.

## Ranh giới Phạm vi (Giả định / Hướng mở rộng ngoài LAB 1)
Để tập trung tối đa vào bài toán chịu tải cao, khóa đồng thời, tối ưu chỉ mục và cache mà không làm phình to nghiệp vụ ngoài trọng tâm, các ca biên sau cố ý được đặt ngoài phạm vi cài đặt của LAB 1:
- **Thời gian ân hạn (Grace Period):** Hoàn lại lượt walk-in nếu hội viên check-out trong vòng 5–10 phút do vào nhầm.
- **Chống gian lận mượn thẻ (Impossible Travel):** Phát hiện một thẻ hội viên check-in tại hai chi nhánh ở xa nhau trong khoảng thời gian không thể di chuyển kịp.
- **Mở rộng vòng đời gói dịch vụ:** Bảo lưu/đóng băng gói (`FROZEN`), nâng cấp/hạ gói, chuyển nhượng gói và tự nối ngày khi gia hạn sớm (Stacking).
- **Hủy lớp hàng loạt từ HLV:** Quy trình HLV hủy lớp đột xuất kéo theo hủy booking và hoàn lượt hàng loạt.
- **Khoảng đệm di chuyển liên chi nhánh:** Ràng buộc thời gian tối thiểu giữa 2 lớp đặt sát giờ ở 2 chi nhánh khác nhau.
