# LAB 2: Nghiên cứu & Thực nghiệm Thuật toán Tối ưu Lập lịch Nhân sự Đa chi nhánh (Multi-Branch Workforce Scheduling)

## 1. Bối cảnh & Bài toán nghiệp vụ

Kế thừa bối cảnh chuỗi trung tâm dịch vụ/phòng tập đa chi nhánh từ **LAB 1**, bộ phận vận hành phải lập bảng phân ca cho toàn bộ đội ngũ nhân sự (`Staff`: Lễ tân, Huấn luyện viên cá nhân, Kỹ thuật viên/Quản lý ca) trên nhiều chi nhánh (`Branches`) trong chu kỳ **14 đến 30 ngày**.

Nhu cầu nhân sự ở mỗi khung giờ không cố định mà biến động mạnh theo mật độ khách check-in (cao điểm 17:00–20:00 và cuối tuần). Việc xếp ca thủ công bằng bảng tính gây ra 4 hệ quả trực tiếp:

1. **Vi phạm ràng buộc vận hành & luật lao động:** Xếp trùng ca, thiếu người có chứng chỉ/kỹ năng bắt buộc ở giờ cao điểm, hoặc không đảm bảo thời gian nghỉ tối thiểu giữa hai ca liên tiếp.
2. **Chi phí tăng ca (Overtime) phình to:** Phân bổ ca thiếu cân đối khiến một số nhân viên vượt trần giờ tiêu chuẩn trong khi nhân viên khác ở chi nhánh lân cận còn dư giờ.
3. **Bất công bằng & giảm giữ chân nhân sự:** Nhân viên bị xếp quá nhiều ca tối/cuối tuần hoặc không khớp nguyện vọng đăng ký trước.
4. **Mất khả năng mở rộng (Scalability):** Khi chuỗi tăng từ 1 chi nhánh (20 nhân sự) lên 10–15 chi nhánh (300–500 nhân sự), không gian nghiệm tăng theo hàm mũ khiến cách xếp thủ công hoặc tìm kiếm vét cạn bất khả thi.

### Mục tiêu của LAB 2
Mô hình hóa bài toán lập lịch nhân sự đa chi nhánh thành bài toán tối ưu hóa tổ hợp (Combinatorial Optimization), cài đặt và so sánh định lượng **3 lớp thuật toán đại diện** trên cùng một bộ dữ liệu thực nghiệm, từ đó rút ra khuyến nghị lựa chọn thuật toán theo quy mô doanh nghiệp.

---

## 2. Mô hình hóa toán học (Problem Formulation)

### 2.1. Tập hợp & Tham số đầu vào
- $E$: Tập nhân viên ($e \in E$), mỗi người có tập kỹ năng/vai trò $K_e$, chi nhánh gốc $b_e$, danh sách chi nhánh có thể điều chuyển $B_e$, đơn giá lương giờ chuẩn $c_e$, hệ số lương tăng ca $\alpha > 1$, trần giờ chuẩn/tuần $H_e^{\text{std}}$, trần giờ tối đa/tuần $H_e^{\text{max}}$.
- $B$: Tập chi nhánh ($b \in B$).
- $D$: Tập ngày trong chu kỳ lập lịch ($d \in \{1, \dots, \vert{}D\vert{}\}$).
- $S$: Tập loại ca trong ngày (ví dụ: Ca sáng `06:00–12:00`, Ca chiều `12:00–18:00`, Ca tối `18:00–22:00`), với thời lượng $L_s$ giờ.
- $R_{b,d,s,k}$: Số lượng nhân sự tối thiểu có kỹ năng $k$ cần thiết tại chi nhánh $b$, ngày $d$, ca $s$ (có thể suy xuất trực tiếp từ dữ liệu mật độ giờ cao điểm của LAB 1).
- $P_{e,d,s} \in \{-1, 0, +1\}$: Nguyện vọng của nhân viên $e$ (`-1`: xin nghỉ/không thể làm, `0`: bình thường, `+1`: ưu tiên muốn nhận ca).

### 2.2. Biến quyết định (Decision Variable)
$$x_{e,b,d,s,k} \in \{0, 1\}$$
Nhận giá trị `1` nếu nhân viên $e$ được phân công đảm nhiệm vai trò $k$ tại chi nhánh $b$, ngày $d$, ca $s$; ngược lại nhận `0`.

### 2.3. Ràng buộc cứng (Hard Constraints — Bắt buộc thỏa 100%)
- **H1 — Đáp ứng đủ nhu cầu định biên (Demand Coverage):** Tổng số nhân viên được phân công đúng kỹ năng tại mỗi $(b, d, s, k)$ phải lớn hơn hoặc bằng $R_{b,d,s,k}$.
- **H2 — Đúng kỹ năng & phạm vi chi nhánh (Eligibility):** Chỉ phân công khi $k \in K_e$ và $b \in B_e$.
- **H3 — Không trùng ca / trùng chi nhánh (No Overlap):** Mỗi nhân viên chỉ được làm tối đa 1 ca tại 1 chi nhánh trong cùng một khung giờ; không vượt quá số ca tối đa mỗi ngày.
- **H4 — Thời gian nghỉ tối thiểu giữa 2 ca (Minimum Rest):** Nếu nhân viên làm Ca tối ngày $d$, không được xếp Ca sáng ngày $d+1$ (đảm bảo nghỉ tối thiểu 10–12 giờ).
- **H5 — Trần giờ làm việc và ngày nghỉ bắt buộc (Labor Law):** Tổng giờ làm mỗi tuần không vượt quá $H_e^{\text{max}}$; mỗi nhân viên có tối thiểu 1 ngày nghỉ trong mỗi chu kỳ 7 ngày liên tiếp và không xếp vào khung giờ đã duyệt nghỉ phép ($P_{e,d,s} = -1$).

### 2.4. Ràng buộc mềm & Hàm mục tiêu (Soft Constraints — Tối thiểu hóa tổng chi phí phạt)
$$\min Z = w_1 \cdot \text{Cost}_{\text{total}} + w_2 \cdot \text{Penalty}_{\text{pref}} + w_3 \cdot \text{Penalty}_{\text{fairness}} + w_4 \cdot \text{Penalty}_{\text{transfer}}$$

- **S1 — Tổng chi phí nhân công & tăng ca ($\text{Cost}_{\text{total}}$):** Tính lương chuẩn cho giờ trong định mức và lương tăng ca ($\alpha \cdot c_e$) cho phần giờ vượt $H_e^{\text{std}}$.
- **S2 — Mức độ khớp nguyện vọng ($\text{Penalty}_{\text{pref}}$):** Phạt khi không xếp được ca ưu tiên hoặc xếp vào khung giờ nhân viên không mong muốn.
- **S3 — Công bằng phân bổ ($\text{Penalty}_{\text{fairness}}$):** Giảm độ lệch chuẩn số giờ làm và số ca cuối tuần/ca tối giữa các nhân viên cùng vai trò.
- **S4 — Hạn chế điều chuyển chi nhánh ($\text{Penalty}_{\text{transfer}}$):** Phạt nhẹ mỗi lần phải điều nhân viên sang chi nhánh khác chi nhánh gốc $b_e$.

---

## 3. Ba phương pháp cài đặt để đối chiếu

Cả 3 thuật toán phải tuân thủ chung một giao diện `BaseScheduler` (nhận cùng JSON đầu vào, trả về cùng cấu trúc lịch đầu ra) và đi qua cùng một bộ kiểm tra tính hợp lệ độc lập (`ScheduleValidator`).

| Phương pháp | Vai trò thực nghiệm | Điểm kỹ thuật cần cài đặt & phân tích |
| :--- | :--- | :--- |
| **1. Greedy Heuristic (Priority-Based)** | **Baseline** (mô phỏng cách xếp tay) | Sắp xếp các ca theo độ khan hiếm kỹ năng -> ưu tiên gán nhân viên chi nhánh gốc, ít giờ nhất và chưa dính overtime. Chạy rất nhanh nhưng dễ kẹt nghiệm không khả thi (infeasible) hoặc chi phí cao. |
| **2. Metaheuristic (Genetic Algorithm hoặc Simulated Annealing)** | **Thuật toán tự cài đặt (Custom Optimization)** | Thiết kế cấu trúc biểu diễn nhiễm sắc thể/trạng thái; hàm phạt động (Adaptive Penalty) cho ràng buộc cứng; các toán tử lai ghép/láng giềng chuyên biệt cho bài toán xếp ca (Swap Shift, Reassign Staff, Block Crossover); tinh chỉnh siêu tham số và vẽ đường cong hội tụ theo thế hệ/thời gian. |
| **3. Exact / Constraint Solver (Google OR-Tools CP-SAT)** | **Chuẩn công nghiệp (Industrial Benchmark)** | Mô hình hóa trực tiếp toàn bộ H1–H5 và S1–S4 bằng biến boolean/integer trong CP-SAT; cấu hình giới hạn thời gian chạy (`max_time_in_seconds`), tận dụng đa luồng và theo dõi khoảng cách tối ưu (Optimality Gap). |

---

## 4. Thiết kế dữ liệu & Kịch bản thực nghiệm (Benchmark Design)

### 4.1. Bộ dữ liệu kịch bản tăng dần quy mô
Viết bộ sinh kịch bản kiểm soát được bằng `random seed` cố định (đảm bảo tái lập 100% kết quả) với 4 nấc quy mô và 2 mức độ căng thẳng nguồn lực (**Normal**: dư ~20% công suất nhân sự; **Tight**: dư chỉ ~5% công suất):

| Bộ dữ liệu | Chi nhánh | Nhân sự | Chu kỳ | Số vai trò | Mục đích kiểm chứng |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Small (S)** | 1 | 20 | 14 ngày | 3 | Kiểm tra tính đúng đắn, xác nhận CP-SAT tìm được nghiệm tối ưu toàn cục (`OPTIMAL`) |
| **Medium (M)** | 3 | 80 | 14 ngày | 4 | So sánh chất lượng nghiệm giữa Greedy, GA/SA và CP-SAT ở quy mô doanh nghiệp vừa |
| **Large (L)** | 6 | 200 | 30 ngày | 4 | Đánh giá tốc độ hội tụ dưới giới hạn thời gian cố định (30s, 60s, 180s) |
| **X-Large (XL)** | 10 | 400 | 30 ngày | 5 | Tìm điểm gãy hiệu năng (Scalability Limit) và đánh đổi thời gian – chất lượng |

### 4.2. Bộ chỉ số đánh giá song song
- **Chỉ số kỹ thuật:**
  - Thời gian thực thi (Wall-clock Runtime) và mức tiêu thụ RAM đỉnh.
  - Tỷ lệ nghiệm khả thi (Feasibility Rate: số ràng buộc cứng bị vi phạm phải bằng `0`).
  - Giá trị hàm mục tiêu $Z$ và độ chênh lệch tương đối so với nghiệm tốt nhất (% Gap).
  - Độ ổn định qua nhiều lần chạy (chạy tối thiểu 5–10 seed khác nhau cho GA/SA để báo cáo Mean ± Std).
- **Chỉ số nghiệp vụ quy đổi:**
  - Tổng chi phí nhân công và **% chi phí tăng ca tiết kiệm được** so với Baseline (Greedy).
  - Tỷ lệ đáp ứng nguyện vọng nhân viên (% Preference Satisfaction).
  - Độ lệch chuẩn giờ làm và số ca cuối tuần (Fairness Index).

---

## 5. Công nghệ & Kiến trúc đề xuất

| Thành phần | Công nghệ gợi ý | Vai trò |
| :--- | :--- | :--- |
| **Ngôn ngữ & Solver** | **Python 3.11+**, **Google OR-Tools (CP-SAT)** | Cài đặt bài toán nhanh, thư viện chuẩn nghiên cứu & công nghiệp |
| **Tính toán & Biểu đồ** | **NumPy**, **Pandas**, **Matplotlib / Seaborn** | Vector hóa tính toán fitness, xử lý bảng thực nghiệm, vẽ biểu đồ hội tụ & so sánh |
| **Đóng gói dịch vụ** | **FastAPI** + **Pydantic** | Bọc solver thành API `POST /api/v1/schedules/solve` để chứng minh khả năng tích hợp hệ thống thật |
| **Kiểm thử & Môi trường** | **pytest**, **Jupyter Notebook**, **Docker** | Unit test cho `ScheduleValidator` (đảm bảo phát hiện đúng mọi lỗi H1–H5) và tái lập benchmark |
| **Báo cáo nghiên cứu** | **LaTeX** (hoặc Markdown xuất PDF) | Trình bày mô hình toán học, bảng kết quả và phân tích chuyên sâu |

---

## 6. Tính liên kết với LAB 1 & LAB 3

- **Đầu vào từ LAB 1:** Viết script trích xuất dữ liệu `Branches`, `Staff` và bảng tổng hợp mật độ check-in theo khung giờ từ DB của LAB 1 để chuyển đổi thành bảng nhu cầu nhân sự $R_{b,d,s,k}$.
- **Đầu ra cho LAB 3:** Xuất kết quả phân ca tốt nhất thành bảng quan hệ (`ShiftSchedules`, `ShiftAssignments`, `OvertimeSummary`) nạp vào CSDL vận hành, giúp Trợ lý AI ở LAB 3 trả lời được các câu hỏi liên kết cả doanh thu lẫn chi phí nhân sự/tăng ca.

---

## 7. Danh mục sản phẩm bàn giao (Deliverables & Definition of Done)

- [ ] **Bộ mô hình & Validator độc lập (`src/validator.py`):** Có bộ Unit Test chứng minh bộ kiểm định bắt chính xác từng vi phạm H1–H5.
- [ ] **3 Solver chạy chung chuẩn dữ liệu (`src/solvers/`):** `greedy.py`, `metaheuristic.py` (GA hoặc SA), `cpsat.py`.
- [ ] **Bộ sinh kịch bản & Benchmark tái lập (`experiments/`):** Chạy 1 lệnh xuất toàn bộ file CSV kết quả và biểu đồ trên 4 bộ dữ liệu S, M, L, XL.
- [ ] **API mẫu chạy bằng Docker:** Endpoint nhận payload bài toán, cho phép chọn solver + giới hạn thời gian và trả về bảng phân ca kèm KPI.
- [ ] **Báo cáo nghiên cứu (`docs/REPORT.pdf` & `README.md` tiếng Anh):** Dài 6–8 trang gồm mô hình toán học, phân tích độ nhạy trọng số/tham số, biểu đồ hội tụ, bảng so sánh định lượng và ma trận khuyến nghị triển khai thực tế.

---

## 8. Lộ trình triển khai gợi ý (4–6 tuần)

| Giai đoạn | Thời gian | Đầu việc trọng tâm | Cột mốc hoàn thành |
| :--- | :--- | :--- | :--- |
| **GĐ 1: Mô hình & Bộ sinh dữ liệu** | Tuần 1 | Chốt schema JSON, viết `ScheduleValidator` + unit test, xây bộ sinh kịch bản S/M/L/XL | Có bộ dữ liệu chuẩn và validator hoạt động 100% |
| **GĐ 2: Baseline & CP-SAT** | Tuần 2–3 | Cài đặt Greedy Heuristic và mô hình OR-Tools CP-SAT; đối chiếu nghiệm trên tập S và M | Có chuẩn đối chiếu (Baseline & Optimal/Near-optimal) |
| **GĐ 3: Metaheuristic & Tuning** | Tuần 4 | Cài đặt GA hoặc SA, tối ưu toán tử đột biến/hàm phạt, chạy thử nghiệm tinh chỉnh siêu tham số | Thuật toán tự cài đạt nghiệm khả thi cao và cải thiện rõ so với Greedy |
| **GĐ 4: Benchmark, API & Báo cáo** | Tuần 5–6 | Chạy full benchmark đa seed trên S/M/L/XL, bọc FastAPI + Docker, vẽ biểu đồ và hoàn thiện báo cáo | Hoàn tất repo nghiên cứu và xuất dữ liệu phân ca cho LAB 3 |