# Phase 0 (`M1.1`): Xác định Bài toán, Thu thập Nghiệp vụ & Ma trận Ràng buộc

> **Trạng thái:** **Đã chốt (Frozen)** — Làm cơ sở đầu vào trực tiếp cho Phase 1 (`M1.2`: Thiết kế Quan niệm — CDM) và đối chiếu ngược ở Phase 3B (`M1.6`).

---

## 1. Bối cảnh Hệ thống, Quy mô & Liên kết 3 LAB

### 1.1. Bối cảnh nghiệp vụ & Đặc trưng tải (Workload)
- **Miền bài toán:** Hệ thống lõi vận hành chuỗi trung tâm dịch vụ / phòng tập đa chi nhánh (**Gym – Yoga – Pilates – PT**).
- **Quy mô mục tiêu:** **15–20 chi nhánh** chia 3 phân hạng lưu lượng (`FLAGSHIP`, `STANDARD`, `COMPACT`), phục vụ **100.000+ hội viên**, **~500 nhân sự**, tích lũy **~4,8 triệu bản ghi** (12 tháng lịch sử + 30 ngày lịch tương lai).
- **Đặc trưng tải lai OLTP + OLAP:**
  - **Lệch giờ & ngày:** Cao điểm tối địa phương **17:00–20:00** (~45% lượt check-in), sáng sớm **06:00–09:00** (~20%); lưu lượng cuối tuần cao hơn ngày thường (~1,35×).
  - **Bùng nổ đồng thời (Burst Write):** 200–500 yêu cầu đồng thời đổ vào cùng một khung giờ lớp học khi mở đăng ký, hoặc thiết bị quét cửa gửi trùng tín hiệu khi mạng chập chờn.

### 1.2. Tầm nhìn liên kết chuỗi 3 LAB
| Bài LAB | Vai trò | Yêu cầu kế thừa từ thiết kế CSDL LAB 1 |
| :--- | :--- | :--- |
| **LAB 1** *(Trọng tâm)* | Backend chịu tải cao & Tối ưu MS SQL Server | Bảo toàn tuyệt đối bất biến đồng thời (F1–F3), tối ưu truy vấn nặng `Q1`–`Q4` (>1.500ms → <150ms, giảm ≥80% Logical Reads), kết hợp Redis Cache-Aside. |
| **LAB 2** *(Xếp ca nhân sự)* | Tối ưu lập lịch nhân sự đa chi nhánh | Tái sử dụng thực thể Chi nhánh, Nhân sự (`home_branch_id`, `hourly_rate`, `overtime_multiplier`, `std_weekly_hours`, `max_weekly_hours`), Kỹ năng, Chi nhánh điều chuyển và mật độ check-in lịch sử theo khung giờ (3 ca khớp giờ mở cửa `06:00–22:00`: Sáng `06–12`, Chiều `12–18`, Tối `18–22`). |
| **LAB 3** *(Trợ lý AI Vận hành)* | Text-to-SQL + RAG có Guardrails | Chỉ được truy vấn qua **4 Read-Only Views** lộ `branch_id` (để AST bơm `WHERE branch_id IN (...)` theo RBAC) bằng tài khoản tối thiểu quyền `lab_ai_readonly`; tuyệt đối ẩn toàn bộ PII và mã tham chiếu thanh toán thô. |

---

## 2. Đặc tả 4 Luồng Nghiệp vụ Trọng tâm (`F1`–`F4`) & 7 Quy tắc mềm

### Luồng F1 — Kiểm soát ra/vào 2 lớp & Điểm danh lớp (Check-in / Check-out)
- **Mô hình kiểm soát vật lý 2 lớp (`MAIN_GATE` + `Room` / `ROOM_SCANNER`):**
  - **Lớp 1 — Cổng chính (`MAIN_GATE` / `RECEPTION_POS`):** Chỉ kiểm soát **Hiện diện tòa nhà (`CheckInLogs`)**. Khi hội viên quẹt thẻ/QR tại cổng chính, hệ thống xác thực hội viên `ACTIVE` có ít nhất 1 thẻ gói hợp lệ tại chi nhánh (hoặc lịch đặt `CONFIRMED` trong ngày) để mở cửa vào tòa nhà; **`MAIN_GATE` tuyệt đối không trừ lượt tập**.
  - **Lớp 2 — Cửa phòng dịch vụ (`Room` + `ROOM_SCANNER`):** Mỗi chi nhánh có nhiều phòng (`Room`); một danh mục dịch vụ (`GYM` | `YOGA` | `PILATES` | `PT`) có thể có nhiều phòng cung cấp; mỗi phòng có sức chứa vật lý riêng và lắp thiết bị `ROOM_SCANNER` mang `zone_category` tương ứng.
    - *Phòng lớp có đặt lịch (`YOGA` | `PILATES` | `PT`):* Hội viên phải đang hiện diện trong tòa nhà và có `Booking` `CONFIRMED` đúng phòng trong cửa sổ `[start_time - 30 phút, start_time + 15 phút]` → quẹt `ROOM_SCANNER` chuyển trạng thái `ATTENDED` (ghi nhận `attended_at`), **không trừ lượt lần 2** (vì đã trừ lúc đặt ở F2).
    - *Phòng tập tự do (`GYM`):* Hội viên đang hiện diện trong tòa nhà quẹt `ROOM_SCANNER` của phòng Gym → hệ thống lọc thẻ gói khớp `GYM` hoặc `ALL_ACCESS` theo thứ tự ưu tiên bên dưới. Nếu là gói `TIME_BASED` thì mở cửa không trừ lượt; nếu là gói `SESSION_BASED` (vé lẻ theo buổi) thì **trừ nguyên tử 1 lượt ngay tại cửa phòng** (phục vụ Kịch bản A.2 Lost Update).
- **Thứ tự tự động chọn thẻ gói (khi API không truyền `subscription_id`):**
  1. Hợp lệ tại chi nhánh quét (`BranchPackages`) + trạng thái `ACTIVE` + còn hạn theo ngày địa phương + còn lượt (nếu theo lượt) + khớp `service_category` (hoặc `ALL_ACCESS`).
  2. Ưu tiên gói **theo thời hạn (`TIME_BASED`)** trước gói **theo lượt (`SESSION_BASED`)** để không trừ mất lượt khách không cần thiết.
  3. Tie-breaker: ưu tiên thẻ sắp hết hạn sớm nhất (`end_date ASC`).
- **Chống kẹt thẻ khi quên Check-out (Stale Open Session Auto-Close):**
  - Mỗi hội viên chỉ được phép có tối đa 1 phiên hiện diện đang mở tại cổng chính tại một thời điểm.
  - Nếu lúc check-in phát hiện phiên đang mở đã cũ **> 12 giờ** hoặc thuộc ngày địa phương trước đó của chi nhánh: tự động đóng phiên cũ (`checkout_status = 'AUTO_CLOSED'`, `checkout_time = MIN(checkin_time + 2 giờ, 22:00 cùng ngày địa phương)`), rồi mở phiên mới.
  - Chỉ trả lỗi xung đột (`409 Conflict`) nếu phiên đang mở còn mới (chống thiết bị quét đúp).

### Luồng F2 — Đặt lịch & Hủy lịch khung giờ giới hạn (Slot Booking)
- **Tổ chức theo phòng (`Room`) & Song song cả 2 loại tính phí:**
  - Mỗi `ScheduleSlot` được tổ chức tại một `Room` cụ thể thuộc chi nhánh (cho phép tổ chức song song nhiều lớp cùng danh mục ở các phòng khác nhau, đảm bảo `slot.max_capacity <= room.max_capacity`).
  - Hệ thống giữ lại song song cả `TIME_BASED` (chủ yếu cho Gym / All-Access) và `SESSION_BASED` (cho PT / Pilates / Yoga & vé lẻ theo buổi) để bảo toàn các kịch bản Concurrency (`A.2`, `A.4`), chính sách hoàn lượt và `Q3`.
- **Quy tắc khi đặt lịch:**
  - Tổng số lượt đang giữ chỗ (`CONFIRMED` + `ATTENDED` + `NO_SHOW` đối với dữ liệu lịch sử) không vượt quá `max_capacity`.
  - Trừ ngay **1 lượt** từ thẻ gói tại thời điểm đặt (nếu là gói theo lượt).
  - Bắt buộc kiểm tra **ngày hết hạn thẻ ≥ ngày diễn ra khung giờ** (`subscription.end_date >= slot.start_time` quy đổi theo ngày địa phương chi nhánh), không chỉ kiểm tra `end_date >= NOW()`.
  - Một hội viên không được đặt 2 khung giờ khác nhau có khoảng thời gian giao nhau (chống trùng lịch cá nhân).
- **Quy tắc khi hủy lịch & Đặt lại:**
  - Cho phép hội viên hủy xong vẫn đặt lại được chính khung giờ đó nếu còn chỗ.
  - Hủy đúng hạn (**≥ 2 giờ** trước `start_time`): giải phóng 1 chỗ (`booked_count - 1`) và hoàn lại 1 lượt trong cùng giao dịch (`refunded = true`).
  - Hủy muộn (**< 2 giờ** trước `start_time`): **vẫn cho phép hủy** và giải phóng 1 chỗ cho người khác đặt, nhưng **không hoàn lượt** (`refunded = false`).
- **Vòng đời `NO_SHOW`:** Lượt đặt `CONFIRMED` không đến điểm danh sau khi qua cửa sổ lớp sẽ chuyển sang `NO_SHOW` (có thể xử lý theo batch cuối ngày) và **không hoàn lượt**.

### Luồng F3 — Mua mới & Gia hạn gói dịch vụ lũy đẳng (Idempotent Payment)
- **Cơ chế lũy đẳng (Idempotency):**
  - Phạm vi theo `(Hội viên, Idempotency-Key)`, lưu kèm SHA-256 hash của request payload với thời hạn lưu giữ mặc định **24 giờ**.
  - Trùng key + giống payload + đã hoàn tất → trả lại nguyên vẹn kết quả đã lưu (không tạo gói/giao dịch mới).
  - Trùng key + đang xử lý (`IN_PROGRESS`) → trả `409 Conflict` kèm header `Retry-After`.
  - Trùng key + **khác payload** → từ chối `422 Unprocessable Entity`.
- **Tạo thẻ độc lập khi Gia hạn (Q1 = A):** Cả giao dịch `NEW_PURCHASE` (mua mới) lẫn `RENEWAL` (gia hạn) thành công đều tạo **1 thẻ gói mới độc lập** cho chu kỳ mới (giữ sạch lịch sử, trạng thái và báo cáo theo từng kỳ; không cộng dồn vào thẻ cũ).
- **Toàn vẹn tài chính:** Đóng băng `amount_paid` ngay tại thời điểm giao dịch; giao dịch thất bại (`FAILED`) **tuyệt đối không** tạo hoặc liên kết tới thẻ gói (`subscription_id IS NULL`).

### Luồng F4 — Nhóm Truy vấn Báo cáo & Tra cứu Vận hành (`Q1`–`Q4`)
- **`Q1` — Báo cáo doanh thu đa chi nhánh:** Tổng hợp doanh thu thực nhận (`amount_paid` đóng băng, chỉ tính giao dịch `SUCCESS`) và số gói bán ra theo chi nhánh, danh mục dịch vụ trong khoảng thời gian tùy chọn.
- **`Q2` — Mật độ check-in giờ cao điểm:** Thống kê số lượt check-in theo từng khung giờ địa phương của một chi nhánh trong **90 ngày gần nhất** (điều kiện `WHERE` giữ trên cột UTC gốc để SARGable; quy đổi giờ địa phương thực hiện ở `SELECT`/`GROUP BY`).
- **`Q3` — Cảnh báo hội viên sắp hết hạn / sắp hết lượt:** Lọc hội viên có thẻ `ACTIVE` tại chi nhánh thỏa mãn mặc định **còn ≤ 14 ngày** đến `end_date` **HOẶC** **còn 1–3 lượt** (cho phép API truyền ngưỡng tùy chọn).
- **`Q4` — Tra cứu lịch sử phân trang sâu:** Gồm 2 nhánh thực nghiệm bổ trợ nhau:
  - **`Q4a` (Nhánh chính — Kịch bản B):** Tra cứu lịch sử `CheckInLogs` (~2,5 triệu dòng) lọc theo chi nhánh, khoảng thời gian, trạng thái ở độ sâu `OFFSET ≥ 500.000` — đối chiếu `OFFSET-FETCH` (Baseline) với Keyset/Cursor Pagination (Optimized).
  - **`Q4b` (Nhánh phụ — Giao dịch tài chính):** Tra cứu lịch sử `PaymentTransactions` (~500.000 dòng) lọc theo chi nhánh, khoảng thời gian, trạng thái thanh toán ở độ sâu trang lớn (`OFFSET ≥ 100.000`) — đối chiếu `OFFSET-FETCH` với Keyset Pagination.

---

## 3. Hằng số Nghiệp vụ & Ma trận Ràng buộc 3 Lớp

### 3.1. Bảng Hằng số Nghiệp vụ đã khóa
| Hằng số / Quy ước | Giá trị khóa | Ghi chú áp dụng |
| :--- | :--- | :--- |
| Giờ mở cửa chuẩn chi nhánh | `06:00 – 22:00` (giờ địa phương) | Khớp 3 ca LAB 2 (`06–12`, `12–18`, `18–22`) và trần auto-close |
| Múi giờ DB & Chi nhánh | Lưu UTC; mặc định `Asia/Ho_Chi_Minh` (`+420` phút) | Lưu IANA timezone + offset phút; `WHERE` dùng cột UTC gốc |
| Cửa sổ điểm danh lớp | `[start_time - 30 phút, start_time + 15 phút]` | Khớp tự động qua `ROOM_SCANNER` của phòng học |
| Ngưỡng hoàn lượt khi hủy lịch | `>= 2 giờ` trước `start_time` | `< 2 giờ` vẫn nhả chỗ nhưng `refunded = false` |
| Ngưỡng phiên mở quá hạn | `> 12 giờ` hoặc qua ngày địa phương mới | Tự đóng `AUTO_CLOSED` với `MIN(checkin_time + 2h, 22:00)` |
| Thời hạn `Idempotency-Key` | `24 giờ` | Dọn dẹp định kỳ qua batch maintenance |
| Ngưỡng cảnh báo mặc định `Q3` | Còn `≤ 14 ngày` hoặc `1–3 lượt` | Áp dụng cho thẻ `ACTIVE` |
| Trường nhạy cảm / PII cấm lộ (LAB 3) | `full_name`, `phone`, `email`, `national_id`, `gateway_ref` | Loại bỏ hoàn toàn khỏi 4 Read-Only Views *(có thể bổ sung thêm theo RBAC LAB 3 sau này)* |

### 3.2. Ma trận Ràng buộc trên CSDL (3 Lớp chuẩn học thuật)
| Lớp ràng buộc | Quy tắc cụ thể | Cơ chế thực thi chủ đạo |
| :--- | :--- | :--- |
| **Lớp 1 — Miền giá trị (Domain)** | • Tập giá trị chuẩn (Enum/Check): hạng chi nhánh, danh mục dịch vụ, loại & khu vực thiết bị, vai trò nhân sự, các trạng thái hội viên/thẻ/khung giờ/đặt chỗ/check-in/thanh toán/idempotency.<br>• Miền số học: `remaining_sessions >= 0`, `max_capacity > 0`, `hourly_rate > 0`, `overtime_multiplier ∈ [1.00, 3.00]`, `amount_paid >= 0`, `proficiency_level ∈ [1..5]`, `utc_offset_minutes ∈ [-720..840]`. | CSDL (`CHECK`, `DEFAULT`, kiểu dữ liệu thu gọn) |
| **Lớp 2 — Cấu trúc, Liên thuộc tính & Lịch sử (Structural)** | • Thứ tự thời gian: `end_date >= start_date`, `end_time > start_time`, `checkout_time >= checkin_time`.<br>• Phân cấp vật lý & sức chứa: mỗi `Room` thuộc đúng 1 `Branch`; `slot.max_capacity <= room.max_capacity`; `0 <= booked_count <= max_capacity`; gói `TIME_BASED` có số lượt `NULL`; gói `SESSION_BASED` có `0 <= remaining_sessions <= initial_sessions`.<br>• Đồng bộ trạng thái: `ATTENDED ⇔ attended_at IS NOT NULL`; `CANCELED ⇔ canceled_at IS NOT NULL`; `refunded = 1 ⇒ status = 'CANCELED'`; `OPEN ⇔ checkout_time IS NULL AND duration_minutes IS NULL`; `BOOKING ⇔ booking_id IS NOT NULL`; `FAILED payment ⇔ subscription_id IS NULL`.<br>• **Không xóa cứng (`DELETE`):** Danh mục, phòng, hội viên, nhân sự đã phát sinh giao dịch chỉ vô hiệu hóa mềm (`is_active = 0` / `INACTIVE` / `CANCELED`) và bảo toàn tham chiếu qua `FK` không `ON DELETE CASCADE`. | CSDL (`PK`, `FK`, `CHECK`) + Quy ước Repository |
| **Lớp 3 — Bất biến Nghiệp vụ & Đồng thời (Concurrency & Security)** | • Tối đa **1 phiên hiện diện đang mở** per `member_id` (`WHERE checkout_time IS NULL`).<br>• **Tách biệt 2 lớp cổng:** `MAIN_GATE` không bao giờ trừ lượt; việc trừ lượt nguyên tử chỉ diễn ra khi Đặt lịch (`F2`) hoặc vào cửa phòng tập tự do (`F1` Lớp 2 với gói `SESSION_BASED`).<br>• Tối đa **1 lượt đặt đang hiệu lực/đã tham gia** per `(member_id, slot_id)` (`WHERE status IN ('CONFIRMED', 'ATTENDED')`) — hủy xong vẫn đặt lại được.<br>• **Không trùng giờ khác slot:** 1 hội viên không thể đặt 2 khung giờ giao thời gian nhau.<br>• Duy nhất khóa lũy đẳng `(member_id, idempotency_key)`.<br>• Cô lập hoàn toàn PII và bảng gốc khỏi tài khoản AI `lab_ai_readonly`. | Kết hợp **CSDL** (`UNIQUE`, Filtered Unique Index, Locking hints, `sp_getapplock`, Read-Only Views) + **Backend** (Transaction, Lock Ordering, Strategy Retry) |

---

## 4. Ranh giới Phạm vi & Giả định Loại trừ có chủ đích (Out-of-Scope Assumptions)
Để tập trung sâu vào xử lý đồng thời, thiết kế chỉ mục và caching mà không làm loãng kiến trúc lõi, **7 tình huống biên sau được cố ý loại trừ khỏi phạm vi cài đặt LAB 1**:
1. **Thời gian ân hạn (Grace Period):** Hoàn lại 1 lượt walk-in nếu hội viên check-out trong vòng 5–10 phút do vào nhầm.
2. **Phát hiện mượn thẻ (Impossible Travel):** Phát hiện thẻ check-in tại 2 chi nhánh xa nhau trong khoảng thời gian không thể di chuyển kịp.
3. **Mở rộng vòng đời thẻ gói:** Bảo lưu/đóng băng gói (`FROZEN`), nâng/hạ hạng gói, chuyển nhượng thẻ, và tự động cộng nối ngày khi gia hạn sớm (Stacking).
4. **Hủy lớp hàng loạt từ HLV:** Quy trình HLV hủy lớp đột xuất kéo theo hủy booking và hoàn lượt hàng loạt.
5. **Khoảng đệm di chuyển liên chi nhánh:** Kiểm tra thời gian di chuyển giữa 2 lớp sát giờ tại 2 chi nhánh khác nhau.
6. **Combo ngược *Yoga → Gym*:** Hội viên giữ cả gói Gym + Yoga vào cổng chính trước để học lớp Yoga, sau đó ở lại khu Gym tập tự do *(ghi nhận làm hướng mở rộng ngoài phạm vi kiểm soát cổng của LAB 1)*.
7. **Chống gian lận Passback (quẹt ra ảo / ném thẻ cho người thứ 2):** Được giải quyết ở tầng **vận hành & phần cứng** thông qua nhân viên lễ tân quan sát trực tiếp tại khu vực cổng (gắn vai trò `RECEPTIONIST` trong LAB 2) kết hợp cảm biến cánh xoay cổng chỉ phát tín hiệu `CHECK_OUT` khi xác nhận có người thật sự bước ra ngoài; không cài đặt logic chống passback phức tạp trong CSDL LAB 1.

---

## 5. Nhật ký Quyết định Chốt Phase 0 (`Q1`–`Q10`)

| Mã | Nội dung câu hỏi chốt | Quyết định đã duyệt | Ảnh hưởng tới Phase 1–3 |
| :---: | :--- | :--- | :--- |
| **`Q1`** | Gia hạn gói (`F3`) tạo thẻ mới hay cộng dồn? | **(A) Tạo 1 thẻ gói mới độc lập** | Bản số `Thẻ gói (0..1) — (N) Giao dịch`; mỗi giao dịch `SUCCESS`/`REFUNDED` tạo/gắn 1 thẻ riêng sạch sẽ. |
| **`Q2`** | Ca biên Combo ngược *Yoga → Gym*? | **(A) Ngoài phạm vi LAB 1 (Assumptions)** | Giữ mô hình Check-in tập trung không mở rộng ca biên phức tạp. |
| **`Q3`** | Chính sách không xóa cứng (`DELETE`)? | **Đồng ý** | Mọi FK không `ON DELETE CASCADE`; chỉ soft-deactivate để bảo toàn báo cáo 12 tháng. |
| **`Q4`** | Vòng đời trạng thái `NO_SHOW`? | **(A) Chuyển `NO_SHOW`, không hoàn lượt** | Giữ trạng thái `NO_SHOW` ở `Bookings`, tính vào `booked_count` lịch sử, hỗ trợ batch cuối ngày. |
| **`Q5`** | Hằng số giờ mở cửa, `AUTO_CLOSED` & TTL? | **Chốt (`06:00–22:00`, `+2h` capped `22:00`, `24h`)** | Đồng bộ trực tiếp vào Ma trận ràng buộc, công thức batch auto-close và TTL bảng Idempotency. |
| **`Q6`** | Ngưỡng `Q3` & phạm vi `Q4`? | **`Q3`: `≤14d` hoặc `1–3` lượt; `Q4`: `Q4a` (`CheckInLogs`) + `Q4b` (`PaymentTransactions`)** | Mục `Workload & Sizing` (Phase 3A) sẽ thiết kế phân tích & index tối ưu cho cả `Q4a` và `Q4b`. |
| **`Q7`** | Mở rộng danh sách trường PII/nhạy cảm? | **Giữ 5 trường chuẩn (chưa thêm)** | `full_name`, `phone`, `email`, `national_id`, `gateway_ref` bị chặn khỏi toàn bộ Views LAB 3. |
| **`Q8`** | Giữ cả `TIME_BASED` và `SESSION_BASED`? | **Chốt giữ song song cả 2** | Chủ yếu `TIME_BASED` cho Gym/All-Access, `SESSION_BASED` cho PT/Pilates/Yoga & vé lẻ; giữ trọn Kịch bản A.2, A.4, F2 và `Q3`. |
| **`Q9`** | Thực thể `Room` & Mô hình cổng 2 lớp? | **Chốt thêm `Room` + Tách 2 lớp cổng** | Lớp 1 `MAIN_GATE` chỉ xác thực vào tòa nhà (**không trừ lượt**); Lớp 2 `ROOM_SCANNER` gắn với `Room` kiểm soát vào phòng/điểm danh/trừ lượt vé lẻ; `ScheduleSlots` gắn `Room`. *(Sẽ đối chiếu cập nhật vào `V2` ở `M1.6`.)* |
| **`Q10`** | Cơ chế chống gian lận Passback? | **Lễ tân quan sát + Cảm biến xoay cổng** | Xếp vào Giả định vận hành/phần cứng ngoài phạm vi DB; liên kết tự nhiên vai trò `RECEPTIONIST` ở LAB 2. |
