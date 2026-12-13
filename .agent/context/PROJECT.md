# Project charter — HRM-PIG
<!-- Viết bởi kit-inception (TASK-001), nguồn: câu trả lời của người dùng ngày 2026-12-08 (TASK-001 §2, câu 1–12).
     Mọi task sau phải trỏ về một mục tiêu G<n> ở đây. BA/SA tinh chỉnh tiếp. -->

## 1. One-line description
Phần mềm quản trị nhân sự (HRM) cho một tập đoàn nhiều công ty con/chi nhánh: hồ sơ nhân sự, cơ cấu tổ chức, chấm công,
lương cơ bản và các chức năng văn phòng, cấu hình linh động theo cách quản lý của từng công ty.

## 2. Problem & why now
Bộ phận hành chính – nhân sự và ban quản lý cần một hệ thống thông tin nhân sự dùng chung cho cả tập đoàn: dữ liệu từng công ty
tách riêng nhưng vẫn báo cáo hợp nhất được, nghiệp vụ nhân sự và văn phòng chạy trên một chỗ, và mỗi công ty tự cấu hình quy trình,
quyền, cách tính công/lương mà không phải sửa code. Repo bắt đầu từ con số 0 (2026-12-08); bản dùng được đầu tiên cần xong trong 3 tháng.

## 3. Goals (measurable)
| # | Goal | Success metric | Target |
|---|---|---|---|
| G1 | Hệ thống thông tin nhân sự dùng chung cho tập đoàn: hồ sơ nhân sự, cơ cấu tổ chức (công ty → chi nhánh → phòng ban), hợp đồng; dữ liệu tách theo công ty, có báo cáo hợp nhất | 100% hồ sơ nhân sự được số hoá trên hệ thống (nhập từ Excel theo mẫu) | Mốc M1 — hết tháng 2 |
| G2 | Đơn từ và luồng phê duyệt cấu hình được (nghỉ phép và các loại đơn khác), thông báo nội bộ | Thời gian duyệt đơn < 1 ngày | Mốc M1 — hết tháng 2 |
| G3 | Chấm công và ca làm: nhân viên tự chấm trên web (giới hạn IP/vị trí công ty) và nhập file từ máy chấm công | Bảng công tháng lập được từ dữ liệu chấm công trên hệ thống | Mốc M1 — hết tháng 2 |
| G4 | Tính lương cơ bản: công thức tính công/lương cấu hình bằng cây JSON; khấu trừ BHXH/BHYT/BHTN, thuế TNCN luỹ tiến; phiếu lương | Chạy được kỳ lương đầu tiên trên hệ thống | Mốc M2 — hết tháng 3 |
| G5 | Chức năng văn phòng: quản lý tài sản/thiết bị (in tem mã, người giữ), tạm ứng mua sắm và quyết toán, đặt phòng họp, công văn đến/đi | Ba chức năng dùng được trên môi trường thật | Mốc M2 — hết tháng 3 |
| G6 | Phân quyền linh động: vai trò tuỳ chỉnh (RBAC), phạm vi dữ liệu theo công ty/đơn vị; nhân viên tự phục vụ | Mỗi công ty tự tạo vai trò và gán quyền không cần sửa code | Mốc M1 — hết tháng 2 |
| G7 | Kho tài liệu số: giấy tờ, hợp đồng scan theo loại trong hồ sơ nhân viên; kho tài liệu công ty dạng thư mục, phân quyền theo thư mục, có phiên bản (BRIEF câu 13–15) | 100% hợp đồng và giấy tờ bắt buộc của nhân viên có bản số hoá trên hệ thống | Mốc M1 — hết tháng 2 |
| G8 | Lịch & nhắc nhở: lịch công ty, ghi chú/nhắc việc cá nhân, tự hiện ngày phép, ngày lễ, sinh nhật, hạn hợp đồng; đặt phòng họp trên cùng lịch (BRIEF câu 16, 23) | Sự kiện và đặt phòng họp được tạo và nhắc trên hệ thống | Mốc M2 — hết tháng 3 |
| G9 | Danh bạ nội bộ + sơ đồ tổ chức trực quan; checklist tiếp nhận/nghỉ việc kèm bàn giao tài sản; bảng tổng quan HR (BRIEF câu 18) | Danh bạ dùng được (M1); mỗi nhân viên vào/nghỉ có checklist hoàn thành (M2) | Danh bạ M1; checklist + dashboard M2 |

## 4. Non-goals (explicitly out of scope)
- Tuyển dụng và đánh giá KPI — giai đoạn 2 (câu 7).
- Ký số / trình ký điện tử tài liệu; đồng bộ Google/Outlook Calendar — giai đoạn 2 (BRIEF câu 14, 16).
- Khấu hao, bảo trì, kiểm kê tài sản; biên bản cấp phát có xác nhận; tồn kho vật tư tiêu hao/văn phòng phẩm — giai đoạn 2 (BRIEF câu 17; người dùng, 2026-12-13). Bản đầu chỉ quản lý tiền tạm ứng mua sắm và chứng từ (US-54, US-55), không theo dõi tồn kho.
- Lương theo sản phẩm/doanh số; khen thưởng – kỷ luật; đào tạo; đặt xe công — giai đoạn 2 (BRIEF câu 18, 19).
- Kết nối/nộp tự động với cơ quan BHXH, thuế — chỉ tính và xuất phiếu lương (câu 8).
- Tính lương chuyên sâu (các chính sách đặc thù hiếm gặp) — bản đầu chỉ làm các cách tính phổ biến (câu 2).
- Kết nối trực tiếp máy chấm công — giai đoạn 2; bản đầu nhập file (câu 10).
- App di động riêng và đăng nhập một lần SSO — bản đầu là web responsive với tài khoản riêng (câu 11).
- Bán dạng SaaS cho nhiều tập đoàn — không làm bây giờ, nhưng thiết kế dữ liệu theo công ty để mở được về sau (câu 1).

## 5. Users / actors
| Actor | Needs | Main flows |
|---|---|---|
| Quản trị hệ thống (tập đoàn) | Thiết lập công ty, vai trò, quyền, cấu hình chung | Tạo công ty/đơn vị, định nghĩa vai trò RBAC, cấu hình luồng duyệt, công thức lương |
| Hành chính – nhân sự (HR) của từng công ty | Quản lý hồ sơ, hợp đồng, chấm công, lương, văn phòng trong phạm vi công ty mình | Nhập/sửa hồ sơ, nhập Excel, lập bảng công, chạy kỳ lương, quản lý tài sản, công văn |
| Quản lý (trưởng đơn vị) | Duyệt đơn, xem nhân sự và công của đơn vị mình | Duyệt/từ chối đơn, xem bảng công đơn vị |
| Ban lãnh đạo tập đoàn | Báo cáo hợp nhất toàn tập đoàn | Xem báo cáo nhân sự hợp nhất theo công ty |
| Nhân viên (tự phục vụ) | Xem hồ sơ, gửi đơn, chấm công, xem phiếu lương, đặt phòng họp | Chấm công web, tạo đơn, xem phiếu lương, nhận thông báo |
Vai trò là tuỳ chỉnh (RBAC): bảng trên là vai trò điển hình, không phải danh sách cố định.

## 6. Constraints
- Tech / platform: backend Java Spring Boot; PostgreSQL; Redis cho cache và làm hàng đợi (queue) khi cần; frontend ReactJS
  (monorepo `backend/` + `frontend/`). Web responsive, giao diện tiếng Việt, dựng sẵn i18n cho tiếng Anh. Thông báo qua email và trong ứng dụng.
  Đóng gói Docker, chạy được cả trên máy chủ của công ty (on-prem) lẫn cloud/VPS.
- Security & compliance (PII, payments, …): dữ liệu cá nhân nhân viên (CCCD, số tài khoản, lương…) thuộc phạm vi Luật 91/2025/QH15 —
  mã hoá trường nhạy cảm, ghi nhật ký truy cập dữ liệu cá nhân; dữ liệu tách theo công ty. Thiết kế chi tiết: kit-appsec.
- Performance / scale: 500–5.000 nhân sự trên toàn tập đoàn. Số liệu tải cụ thể (người dùng đồng thời, giờ cao điểm chấm công) — kit-sa hỏi tiếp.
- Budget / deadline: bản dùng được đầu tiên trong 3 tháng, 2 mốc: M1 (tháng 1–2) = G1, G2, G3, G6, G7 + danh bạ (G9); M2 (tháng 3) = G4, G5, G8, checklist + dashboard (G9).
  Ngân sách và quy mô đội phát triển: chưa có (xem Open questions).

## 7. Current status
- Stage: idea (khởi tạo 2026-12-08, chưa có code sản phẩm)
- Main risks:
  - Phạm vi lớn so với 3 tháng, đã tăng thêm G7–G9 (2026-12-08): nhân sự lõi + chấm công + lương + văn phòng + tài liệu số + lịch — giảm bằng chia mốc M1/M2, task lát cắt dọc, và kit-plan đo lại: nếu M2 vượt tháng 3 thì đề xuất người dùng dời mục nào.
  - Bộ cấu hình công thức lương bằng cây JSON: dễ phình thành một "ngôn ngữ lập trình" khó kiểm thử — giới hạn ở các cách tính phổ biến.
  - Luồng phê duyệt và RBAC cấu hình được: độ linh động càng cao thì càng khó kiểm thử hết tổ hợp.
  - Sai quy tắc BHXH/thuế TNCN gây sai lương thật — cần bộ test với số liệu đối chiếu.

## Open questions
- Quy mô và năng lực đội phát triển (số dev, ai vận hành hệ thống) — kit-sa hỏi.
- Tải thực tế: số người dùng đồng thời, giờ cao điểm chấm công — kit-sa hỏi.
- Định dạng file xuất của máy chấm công đang dùng — kit-ba hỏi.
- Danh sách loại đơn, các bước duyệt điển hình, mẫu phiếu lương — kit-ba hỏi.
- Ngày bắt đầu tính 3 tháng.

## 8. Glossary → `docs/GLOSSARY.md` · Architecture → `ARCHITECTURE.md` · Requirements → `docs/ba/`
