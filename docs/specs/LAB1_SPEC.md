# LAB 1: Hệ thống Backend & Database chịu tải cao cho Chuỗi Trung tâm Dịch vụ Đa chi nhánh

## 1. Bối cảnh & Bài toán nghiệp vụ

Một chuỗi trung tâm dịch vụ/phòng tập đa chi nhánh (**15–20 chi nhánh**, phục vụ **100.000+ hội viên**) vận hành các nghiệp vụ cốt lõi gồm: kiểm soát ra/vào (Check-in/Check-out), quản lý gói dịch vụ trả trước theo lượt hoặc theo thời hạn, đặt lịch khung giờ giới hạn (lớp nhóm, lịch hẹn cá nhân) và thống kê doanh thu/vận hành toàn hệ thống.

Ở các khung giờ cao điểm (17:00–20:00) hoặc thời điểm mở đăng ký lịch hàng tuần, hệ thống chịu lượng truy cập đồng thời lớn và phát sinh 4 vấn đề kỹ thuật nghiêm trọng:

1. **Tranh chấp dữ liệu (Concurrency Anomalies):** Nhiều yêu cầu gửi lên cùng lúc gây đặt trùng khung giờ (Double Booking), trừ âm số lượt còn lại (Lost Update), hoặc ghi nhận check-in trùng lặp khi thiết bị quét gửi lại tín hiệu.
2. **Giao dịch trùng lặp do lỗi mạng:** Client gửi lại request thanh toán/gia hạn gói khi bị timeout làm phát sinh giao dịch kép.
3. **Suy giảm hiệu năng truy vấn trên dữ liệu lớn:** Các bảng nhật ký giao dịch, lịch sử đặt chỗ và check-in nhanh chóng đạt quy mô **2–5 triệu bản ghi**, khiến các truy vấn báo cáo đa chi nhánh và phân trang sâu chạy chậm (vài giây đến hàng chục giây), gây nghẽn tài nguyên DB.
4. **Điểm nghẽn đọc dữ liệu nóng:** Các thông tin ít thay đổi nhưng được truy vấn liên tục (lịch chi nhánh, thông tin gói dịch vụ, trạng thái thẻ hội viên) gây áp lực không cần thiết lên hệ quản trị CSDL.

### Mục tiêu của LAB 1
Thiết kế và xây dựng tầng **Database + Backend API** giải quyết triệt để 4 vấn đề trên, có khả năng chứng minh hiệu quả bằng **kiểm thử tự động** và **số liệu benchmark đo đạc trước/sau tối ưu**.

---

## 2. Phạm vi chức năng (Core Flows)

Không xây dựng giao diện phức tạp hoặc CRUD dàn trải; tập trung tối đa vào **4 luồng nghiệp vụ trọng tâm**:

### Luồng 1: Check-in / Check-out tại chi nhánh (Access Control & Session Deduction)
- Tiếp nhận yêu cầu check-in từ thiết bị kiểm soát hoặc quầy lễ tân (`member_id`, `branch_id`, `device_id`, `timestamp`).
- Kiểm tra tính hợp lệ trong cùng một giao dịch (Transaction):
  - Hội viên tồn tại và đang hoạt động.
  - Gói dịch vụ còn hạn sử dụng, còn số lượt (`remaining_sessions > 0`) nếu là gói theo lượt, và được phép sử dụng tại `branch_id` tương ứng.
  - Hội viên chưa có phiên check-in nào đang mở (chống check-in trùng đồng thời).
- Ghi nhận bản ghi `CheckInLogs` và trừ `1` lượt sử dụng (nếu áp dụng) một cách nguyên tử (Atomic).
- Hỗ trợ ghi nhận thời gian `Check-out` và tính thời lượng phiên sử dụng.

### Luồng 2: Đặt lịch & Hủy lịch khung giờ giới hạn (Slot / Class Booking)
- Mỗi khung giờ (`ScheduleSlots`) tại một chi nhánh có giới hạn sức chứa (`max_capacity`, ví dụ 1 cho lịch 1-1 hoặc 20 cho lớp nhóm).
- Cho phép nhiều hội viên đặt chỗ đồng thời vào cùng một khung giờ mà **tuyệt đối không vượt quá `max_capacity`** và không cho phép 1 hội viên đặt 2 khung giờ trùng nhau.
- Hỗ trợ hủy lịch trước hạn quy định: giải phóng chỗ trống và hoàn lại lượt sử dụng trong một giao dịch nhất quán.

### Luồng 3: Đăng ký / Gia hạn gói dịch vụ có đảm bảo tính lũy đẳng (Idempotent Payment/Subscription)
- Cho phép tạo giao dịch mua mới hoặc gia hạn gói dịch vụ gắn với `Idempotency-Key` trong HTTP Header.
- Nếu cùng một `Idempotency-Key` được gửi lại nhiều lần (kể cả đồng thời), hệ thống chỉ xử lý tạo gói và ghi nhận doanh thu **đúng 1 lần**, các request trùng trả về cùng kết quả đã lưu.

### Luồng 4: Truy vấn báo cáo vận hành đa chi nhánh (Analytical & Heavy Read Queries)
Xây dựng nhóm API phục vụ quản trị trên tập dữ liệu hàng triệu bản ghi:
- **Q1 — Báo cáo doanh thu:** Tổng doanh thu, số lượng gói bán ra theo từng chi nhánh và nhóm dịch vụ trong khoảng thời gian tùy chọn.
- **Q2 — Mật độ giờ cao điểm:** Thống kê số lượt check-in theo từng khung giờ trong ngày của một chi nhánh trong 90 ngày gần nhất.
- **Q3 — Cảnh báo hội viên sắp hết hạn / sắp hết lượt:** Lọc danh sách hội viên cần chăm sóc theo chi nhánh và ngưỡng còn lại.
- **Q4 — Tra cứu lịch sử phân trang sâu:** Lấy lịch sử check-in / giao dịch có lọc theo chi nhánh, thời gian, trạng thái ở các trang sâu (ví dụ offset từ 500.000 trở lên).

---

## 3. Thiết kế Cơ sở dữ liệu & Quy mô dữ liệu giả lập

### 3.1. Các thực thể chính (Core Schema)
Tối thiểu bao gồm các bảng sau (có đầy đủ khóa chính, khóa ngoại, `CHECK` constraint và `UNIQUE` constraint):

| Nhóm | Bảng đề xuất | Vai trò | Quy mô dữ liệu giả lập |
| :--- | :--- | :--- | :--- |
| Danh mục | `Branches`, `ServicePackages`, `BranchPackages`, `AccessDevices` | Thông tin chi nhánh, gói dịch vụ, phạm vi áp dụng, thiết bị | 20 chi nhánh, 50 gói, 200 thiết bị |
| Đối tượng | `Members`, `Staff` *(dự phòng mở rộng cho LAB 2)* | Hồ sơ hội viên và nhân sự/huấn luyện viên | 100.000 hội viên, 500 nhân sự |
| Nghiệp vụ | `MemberSubscriptions` | Trạng thái gói đang sở hữu, ngày hết hạn, `remaining_sessions`, `row_version` | 300.000 bản ghi |
| Lịch trình | `ScheduleSlots`, `Bookings` | Khung giờ có giới hạn chỗ và chi tiết đặt lịch | 200.000 slots, **1.500.000 bookings** |
| Nhật ký | `CheckInLogs`, `PaymentTransactions` | Lịch sử ra/vào và giao dịch tài chính | **2.500.000 check-ins**, **500.000 giao dịch** |
| Kỹ thuật | `IdempotencyKeys` | Lưu khóa chống xử lý trùng giao dịch | Sinh động theo tải kiểm thử |

> **Tổng quy mô mục tiêu:** ~4.500.000 – 5.000.000 bản ghi (đủ lớn để vượt khỏi bộ nhớ đệm ngẫu nhiên và thể hiện rõ chênh lệch khi tối ưu Index/Partition).

### 3.2. Yêu cầu ràng buộc toàn vẹn mức CSDL
- Không phó mặc toàn bộ logic toàn vẹn cho code tầng ứng dụng.
- Sử dụng `CHECK (remaining_sessions >= 0)`, `CHECK (booked_count <= max_capacity)`, và `Filtered Unique Index` (ví dụ: mỗi `member_id` chỉ được phép có tối đa 1 bản ghi `CheckInLogs` có `checkout_time IS NULL`).

---

## 4. Yêu cầu phi chức năng & Các kịch bản thực nghiệm bắt buộc

Đây là phần trọng tâm tạo giá trị cho hồ sơ kỹ thuật. Mỗi kịch bản phải có **trạng thái lỗi/chậm ban đầu (Baseline)** và **trạng thái sau khi xử lý (Optimized)** kèm số liệu đo đạc.

### Kịch bản A: Xử lý tranh chấp đồng thời (Concurrency Control Lab)
Thiết lập bộ kiểm thử tích hợp bắn request đồng thời cho 4 tình huống:

1. **Last-Slot Booking Race:** 100 request đồng thời đặt vào 1 `ScheduleSlot` chỉ còn 1 chỗ trống.
   - *Kỳ vọng:* Đúng **1** request thành công (`201`), **99** request thất bại hợp lệ (`409 Conflict`), `booked_count == max_capacity`.
2. **Session Deduction Lost Update:** 30 request check-in đồng thời cho cùng 1 hội viên chỉ còn `remaining_sessions = 1`.
   - *Kỳ vọng:* Đúng **1** lượt check-in được tạo, `remaining_sessions == 0`, không bao giờ âm.
3. **Concurrent Idempotent Retry:** 20 request mua gói mang cùng 1 `Idempotency-Key` gửi đồng thời.
   - *Kỳ vọng:* Chỉ tạo **1** bản ghi trong `PaymentTransactions` và `MemberSubscriptions`.
4. **Deadlock Simulation & Mitigation:** Cố tình tạo kịch bản 2 giao dịch khóa chéo tài nguyên để ghi nhận lỗi Deadlock, sau đó khắc phục bằng chuẩn hóa thứ tự khóa (Lock Ordering) kết hợp cơ chế Retry với Exponential Backoff.

> **Yêu cầu so sánh:** Cài đặt và đối chiếu ít nhất 2 chiến lược khóa cho Luồng 2: **Pessimistic Locking** (`UPDLOCK`/`ROWLOCK` trong SQL Server hoặc `SELECT ... FOR UPDATE` trong PostgreSQL) so với **Optimistic Concurrency Control** (dùng cột `version`/`rowversion` + retry).

### Kịch bản B: Tối ưu truy vấn & Thiết kế chỉ mục (Query Optimization Lab)
Thực hiện trên 4 truy vấn báo cáo (`Q1`–`Q4`) với tập dữ liệu ~4,5 triệu dòng:
- **Bước 1 (Baseline):** Chạy truy vấn khi mới chỉ có Primary Key; thu thập **Execution Plan**, **Logical Reads** (hoặc Buffers/Shared Hit), **CPU Time** và **Elapsed Time**.
- **Bước 2 (Optimization):** Áp dụng có chọn lọc các kỹ thuật:
  - Composite Index (đúng thứ tự cột theo nguyên tắc Equality -> Range -> Sort).
  - Covering Index (`INCLUDE`) để loại bỏ Key Lookup.
  - Filtered Index cho tập dữ liệu nóng (ví dụ gói đang hoạt động hoặc phiên chưa check-out).
  - Keyset (Cursor) Pagination thay thế `OFFSET-FETCH` cho truy vấn `Q4`.
  - *(Tùy chọn nâng cao)* Table Partitioning theo tháng trên bảng `CheckInLogs` và so sánh hiệu quả Partition Elimination.
- **Mục tiêu định lượng:** Giảm thời gian thực thi truy vấn báo cáo nặng từ mức **> 1.500ms xuống < 150ms** và giảm ít nhất **80% Logical Reads**.

### Kịch bản C: Caching & Kiểm thử chịu tải (Caching & Load Testing Lab)
- Áp dụng **Redis** cho các tác vụ đọc nóng (ví dụ: danh sách lịch trống theo chi nhánh/ngày theo chiến lược Cache-Aside kèm cơ chế vô hiệu hóa cache khi có người đặt/hủy lịch).
- Dùng **k6** thiết kế 2 kịch bản tải:
  - *Read-Heavy Workload (80% đọc / 20% ghi):* Đánh giá hiệu quả của Index + Redis.
  - *Burst Booking Workload:* Giả lập 200–500 Virtual Users (VUs) đổ vào đặt lịch cùng lúc trong 60 giây.
- Thu thập các chỉ số: **Throughput (RPS)**, **Latency (p50, p95, p99)**, **Error Rate (5xx)** và mức tiêu thụ CPU/RAM của DB container.

---

## 5. Công nghệ & Kiến trúc đề xuất

| Thành phần | Công nghệ gợi ý | Ghi chú |
| :--- | :--- | :--- |
| **Database** | **MS SQL Server** | Ưu tiên HQTCSDL bạn nắm vững nhất để đọc sâu Execution Plan & Locking |
| **Backend API** | **Java (Spring Boot)** | Dùng ORM gọn nhẹ hoặc viết Raw SQL/Stored Procedure cho luồng nóng để kiểm soát truy vấn sát nhất |
| **Cache** | **Redis** | Cache-Aside cho dữ liệu đọc nóng; tùy chọn Distributed Lock để so sánh với DB Lock |
| **Load Testing** | **k6** (JavaScript) | Dễ viết kịch bản, xuất số liệu p95/p99 rõ ràng |
| **Container & CI** | **Docker Compose** | Chạy toàn bộ hạ tầng bằng 1 lệnh; tự động chạy test khi push code |
| **Monitoring (Bonus)** | Prometheus + Grafana hoặc DB DMV/pg_stat_statements | Quan sát trực quan lock wait và query latency khi chạy load test |

---

## 6. Tính liên kết với LAB 2 & LAB 3

Để tái sử dụng dữ liệu mà không cần thiết kế lại từ đầu:
- **Kết nối sang LAB 2 (Workforce Scheduling):** Giữ sẵn bảng `Branches` và `Staff` (có vai trò, kỹ năng, giới hạn giờ làm) cùng dữ liệu lịch sử mật độ check-in theo khung giờ từ `CheckInLogs` để làm đầu vào nhu cầu nhân sự cho thuật toán xếp ca.
- **Kết nối sang LAB 3 (AI Ops Assistant):** Chuẩn bị sẵn một bộ SQL Views chỉ đọc (`vw_BranchRevenueMonthly`, `vw_CheckInPeakHours`, `vw_SubscriptionStatus`) và tài khoản DB `READ-ONLY` để làm lớp dữ liệu an toàn cho hệ thống Text-to-SQL sau này.

---

## 7. Danh mục sản phẩm bàn giao (Deliverables & Definition of Done)

Dự án được coi là hoàn thành khi repository GitHub đáp ứng đầy đủ các tiêu chí sau:

- [ ] **Sơ đồ thiết kế (`docs/`):** File sơ đồ ERD hoàn chỉnh, sơ đồ kiến trúc hệ thống và tài liệu giải thích các quyết định đánh đổi kỹ thuật (Trade-offs).
- [ ] **Khởi chạy 1 lệnh:** File `docker-compose.yml` dựng trọn bộ Database, Redis và Backend API sạch sẽ.
- [ ] **Bộ sinh dữ liệu (`scripts/seed`):** Script sinh ổn định 3–5 triệu dòng dữ liệu có phân phối sát thực tế (có giờ cao điểm, có chi nhánh đông/vắng) kèm hướng dẫn chạy.
- [ ] **Kiểm thử tự động:** Integration Tests chứng minh 0 lỗi cho toàn bộ Kịch bản A (Concurrency & Idempotency), chạy xanh trên GitHub Actions.
- [ ] **Báo cáo Benchmark (`docs/BENCHMARK.md`):**
  - Ảnh/bảng so sánh Execution Plan & Logical Reads trước/sau tối ưu cho `Q1`–`Q4`.
  - Bảng so sánh Pessimistic Lock vs. Optimistic Lock dưới tải cao (RPS, Latency, Retry rate).
  - Kết quả load test từ k6 (p50, p95, p99, RPS) trước và sau tối ưu DB + Redis.
- [ ] **`README.md` tiếng Anh chuẩn chỉnh:** Trình bày ngắn gọn bài toán, kiến trúc, bảng kết quả nổi bật nhất ngay đầu trang và hướng dẫn tái lập toàn bộ thực nghiệm.

---

## 8. Lộ trình triển khai gợi ý (6–8 tuần)

| Giai đoạn | Thời gian | Đầu việc trọng tâm | Cột mốc hoàn thành |
| :--- | :--- | :--- | :--- |
| **GĐ 1: Thiết kế & Hạ tầng** | Tuần 1–2 | Chốt ERD, viết SQL migration/constraints, dựng Docker Compose, viết script seed 3–5 triệu dòng | DB chạy ổn định với đủ dữ liệu giả lập |
| **GĐ 2: Core API & Baseline** | Tuần 3–4 | Cài đặt 4 luồng nghiệp vụ ở mức cơ bản (chưa khóa chặt, chưa tối ưu index), viết test tái hiện lỗi Race Condition | Tái hiện thành công các lỗi tranh chấp và đo được số liệu Baseline |
| **GĐ 3: Concurrency & Optimization** | Tuần 5–6 | Xử lý Locking, Idempotency, Deadlock; thiết kế Index/Keyset Pagination/Partitioning; tích hợp Redis | Pass 100% concurrency tests; truy vấn nặng đạt mục tiêu < 150ms |
| **GĐ 4: Load Test & Đóng gói** | Tuần 7–8 | Chạy kịch bản k6, tổng hợp biểu đồ/số liệu benchmark, thiết lập CI, hoàn thiện `README.md` & `BENCHMARK.md` | Repository sẵn sàng đưa vào CV nộp thực tập |