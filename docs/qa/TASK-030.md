---
task: TASK-030
title: Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ
change: 
updated: 2026-12-16
---
# Test cases — TASK-030 Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC15.1 — Given tôi uỷ quyền cho Y từ 10/03 đến 14/03 When ngày 11/03 một đơn tới lượt tôi Then đơn giao cho Y và Y nhận thông báo | positive | integration | X có quyền duyệt, Y là nhân viên đang làm có tài khoản cùng công ty | X tạo uỷ quyền cho Y 10/03–14/03; ngày 11/03 nhân viên gửi đơn tới lượt X | Bước 1 giao cho Y kèm nguồn từ X; Y nhận thông báo in-app + email; Y duyệt thành công | | pending |
| TC-02 | AC15.1 — Đơn nhiều bước mở bước kế đúng khoảng uỷ quyền; đơn ngoài khoảng vẫn giao cho X | state | integration | Luồng 2 bước (bước 1 của A, bước 2 của X); X uỷ quyền cho Y 10/03–14/03 | Đơn gửi ngày 09/03 ở bước 1; ngày 11/03 A duyệt sang bước 2; đơn khác gửi ngày 15/03 | Bước 2 mở ngày 11/03 giao cho Y; đơn ngày 15/03 giao cho X | | pending |
| TC-03 | AC15.2 — Given Y đang nhận uỷ quyền từ tôi When Y uỷ quyền tiếp cho Z Then hệ thống từ chối uỷ quyền chuỗi (negative) | negative | integration | X đã uỷ quyền cho Y (10/03–14/03); Y chưa uỷ quyền | Y tạo uỷ quyền cho Z cùng/giao ngày; ngược lại Y đã uỷ quyền cho Z thì X tạo uỷ quyền cho Y | Cả hai chiều đều trả 422 `WORKFLOW_DELEGATION_CHAIN`, không tạo bản ghi | | pending |
| TC-04 | US-15 — Biên & validation uỷ quyền: tự uỷ quyền, ngày ngược, ngày quá khứ, chồng ngày, người nhận nghỉ việc/công ty khác | boundary | integration | X có uỷ quyền ACTIVE 10/03–14/03 | Tạo tự uỷ quyền, `toDate < fromDate`, `toDate < today`, 12/03–16/03 chồng ngày, người nhận INACTIVE/khác công ty | 422 `WORKFLOW_DELEGATION_SELF` / `PAST_DATE` / `INVALID_DELEGATE`; 400 validation; 409 `WORKFLOW_DELEGATION_OVERLAP` | | pending |
| TC-05 | US-15 — Thu hồi uỷ quyền sớm và chặn thu hồi lại | state | integration | Uỷ quyền ACTIVE 10/03–14/03 | POST `/delegations/{id}/revoke` rồi gửi đơn mới; POST revoke lần 2 | Lần 1 `200 REVOKED`, đơn mới giao lại cho X; lần 2 trả `409 WORKFLOW_DELEGATION_ALREADY_REVOKED` | | pending |
| TC-06 | US-15 — Bảo mật & biên người gửi trùng Y; Y không có `REQUESTS:APPROVE` vẫn mở được hộp chờ duyệt khi nhận uỷ quyền | security | integration | Y có hoặc không có role `REQUESTS:APPROVE`; nhân viên K không có quyền và không nhận uỷ quyền | Y tự gửi đơn trong lúc nhận uỷ quyền từ X; Y & K gọi `pending-approval` | Y không tự duyệt đơn của mình (leo cấp/HR); Y xem được đơn giao cho mình; K vẫn nhận 403 | | pending |
| TC-07 | US-15 — Đồng thời: 2 request tạo chồng ngày hoặc chuỗi X→Y và Y→Z cùng lúc | concurrency | integration | Công ty hợp lệ | 2 luồng chạy song song tạo chồng ngày / chuỗi | Chỉ 1 request thành công (201), request còn lại trả 409 hoặc 422 | | pending |
| TC-08 | US-15 — Tách dữ liệu công ty (RLS) trên danh sách và thu hồi uỷ quyền | security | integration | Hai công ty A và B | Người dùng công ty B gọi GET/POST revoke uỷ quyền công ty A | Trả 404 hoặc danh sách rỗng | | pending |
| TC-09 | AC16.1 — Given công ty đặt N = 8 giờ When một đơn chờ ở bước của tôi quá 8 giờ Then tôi nhận nhắc qua email và trong ứng dụng | positive | integration | Công ty cấu hình `approvalReminderHours = 8`; đơn đang PENDING có `opened_at` cách đây > 8 giờ | Chạy `ApprovalReminderScheduler.scheduledRun()` | Bước có `reminded_at != null`; người duyệt hiện tại (kể cả Y được uỷ quyền) nhận thông báo in-app + email | | pending |
| TC-10 | AC16.1 — Đơn nhiều bước nhắc đúng bước hiện tại theo `opened_at` của bước đó | state | integration | Luồng 2 bước, N = 8 giờ | Bước 1 duyệt sau 1 giờ; bước 2 mở quá 8 giờ | Chạy scheduler chỉ nhắc người duyệt bước 2 | | pending |
| TC-11 | AC16.2 — Given đơn đã được duyệt trước mốc 8 giờ When tới mốc 8 giờ Then không có nhắc nào được gửi (negative) | negative | integration | Đơn đã APPROVED / REJECTED / CANCELLED trước mốc 8 giờ | Quay clock qua mốc 8 giờ và gọi `scheduledRun()` | Không tạo thông báo và không gửi email nhắc | | pending |
| TC-12 | US-16 — Idempotency: chạy scheduler nhiều lần trên cùng bước đã quá hạn | concurrency | integration | Bước đã quá 8 giờ | Gọi `scheduledRun()` 2 lần liên tiếp | Lần 1 gửi 1 nhắc; lần 2 không gửi nhắc trùng | | pending |
| TC-13 | US-16 — Cấu hình N giờ nhắc duyệt: biên 1, 168, ngoài biên 0 / 169 và phân quyền | boundary | integration | HR có `REQUEST_TYPES:UPDATE` và nhân viên không có quyền | PUT `/companies/{id}/workflow-settings` với 1, 168, 0, 169 và bằng tài khoản nhân viên | 1 & 168 trả 200; 0 & 169 trả 400; nhân viên trả 403 | | pending |
| TC-14 | AC1 — Given tôi chọn người nhận là phòng Kinh doanh When tôi đăng thông báo Then mọi nhân viên phòng Kinh doanh thấy thông báo trong ứng dụng và nhận email | positive | integration | Phòng Kinh doanh (có đơn vị con) có 2 nhân viên đang làm có tài khoản; phòng Kế toán có 1 nhân viên | HR gọi POST `/announcements` chọn `targetType=UNIT`, phòng Kinh doanh; nhân viên Kinh doanh mở chi tiết | Cả 2 nhân viên phòng Kinh doanh thấy thông báo, nhận email, đánh dấu đã đọc thành công; tỉ lệ đã đọc HR = 1/2 rồi 2/2 | | pending |
| TC-15 | US-17 — Đăng thông báo toàn công ty (`COMPANY`), bỏ qua nhân viên đã nghỉ việc | positive | integration | Công ty có nhân viên ACTIVE và INACTIVE | HR đăng thông báo `targetType=COMPANY` | Chỉ nhân viên ACTIVE có tài khoản nhận thông báo & email | | pending |
| TC-16 | AC2 — Given máy chủ email tạm lỗi When tôi đăng thông báo Then thông báo trong ứng dụng vẫn hiển thị và email được gửi lại tự động (negative) | negative | integration | Mock `JavaMailSender` ném `MailSendException` ở lần gửi đầu | HR đăng thông báo; kiểm tra in-app ngay; bỏ lỗi mock và chạy retry outbox; thử ca lỗi ở người thứ 2 | POST trả 201, thông báo in-app hiển thị ngay; outbox retry gửi đủ email còn thiếu và không gửi trùng người đã nhận | | pending |
| TC-17 | AC3 — Given tôi là nhân viên phòng Kế toán When phòng Kinh doanh nhận thông báo Then tôi không thấy thông báo đó (negative) | security | integration | Thông báo gửi riêng phòng Kinh doanh kèm file đính kèm | Nhân viên phòng Kế toán gọi GET danh sách, GET `/announcements/{id}`, GET đính kèm | Danh sách không có thông báo; GET chi tiết và tải đính kèm trả 403 | | pending |
| TC-18 | US-17 — Bảo mật: không có `ANNOUNCEMENTS:CREATE`, HR giới hạn đơn vị đăng ngoài phạm vi, và cách ly công ty (RLS) | security | integration | Nhân viên thường, HR scope UNIT, HR công ty B | Đăng thông báo trái quyền / ngoài đơn vị; đọc thông báo công ty A từ công ty B | 403 cho trái quyền/ngoài đơn vị; 404 khi vượt công ty | | pending |
| TC-19 | US-17 — Validation nội dung, XSS `HtmlSanitizer`, và giới hạn/định dạng/virus đính kèm | negative | integration | HR có quyền đăng | Tiêu đề rỗng / > 200 ký tự, `<script>alert(1)</script>`, 6 đính kèm, file giả đuôi/EICAR | 400 / 422 (`NTF_TOO_MANY_ATTACHMENTS`, `DOC_*`); thẻ `<script>` bị loại bỏ khi lưu | | pending |
| TC-20 | BR-19 — Thông báo đơn từ (`RequestSubmitted`, `RequestDecided`) + đọc / đọc tất cả cập nhật `unreadCount` | positive | integration | Luồng 2 bước gửi, duyệt bước 1, duyệt cuối, từ chối | Gửi đơn, duyệt bước 1, duyệt cuối, từ chối đơn khác; gọi `unread-count`, `read`, `read-all` | Người duyệt bước 1, bước 2, người gửi nhận đủ in-app + email; `unreadCount` giảm về 0 sau `read-all` | | pending |
| TC-21 | UI US-15 — Trang Uỷ quyền duyệt: đủ 4 trạng thái, tạo, báo lỗi chuỗi/chồng ngày, thu hồi có xác nhận, chống bấm đúp | positive | component | MSW mock API delegations & employees | Render `DelegationsPage`, tạo hợp lệ, kiểm lỗi 422, thu hồi qua `useConfirm`, click đúp | Hiển thị đủ trạng thái; gửi 1 request khi click đúp; toast thành công | | pending |
| TC-22 | UI US-16 — Cấu hình N giờ nhắc duyệt trên `RequestTypesPage` | positive | component | MSW mock `workflow-settings` | Sửa N = 8 và lưu; thử giá trị ngoài 1–168 | Validate 1–168; PUT gọi đúng payload; hiện toast thành công | | pending |
| TC-23 | UI US-17 — `NotificationBell` trên header: badge chưa đọc, popover danh sách, đánh dấu đã đọc & đọc tất cả | positive | component | MSW mock `notifications` & `unread-count` | Mở popover chuông, bấm 1 mục, bấm Đọc tất cả | Badge cập nhật đúng tại chỗ | | pending |
| TC-24 | UI US-17 — `AnnouncementsPage` & `AnnouncementDetailPage`: HR đăng rich text + chọn phòng + đính kèm + xem tỉ lệ đọc; nhân viên chỉ xem | positive | component | MSW với tài khoản HR và nhân viên | HR mở form đăng, nhập tiêu đề/nội dung/đơn vị/đính kèm; nhân viên mở chi tiết | HR thấy nút Đăng & tỉ lệ đã đọc; nhân viên không thấy nút Đăng, mở chi tiết thấy nội dung & đính kèm | | pending |
| TC-25 | Kiến trúc & Routes & Error map — `ModularityTest`, `paths.test.ts`, `depcruise`, map mã lỗi frontend | positive | unit | Toàn bộ codebase | Chạy test kiến trúc, route paths và unit test map lỗi | Tất cả pass, không vi phạm biên module và URL | | pending |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Khoảng ngày uỷ quyền `fromDate == toDate`, `toDate == today`, `approvalReminderHours` biên 1 và 168 (ngoài biên 0, 169), tiêu đề thông báo 1–200 ký tự, tối đa 5 file đính kèm ≤ 20 MB.
- [x] **Validation (Negative):** Tự uỷ quyền, ngày đảo ngược, ngày quá khứ, chồng ngày (409), uỷ quyền chuỗi 2 chiều (422), người nhận nghỉ việc/khác công ty, tiêu đề rỗng, `<script>` bị lọc bởi `HtmlSanitizer`.
- [x] **Security & Authorization:** 401/403, nhân viên không có quyền duyệt & không nhận uỷ quyền bị 403 trên `pending-approval`, nhân viên phòng Kế toán bị 403 trên thông báo & đính kèm phòng Kinh doanh, HR giới hạn đơn vị bị 403 khi chọn đơn vị ngoài phạm vi, cách ly công ty (RLS 404).
- [x] **State & Business Rules:** Thu hồi uỷ quyền lần 2 (409), bước mở trong khoảng uỷ quyền mới áp uỷ quyền, người được uỷ quyền trùng người gửi không tự duyệt, đơn duyệt trước mốc N giờ không bị nhắc.
- [x] **Concurrency & Idempotency:** 2 luồng tạo uỷ quyền chồng ngày/chuỗi đồng thời dưới `lockCompany` + GiST; `ApprovalReminderScheduler` chạy lặp không nhắc trùng; đánh dấu đã đọc lặp lại idempotent.
- [x] **External Failures:** Mock `JavaMailSender` lỗi khi đăng thông báo / gửi nhắc → thông báo in-app vẫn lưu & hiển thị ngay, `OutboxRetryConfig` tự gửi lại email chưa gửi (`email_sent_at == null`).

## Run
`.agent/scripts/kit-run testcov` (bao gồm `ModularityTest`, `DelegationIntegrationTest`, `ApprovalReminderIntegrationTest`, `NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `paths.test.ts`, `workflow` & `notification` Vitest suites).
