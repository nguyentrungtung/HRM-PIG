---
title: Personal data register
status: draft
owner: kit-appsec (TASK-005)
updated: 2026-12-16
---
# Personal data register
<!-- Law 91/2025/QH15 + Decree 356/2025/ND-CP (VN), GDPR if EU users. Engineering inventory — legal/DPO validates. -->

| Data item | Category (basic / sensitive) | Purpose | Legal basis / consent | Stored in | Encrypted | Retention | Access (roles) | Shared with / cross-border | Deletion path |
|---|---|---|---|---|---|---|---|---|---|
| Họ tên, giới tính, ngày sinh | cơ bản | Quản lý lao động, hợp đồng, lương, BHXH | Thực hiện hợp đồng lao động + nghĩa vụ pháp lý (R-02) | `emp_employee` | Đĩa/backup (kit-devops) | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | HR, quản lý trong phạm vi (BR-01, BR-02), chính nhân viên | Không | Bút danh hoá (ADR-0015) |
| Số CCCD | cơ bản (pháp chế xác nhận); **BR-03 nhạy cảm** | Định danh, hợp đồng, kiểm trùng (BR-04) | như trên | `emp_employee` AES-256-GCM + HMAC | Trường (ADR-0013) | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | Quyền "Xem dữ liệu nhạy cảm", có nhật ký (BR-20) | Không | Bút danh hoá |
| SĐT, email, địa chỉ | cơ bản | Liên lạc, thông báo, danh bạ (US-28) | như trên | `emp_employee`, `iam_account` | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | HR, quản lý; danh bạ toàn tập đoàn (BR-25) chỉ hiện SĐT/email công việc, họ tên, chức danh, đơn vị, công ty (không trả địa chỉ, CCCD, ngày nghỉ việc) | SMTP (trong nước, câu 1) | Bút danh hoá |
| Ảnh chân dung | cơ bản | Hồ sơ, danh bạ, sơ đồ tổ chức | như trên (R-02) | M1 chưa tải/lưu ảnh (hiển thị chữ cái đầu `<Avatar>`); giai đoạn sau: Garage | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | Mọi người dùng đã đăng nhập trong tập đoàn (BR-25) khi có ảnh ở giai đoạn sau | Không | Bút danh hoá (xoá ảnh khỏi hồ sơ hiển thị) |
| Mã số thuế cá nhân, số BHXH | cơ bản (pháp chế xác nhận); **BR-03 nhạy cảm** | Khấu trừ thuế TNCN, BHXH | Nghĩa vụ pháp lý | `emp_employee` AES-256-GCM | Trường | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | Quyền "Xem dữ liệu nhạy cảm" | Không (nộp cơ quan nhà nước làm ngoài hệ thống) | Bút danh hoá |
| Số tài khoản ngân hàng | **nhạy cảm** (thông tin tài khoản/tài chính); BR-03 | Chi lương | Thực hiện hợp đồng | `emp_employee` AES-256-GCM (TASK-017; kỳ lương đọc từ đây) | Trường | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | Quyền "Xem dữ liệu nhạy cảm", kế toán lương | Ngân hàng (file chi lương tải tay) | Bút danh hoá |
| Lương, phụ cấp, phiếu lương, số người phụ thuộc | **nhạy cảm** (tình hình tài chính, pháp chế xác nhận); BR-03 | Tính và trả lương, thuế | Thực hiện hợp đồng + nghĩa vụ pháp lý | `pay_*` (lương AES-256-GCM) | Trường | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015); số liệu giữ để báo cáo | Kế toán lương, HR có quyền; nhân viên xem phiếu của mình | Ngân hàng (tổng chi) | Giữ số liệu, bỏ liên kết danh tính |
| Hợp đồng lao động (dữ liệu + file scan) | cơ bản; file có lương = BR-03 nhạy cảm (BR-23) | Quản lý hợp đồng (US-07) | Thực hiện hợp đồng | `emp_contract`, Garage | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | HR; file nhạy cảm cần quyền nhạy cảm | Không | Bút danh hoá |
| Giấy tờ số hoá (scan CCCD, bằng cấp…) | theo loại giấy tờ; loại "nhạy cảm" = BR-23 | Hồ sơ nhân sự (US-24) | Thực hiện hợp đồng; giấy tờ không bắt buộc cần cơ sở khác (R-02) | Garage | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015); giấy tờ không bắt buộc sau 2 năm nghỉ việc chỉ Quản trị dữ liệu xem | HR theo BR-23 | Không | Hạn chế truy cập, bút danh hoá |
| Người phụ thuộc: họ tên, quan hệ, ngày sinh, MST | cơ bản; MST **BR-03 nhạy cảm** — dữ liệu của bên thứ ba | Giảm trừ gia cảnh thuế TNCN | Nghĩa vụ pháp lý; nhân viên cung cấp thay người phụ thuộc | `emp_dependent` (MST AES-256-GCM) | Trường (MST) | Như hồ sơ (ADR-0015) | HR trong phạm vi; MST cần quyền "Xem dữ liệu nhạy cảm", có nhật ký | Không | Bút danh hoá cùng hồ sơ |
| Liên hệ khẩn cấp: tên, quan hệ, SĐT | cơ bản — dữ liệu của bên thứ ba | Liên lạc khi có sự cố | Lợi ích sống còn / nhân viên cung cấp (pháp chế xác nhận) | `emp_employee` | Đĩa/backup | Như hồ sơ (ADR-0015) | HR, quản lý trong phạm vi, chính nhân viên | Không | Bút danh hoá cùng hồ sơ |
| Học vấn: trình độ, trường, chuyên ngành, năm tốt nghiệp | cơ bản | Quản lý nhân sự | Thực hiện hợp đồng | `emp_education` | Đĩa/backup | Như hồ sơ (ADR-0015) | HR, quản lý trong phạm vi, chính nhân viên | Không | Bút danh hoá cùng hồ sơ |
| Lượt chấm công: thời điểm, IP, toạ độ GPS | **nhạy cảm** (dữ liệu vị trí, pháp chế xác nhận) | Tính công (US-20), chống chấm hộ | Thực hiện hợp đồng (R-02) | `att_punch` | Đĩa/backup | Thời điểm: vĩnh viễn; IP + toạ độ: đề xuất xoá sau khi chốt kỳ công 12 tháng (CONFIRMED (người dùng, 2026-12-09): 12 tháng) | HR chấm công, quản lý trong phạm vi | Không | Job xoá IP/toạ độ |
| Ngày nghỉ việc và lý do nghỉ việc (TASK-023) | cơ bản (lý do có thể nhạy cảm, nhập tự do — HR không ghi thông tin sức khoẻ) | Chấm dứt quan hệ lao động, khoá tài khoản (BR-41) | Thực hiện hợp đồng + nghĩa vụ pháp lý | `emp_employee` | Đĩa/backup | Như hồ sơ (ADR-0015) | HR có quyền sửa hồ sơ, người xem hồ sơ trong phạm vi | Không | Bút danh hoá cùng hồ sơ |
| Quá trình công tác, điều chuyển, đơn từ, nghỉ phép | cơ bản (lý do nghỉ ốm có thể là sức khoẻ = nhạy cảm) | Quản lý lao động, phép, công | Thực hiện hợp đồng | `emp_assignment`, `wf_*`, `lv_*` | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | Người duyệt, HR, quản lý trong phạm vi | Không | Bút danh hoá |
| Tài khoản đăng nhập: tên, mật khẩu băm, lịch sử đăng nhập/IP; phiên (IP, User-Agent); thiết bị đã biết (băm cookie, User-Agent, lần thấy cuối — TASK-023) | cơ bản | Xác thực, bảo mật (SEC-01, SEC-20) | Lợi ích hợp pháp bảo mật hệ thống (pháp chế xác nhận) | `iam_account`, `iam_known_device`, Redis (phiên) | Mật khẩu Argon2id | Tài khoản: vô hiệu khi nghỉ việc; lịch sử đăng nhập 2 năm | Quản trị | Không | Vô hiệu tài khoản; job xoá lịch sử |
| Nhật ký truy cập `audit_log` | cơ bản (chứa id/email người xem/bị xem và `ip_address`) | Bằng chứng tuân thủ (BR-20, NFR-04, SEC-15) | Nghĩa vụ pháp lý | `audit_log` (chỉ thêm) | Đĩa/backup | ≥ 2 năm (BR-20); theo câu 4: vĩnh viễn | Quản trị, kiểm toán nội bộ (`AUDIT_LOGS:VIEW`) | Không | Không xoá qua giao diện |
| Bảng mã tái định danh | như dữ liệu gốc (gồm cả nhạy cảm) | Tra lại danh tính sau bút danh hoá | như dữ liệu gốc | `emp_reidentification` AES-256-GCM khoá riêng | Trường (khoá `APP_REID_KEY`) | Vĩnh viễn | Chỉ "Quản trị dữ liệu", nhập lý do, có nhật ký (SEC-18) | Không | — |
| Biên bản tài sản (người nhận, chữ ký/xác nhận) | cơ bản | Quản lý tài sản (US-37…US-39) | Thực hiện hợp đồng | `ast_handover`, Garage | Đĩa/backup | Vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc (ADR-0015) | HR/hành chính | Không | Bút danh hoá |

## Notes
- Phân loại "cơ bản / nhạy cảm" theo Luật 91/2025/QH15 và Nghị định 356/2025/NĐ-CP là **đánh giá kỹ thuật, không phải tư vấn pháp lý**
  — pháp chế/DPO xác nhận từng dòng. Cột "BR-03 nhạy cảm" là khái niệm của ứng dụng (che trên giao diện, cần quyền riêng).
- Không quản lý sự đồng ý trong hệ thống (câu 5b, rủi ro R-02); cơ sở xử lý chính: hợp đồng lao động + nghĩa vụ pháp lý.
- Xử lý dữ liệu nhạy cảm (tài chính, vị trí) → khả năng phải lập **hồ sơ đánh giá tác động xử lý dữ liệu cá nhân** (Nghị định 356/2025);
  máy chủ đặt ngoài VN → thêm hồ sơ chuyển dữ liệu xuyên biên giới (R-04).
- Quyền của chủ thể dữ liệu: xem (Hồ sơ của tôi — FR-06), yêu cầu sửa (qua HR, BR-21); yêu cầu xoá: không xoá (câu 4), xử lý bằng
  bút danh hoá/hạn chế truy cập — pháp chế xác nhận cách trả lời yêu cầu xoá.
- Môi trường dev/test chỉ dùng dữ liệu giả (data-protection rule); không sao chép dữ liệu thật ra khỏi production.
