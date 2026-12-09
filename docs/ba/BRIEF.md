# Project brief
<!-- kit-ba điền. Ngắn gọn, 1–2 trang. Mọi thứ khác dẫn chiếu về đây. -->

## Bối cảnh & vấn đề
Tập đoàn nhiều công ty con/chi nhánh cần một hệ thống nhân sự dùng chung: dữ liệu tách theo công ty, báo cáo hợp nhất, mỗi công ty tự
cấu hình quy trình và quyền. Chi tiết: `.agent/context/PROJECT.md`. TASK-002 phân tích **mốc M1** (G1, G2, G3, G6); TASK-003 bổ sung M2 (G4 lương, G5 tài sản/phòng họp/công văn)
và phạm vi mới (G7 tài liệu số, G8 lịch, G9 danh bạ/checklist/tổng quan — BRIEF câu 13–24).

## Mục tiêu kinh doanh (đo được)
| Goal | Chỉ số | Mốc |
|---|---|---|
| G1 Hồ sơ nhân sự, cơ cấu tổ chức, hợp đồng; tách theo công ty, báo cáo hợp nhất | 100% hồ sơ nhân sự số hoá (nhập Excel theo mẫu) | M1 |
| G2 Đơn từ + luồng phê duyệt cấu hình được, thông báo nội bộ | Thời gian duyệt đơn < 1 ngày | M1 |
| G3 Chấm công web (giới hạn IP/vị trí) + nhập file máy chấm công, ca làm | Lập được bảng công tháng trên hệ thống | M1 |
| G6 RBAC vai trò tuỳ chỉnh, phạm vi theo đơn vị; nhân viên tự phục vụ | Công ty tự tạo vai trò, gán quyền không sửa code | M1 |
| G7 Kho tài liệu số (giấy tờ nhân viên + kho tài liệu công ty) | 100% hợp đồng, giấy tờ bắt buộc có bản số hoá | M1 |
| G4 Lương cơ bản cấu hình bằng cây JSON, BH/thuế, phiếu lương | Chạy được kỳ lương đầu tiên | M2 |
| G5 Tài sản, phòng họp, công văn đến/đi | Ba chức năng dùng được | M2 |
| G8 Lịch & nhắc nhở | Sự kiện, đặt phòng được tạo và nhắc | M2 |
| G9 Danh bạ (M1); checklist vào/nghỉ, tổng quan HR (M2) | Mỗi lượt vào/nghỉ có checklist hoàn thành | M1/M2 |

## Người dùng & stakeholder (Personas & Roles)
Quản trị hệ thống (tập đoàn) · HR từng công ty · Quản lý (trưởng đơn vị) · Ban lãnh đạo tập đoàn · Nhân viên (tự phục vụ).
Vai trò là tuỳ chỉnh (RBAC) — đây là vai trò điển hình. Chi tiết: `stakeholders.md` (viết sau vòng hỏi).

## Phạm vi (in scope) / Ngoài phạm vi (out of scope)
- Trong M1: G1, G2, G3, G6 như trên; nhập dữ liệu cũ từ Excel; thông báo email + trong ứng dụng; nhật ký truy cập dữ liệu cá nhân.
- Trong M1 thêm: G7 kho tài liệu số, danh bạ + sơ đồ tổ chức (G9).
- Trong M2: G4, G5, G8, checklist vào/nghỉ + tổng quan HR (G9).
- Ngoài bản đầu: tuyển dụng, KPI, lương sản phẩm, khen thưởng – kỷ luật, đào tạo, đặt xe, ký số, đồng bộ lịch ngoài, khấu hao, vật tư tiêu hao, SSO, app di động, kết nối trực tiếp máy chấm công, nộp BHXH/thuế.

## Làm rõ nghiệp vụ (Clarifications Q&A)
<!-- BẮT BUỘC trước khi viết yêu cầu (kit-ba §2). Luật chung: .agent/rules/core/questions.md
     Mỗi vòng questions_per_round câu đóng (a/b/c hoặc con số) + đáp án đề xuất; vòng đầu phủ ít nhất A, B, C.
     NHIỀU VÒNG là bình thường: người nói "hỏi tiếp" / câu trả lời mở ra ẩn số mới → mở vòng kế, ĐÁNH SỐ TIẾP (7, 8, …),
     ghi số vòng vào cột Vòng, KHÔNG hỏi lại câu đã có đáp án. Ghi câu hỏi vào bảng NGAY KHI HỎI, đừng đợi có đáp án —
     kit-questions đọc bảng này nên phiên sau biết còn nợ câu nào.
     Chiều: A Mục tiêu · B Người dùng & quyền · C Phạm vi · D Dữ liệu & quy tắc · E Quy mô & chất lượng · F Bối cảnh & ràng buộc.
     Không có người trả lời → ghi "ASSUMPTION: <đáp án đề xuất>"; chỉ con người đổi thành "CONFIRMED: <đáp án> (ai, ngày)". -->
| # | Vòng | Chiều | Câu hỏi (kèm lựa chọn) | Đề xuất | Trả lời | Người trả lời / Ngày |
|---|---|---|---|---|---|---|
| 0 | 1 | A | Mục tiêu & chỉ số M1 | — | Đã có trong PROJECT.md (TASK-001 câu 6, 9) — không hỏi lại | người dùng, 2026-12-08 |
| 1 | 1 | B | Ai xem được dữ liệu nào? a) HR công ty chỉ thấy công ty mình, HR/lãnh đạo tập đoàn thấy tất cả; quản lý thấy nhân sự đơn vị mình nhưng KHÔNG thấy lương/CCCD/số tài khoản · b) như a nhưng quản lý thấy cả lương · c) mọi quyền xem (kể cả trường nhạy cảm) đều cấu hình theo vai trò | c, mặc định theo a — linh động mà vẫn an toàn | c, mặc định theo a. Phân quyền phải **đơn giản, dễ dùng**: nhân sự và lương không nhiều, phòng ban ít đặc thù — tránh ma trận quyền phức tạp | người dùng, 2026-12-08 |
| 2 | 1 | C | Loại đơn trong M1: a) bộ cố định: nghỉ phép năm, nghỉ không lương, nghỉ chế độ (ốm, thai sản, hiếu hỷ), đi muộn/về sớm, giải trình chấm công, làm thêm giờ (OT), công tác · b) a + HR tự định nghĩa loại đơn mới (chọn trường: chữ, số, ngày, khoảng ngày, chọn danh sách, file đính kèm) | b — đúng yêu cầu linh động, bộ a làm mẫu sẵn | b | người dùng, 2026-12-08 |
| 3 | 1 | D | Luồng phê duyệt: a) tuần tự theo cấp quản lý trực tiếp, số cấp cấu hình theo loại đơn · b) a + điều kiện rẽ nhánh (vd. nghỉ > 3 ngày thêm cấp giám đốc/HR) + uỷ quyền duyệt khi vắng · c) b + duyệt song song và tự chuyển cấp khi quá hạn | b — c để sau, phức tạp và ít dùng | b | người dùng, 2026-12-08 |
| 4 | 1 | D | Chính sách phép năm: a) cố định theo Bộ luật Lao động 2019 (12 ngày, +1 ngày mỗi 5 năm thâm niên) · b) cấu hình theo công ty (số ngày, thâm niên, cộng dồn theo tháng, chuyển phép tồn sang năm sau đến hạn X) với mặc định theo luật | b | b | người dùng, 2026-12-08 |
| 5 | 1 | D | Ca làm M1: a) chỉ ca hành chính cố định mỗi công ty · b) nhiều ca (kể cả ca qua đêm), gán ca theo nhân viên/đơn vị theo kỳ, dung sai đi muộn/về sớm (phút) cấu hình · c) b + xếp ca xoay tự động | b — xếp ca xoay tự động để giai đoạn 2 | b | người dùng, 2026-12-08 |
| 6 | 1 | D | Nhân viên & công ty: a) mỗi nhân viên thuộc 1 công ty tại một thời điểm, điều chuyển giữa công ty/đơn vị lưu lịch sử · b) kiêm nhiệm cùng lúc nhiều đơn vị/công ty. Hợp đồng: thử việc, xác định thời hạn, không xác định thời hạn; cảnh báo hết hạn trước 30 ngày | a + kiêm nhiệm chức danh trong cùng công ty; cảnh báo 30 ngày | a — mỗi nhân viên 1 công ty tại một thời điểm, điều chuyển lưu lịch sử; kiêm nhiệm chức danh trong cùng công ty; 3 loại HĐ, cảnh báo hết hạn trước 30 ngày (theo đề xuất) | người dùng, 2026-12-08 |
| 7 | 2 | D | File máy chấm công: a) Excel/CSV xuất từ phần mềm máy — mỗi dòng gồm mã chấm công + thời điểm quẹt; HR khai báo cột theo mẫu một lần · b) file định dạng riêng của hãng (ghi rõ hãng) | a — hầu hết phần mềm máy chấm công xuất được Excel/CSV | a (theo đề xuất) | người dùng, 2026-12-08 |
| 8 | 2 | D | Hồ sơ nhân sự: a) trường bắt buộc: họ tên, ngày sinh, giới tính, CCCD, SĐT, email, ngày vào làm, công ty/đơn vị, chức danh; tuỳ chọn: địa chỉ, mã số thuế, số BHXH, tài khoản ngân hàng, người phụ thuộc, học vấn, liên hệ khẩn cấp, file giấy tờ · b) a + HR thêm trường tuỳ chỉnh (chữ, số, ngày, danh sách chọn) | b | b (theo đề xuất) | người dùng, 2026-12-08 |
| 9 | 2 | D | Công chuẩn tháng: a) cố định (vd. 26 ngày) cấu hình theo công ty · b) theo lịch thực tế của tháng: trừ ngày nghỉ tuần (cấu hình T7/CN) và ngày lễ (cấu hình theo năm). Thiếu giờ vào/ra → nhân viên gửi đơn giải trình | b | b (theo đề xuất) | người dùng, 2026-12-08 |
| 10 | 2 | B | Chốt bảng công tháng: a) HR chốt; sau khi chốt không sửa được, muốn sửa phải mở khoá kèm lý do (ghi nhật ký) · b) quản lý xác nhận bảng công đơn vị trước, rồi HR chốt | a — đơn giản, đúng tinh thần câu 1 | a (theo đề xuất) | người dùng, 2026-12-08 |
| 11 | 2 | E | Tải & lưu trữ: cao điểm chấm công ≤ 5.000 lượt trong 15 phút đầu giờ; ≤ 500 người dùng đồng thời; trang phản hồi p95 < 1 giây; hồ sơ nhân sự lưu suốt thời gian làm việc + sau nghỉ việc theo quy định; nhật ký truy cập dữ liệu cá nhân lưu ≥ 2 năm. a) đồng ý · b) sửa số (ghi rõ) | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 12 | 2 | F | Thông báo (email + trong ứng dụng) khi: có đơn cần duyệt, đơn được duyệt/từ chối, hợp đồng sắp hết hạn, HR đăng thông báo nội bộ (chọn người nhận theo công ty/đơn vị). a) đúng như vậy · b) a + nhắc người duyệt khi đơn chờ quá N giờ (cấu hình) | b — hỗ trợ chỉ số duyệt đơn < 1 ngày | b (theo đề xuất) | người dùng, 2026-12-08 |
| 13 | 3 | C | Kho tài liệu số và lịch vào mốc nào: a) tài liệu M1, lịch M2 · b) cả hai M2 · c) giai đoạn 2 | a | a — tài liệu số M1, lịch M2 (theo đề xuất) | người dùng, 2026-12-08 |
| 14 | 3 | D | Kho tài liệu: a) file theo loại giấy tờ trong hồ sơ nhân viên/hợp đồng · b) a + kho tài liệu công ty dạng thư mục, phân quyền theo thư mục, phiên bản · c) b + ký số/trình ký | b | b — ký số để giai đoạn 2 (theo đề xuất) | người dùng, 2026-12-08 |
| 15 | 3 | D | File: PDF, ảnh, Word, Excel; ≤ 20 MB/file; xem trước PDF/ảnh trên web; giấy tờ có ngày hết hạn nhắc trước 30 ngày. a) đồng ý · b) sửa | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 16 | 3 | C | Lịch: a) lịch công ty (sự kiện, mời theo đơn vị, nhắc trước X phút) · b) a + ghi chú/nhắc việc cá nhân + tự hiện ngày phép đã duyệt, ngày lễ, sinh nhật, hạn hợp đồng · c) b + đồng bộ Google/Outlook | b | b — đồng bộ lịch ngoài để giai đoạn 2 (theo đề xuất) | người dùng, 2026-12-08 |
| 17 | 3 | D | Tài sản: a) danh mục, cấp phát/thu hồi có biên bản, lịch sử, kiểm kê · b) a + bảo trì, khấu hao · c) b + vật tư tiêu hao/văn phòng phẩm | a | a — khấu hao, vật tư tiêu hao để giai đoạn 2 (theo đề xuất) | người dùng, 2026-12-08 |
| 18 | 3 | C | Thêm vào bản đầu (chọn nhiều): a) checklist tiếp nhận/nghỉ việc + bàn giao tài sản · b) khen thưởng – kỷ luật · c) đào tạo · d) danh bạ + sơ đồ tổ chức trực quan · e) dashboard HR · f) đặt xe công | a, d, e | a, d, e — b, c, f để giai đoạn 2 (theo đề xuất) | người dùng, 2026-12-08 |
| 19 | 4 | D | Khoản thu nhập: a) lương cơ bản, phụ cấp cố định, làm thêm giờ theo hệ số luật, thưởng/khấu trừ nhập tay theo kỳ · b) a + lương sản phẩm/doanh số | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 20 | 4 | D | Công thức lương (cây JSON): a) bảng công thức theo công ty, khoản = công thức trên biến có sẵn, phép toán + − × ÷ min max if, phiên bản theo kỳ, chạy thử trên 1 nhân viên · b) công thức cố định, chỉ chỉnh tham số | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 21 | 4 | D | Khấu trừ: BHXH/BHYT/BHTN theo tỉ lệ và mức trần luật định; thuế TNCN luỹ tiến + giảm trừ gia cảnh hiện hành; mọi tỉ lệ/bậc/mức là bảng cấu hình có ngày hiệu lực, không code cứng. a) đồng ý · b) sửa | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 22 | 4 | B | Kỳ lương: a) HR tính từ bảng công đã chốt → rà soát → lãnh đạo/kế toán duyệt (luồng duyệt) → chốt → phiếu lương xem trong ứng dụng, email chỉ báo có phiếu → xuất Excel chi lương cho ngân hàng · b) không cần duyệt | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 23 | 4 | D | Phòng họp: a) danh mục phòng, đặt theo khung giờ trên lịch, chặn trùng, mời người tham dự, huỷ/đổi; phòng có cờ "cần duyệt" dùng luồng duyệt · b) không có cờ cần duyệt | a | a (theo đề xuất) | người dùng, 2026-12-08 |
| 24 | 4 | D | Công văn: a) sổ công văn đến/đi, cấp số tự động theo sổ/năm · b) a + trình ký công văn đi qua luồng duyệt, chuyển xử lý công văn đến kèm ý kiến chỉ đạo | b | b (theo đề xuất) | người dùng, 2026-12-08 |
| 25 | 5 | G | Dữ liệu đầu kỳ: a) hồ sơ, hợp đồng đang hiệu lực, quỹ phép tồn, thông tin lương, tài sản đang cấp phát — mỗi loại một file Excel mẫu · b) chỉ hồ sơ, còn lại nhập tay | a | a (theo đề xuất) → US-53, BR-44 | người dùng, 2026-12-09 |
| 26 | 5 | G | Ai xem nhật ký truy cập: a) Quản trị + vai trò Kiểm toán chỉ đọc, lọc, xuất Excel · b) chỉ Quản trị, không màn hình riêng | a | a (theo đề xuất) → US-51, BR-42 | người dùng, 2026-12-09 |
| 27 | 5 | G | Bảo mật tài khoản: a) tự đổi mật khẩu, xem/đăng xuất phiên từ xa, email khi đăng nhập thiết bị mới, quản trị thu hồi phiên · b) chỉ đổi mật khẩu | a | a (theo đề xuất) → US-49, BR-39, BR-40 | người dùng, 2026-12-09 |
| 28 | 5 | G | Vai trò tra lại danh tính: a) "Quản trị dữ liệu" tách khỏi Quản trị hệ thống · b) gộp vào Quản trị hệ thống | a | a (theo đề xuất) → US-52, BR-43 | người dùng, 2026-12-09 |
| 29 | 5 | G | Khoá tài khoản khi nghỉ việc: a) tự khoá khi hết ngày nghỉ việc có hiệu lực; phiếu lương cũ do HR gửi · b) HR khoá tay | a | a (theo đề xuất) → US-50, BR-41 | người dùng, 2026-12-09 |
| 30 | 5 | G | IP/GPS chấm công: a) xoá sau 12 tháng kể từ chốt kỳ công, giờ chấm công giữ vĩnh viễn · b) lưu vĩnh viễn | a | a (theo đề xuất) → BR-43, FR-66 | người dùng, 2026-12-09 |

## Giả định & ràng buộc
Ràng buộc: phân quyền đơn giản, dễ dùng (câu 1) · stack cố định theo ADR-0001 · 3 tháng, 2 mốc · 500–5.000 nhân sự · Luật 91/2025.

Giả định đã được người dùng xác nhận toàn bộ ("okie hết", 2026-12-08) — đánh dấu `CONFIRMED` trong `REQUIREMENTS.md`:
| # | Giả định | Ở đâu |
|---|---|---|
| A1 | Nhập Excel: có dòng lỗi thì không nhập dòng nào (all-or-nothing) | BR-08 |
| A2 | Không tìm được người duyệt (khuyết quản lý) → giao HR công ty | BR-10 |
| A3 | Từ chối bắt buộc lý do; một bước từ chối là kết thúc; huỷ đơn đã duyệt phải đi lại luồng duyệt | BR-11 |
| A4 | Quỹ phép bị trừ khi đơn duyệt xong; không cho gửi vượt số phép còn lại | BR-13 |
| A5 | Công ngày: đủ vào + ra = 1 công, muộn/sớm chỉ ghi phút; thiếu dữ liệu không giải trình = 0 công | BR-16 |
| A6 | Nhân viên chỉ xem hồ sơ của mình, không tự sửa ở M1 | BR-21 |
| A7 | Khoá đăng nhập 15 phút sau 5 lần sai | FR-16 |
| A8 | Nhập file 5.000 dòng xong ≤ 2 phút | NFR-06 |

Giả định mới của TASK-003 — người dùng xác nhận toàn bộ ("okie hết", 2026-12-08):
| # | Giả định | Ở đâu |
|---|---|---|
| B1 | CONFIRMED (người dùng, 2026-12-08): danh bạ + sơ đồ tổ chức ở M1; checklist vào/nghỉ và tổng quan HR ở M2 | PROJECT.md G9 |
| B2 | Xoá tài liệu vào thùng rác, khôi phục được trong 30 ngày | BR-24 |
| B3 | Danh bạ và sơ đồ tổ chức mọi người dùng xem được trên toàn tập đoàn | BR-25 |
| B4 | Lượt đặt phòng chờ duyệt vẫn giữ chỗ; đặt trước tối đa 90 ngày | BR-33 |
| B5 | Sinh nhật hiện ngày/tháng (không năm sinh) cho mọi người trong công ty | BR-36 |
| B6 | Hồ sơ nghỉ việc chỉ đóng khi mọi việc trong checklist xong hoặc được bỏ qua có lý do | BR-37 |
| B7 | Xem trước file mở trong p95 < 3 giây | NFR-07 |

## Rủi ro chính
- Luồng phê duyệt có điều kiện + uỷ quyền + bỏ qua người gửi: nhiều tổ hợp, dễ sai — cần bộ test theo bảng quyết định.
- Phạm vi dữ liệu theo cây đơn vị + công ty: lọt dữ liệu giữa công ty là lỗi nghiêm trọng — cần chặn ở một chỗ duy nhất và test tự động.
- Tính công với ca qua đêm, dung sai, đơn, ngày lễ: sai là sai lương ở M2 — cần ví dụ số liệu đối chiếu.
- Cao điểm chấm công 5.000 lượt/15 phút dồn vào vài phút đầu giờ.
- Chưa biết cách công ty đang làm (as-is) → khó đo "trước/sau" cho chỉ số duyệt đơn < 1 ngày.

## Bàn giao kiến trúc cho SA (Hand-off to Solution Architect)
- **Nền tảng Client:** Web SPA (React) responsive, tiếng Việt + i18n; không app di động, không public API ở bản đầu.
- **Tích hợp bên ngoài:** SMTP gửi email; file Excel/CSV (hồ sơ, máy chấm công); không SSO, không BHXH/thuế.
- **Khối lượng dự kiến:** ≤ 5.000 nhân sự, ≤ 500 người dùng đồng thời, p95 < 1 s; chấm công 5.000 lượt/15 phút; file nhập ≤ 5.000 dòng hồ sơ / vài chục nghìn dòng chấm công (NFR-01 … NFR-06).
- **3–5 quy tắc/tính toán khó nhất:** (1) định tuyến phê duyệt có điều kiện + uỷ quyền + bỏ qua người gửi + dự phòng HR (BR-10, BR-12); (2) phạm vi dữ liệu RBAC theo công ty và cây đơn vị (BR-01, BR-02, BR-03); (3) tính công ngày từ ca, lượt chấm, đơn, nghỉ tuần, ngày lễ, ca qua đêm (BR-14 … BR-16); (4) quỹ phép cộng dồn + thâm niên + phép tồn có hạn (BR-13); (5) khoá dữ liệu theo kỳ công đã chốt (BR-17); (6) bộ máy công thức lương trên cây JSON: kiểm tra biến, tham chiếu vòng, phiên bản, chạy thử (BR-26); (7) cấp số công văn đi liên tục, không trùng khi duyệt đồng thời (BR-35); (8) chống đặt trùng phòng họp khi nhiều người đặt cùng lúc (BR-33).
- **Câu hỏi kiến trúc mở cho SA:** cách tách dữ liệu theo công ty (chung bảng có cột công ty / schema riêng / DB riêng) để sau mở lên SaaS; cơ chế xác thực cho web-only (session cookie HttpOnly vs JWT); dùng Redis Streams cho email, nhập file, nhắc duyệt, quét hợp đồng (ADR-0001) và cách ghi việc cùng giao dịch DB (outbox?); lưu file đính kèm/giấy tờ/tài liệu có phiên bản (đĩa, S3-compatible như MinIO?), xem trước PDF/ảnh, quét mã độc file tải lên; mã hoá trường nhạy cảm và quản lý khoá; kiểm tra vùng IP/GPS phía server; nơi chạy job định kỳ (quét hợp đồng, nhắc quá hạn, cộng phép).

## Câu hỏi mở (cần người trả lời)
- Hiện công ty quản lý nhân sự, đơn từ, chấm công bằng gì (as-is)? — chủ dự án; không chặn M1.
- Mẫu báo cáo hợp nhất mong muốn ngoài các chỉ số trong US-23? — lãnh đạo tập đoàn; không chặn.
- Dung lượng tài liệu dự kiến (GB) để chọn nơi lưu — chủ dự án → kit-sa; không chặn BA.
- Mẫu file chi lương của ngân hàng đang dùng — kế toán; chặn US-35 khi làm task, không chặn BA.
- Bộ số liệu đối chiếu lương (vài nhân viên mẫu, kết quả đúng) cho NFR-08 — HR/kế toán; chặn task lương M2.
- Giả định A1–A8: đã xác nhận (người dùng, 2026-12-08).
