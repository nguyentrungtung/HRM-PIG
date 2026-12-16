---
task: TASK-078
title: Email đổi mật khẩu và hạn khoá nghỉ việc
change: 
updated: 2026-12-16
---
# Test cases — TASK-078 Email đổi mật khẩu và hạn khoá nghỉ việc

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — Given tài khoản X đang hoạt động When X đổi mật khẩu thành công Then hệ thống xếp hàng gửi email thông báo đổi mật khẩu tới email của X | positive | integration | Tài khoản X đang hoạt động, đăng nhập với mật khẩu hiện tại | Gọi `POST /api/v1/auth/password` với mật khẩu hiện tại đúng và mật khẩu mới hợp lệ; đổi sai mật khẩu không gửi | 204; `JavaMailSender` nhận đúng 1 email gửi tới email của X có chủ đề đổi mật khẩu, thời điểm giờ VN và link `/me/sessions`; đổi sai không gửi email | `backend/src/test/java/vn/hrmpig/identity/PasswordChangeIntegrationTest.java::changePasswordSendsAlertEmail` | pass |
| TC-02 | AC2 — Given máy chủ SMTP tạm lỗi When X đổi mật khẩu thành công Then thao tác đổi mật khẩu vẫn thành công và ghi log lỗi gửi email (negative) | resilience | integration | `JavaMailSender.send` ném `MailSendException` | Gọi `POST /api/v1/auth/password` hợp lệ | 204; đăng nhập được bằng mật khẩu mới; log có cảnh báo `password change alert not sent` | `backend/src/test/java/vn/hrmpig/identity/PasswordChangeIntegrationTest.java::mailFailureDoesNotBlockPasswordChange` | pass |
| TC-03 | AC3 — Given hồ sơ nhân viên Y đã ghi nhận ngày nghỉ việc dự kiến 30/04 When quản trị tạo hoặc liên kết tài khoản vào Y Then tài khoản nhận hạn khoá tương ứng hết ngày 30/04 theo BR-41 | positive | integration | Hồ sơ Y đang `ACTIVE`, chưa có tài khoản, đã ghi nhận `leavingOn = today + 1` | Tạo tài khoản cho email của Y qua `POST /api/v1/companies/{id}/accounts`, kích hoạt; chạy `applyDue(lastDay)` và `applyDue(lastDay.plusDays(1))` | Tài khoản nhận `deactivateAfter = lastDay`, hồ sơ liên kết `accountId`; trước hết ngày vẫn `ACTIVE`, qua hết ngày `lastDay` tài khoản bị khoá (`DISABLED`, `LEFT`) | `backend/src/test/java/vn/hrmpig/identity/AccountDeactivationIntegrationTest.java::creatingAccountForLeavingEmployeeSchedulesDeactivation` | pass |
| TC-04 | AC4 — Given hồ sơ nhân viên Z đã ở trạng thái đã nghỉ việc When quản trị tạo hoặc liên kết tài khoản hoạt động vào Z Then hệ thống từ chối hoặc khoá ngay theo BR-41 (negative) | negative | integration | (a) Hồ sơ Z đã `TERMINATED`; (b) hồ sơ Z2 `ACTIVE` nhưng `leavingOn = today.minusDays(1)` (chưa chạy job); (c) hồ sơ Z `TERMINATED` chưa liên kết sửa email khớp tài khoản đang hoạt động | (a), (b) Gọi `POST /api/v1/companies/{id}/accounts` với email Z/Z2; (c) Gọi `PUT /api/v1/employees/{Z}` với email tài khoản đang hoạt động | (a), (b) Từ chối `422 IDENTITY_EMPLOYEE_LEFT`, không tạo tài khoản, không gửi email mời; (c) Từ chối `409 EMPLOYEE_LEAVING_NOT_CANCELLABLE`, không liên kết | `backend/src/test/java/vn/hrmpig/identity/AccountDeactivationIntegrationTest.java::rejectsAccountForTerminatedOrPastLeavingEmployee` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** `leavingOn == today` (vẫn tạo được và dùng được hết hôm nay) vs `leavingOn == today.minusDays(1)` (bị chặn ngay dù job chưa chạy).
- [x] **Validation (Negative):** Đổi mật khẩu sai không phát email thông báo; tạo tài khoản cho nhân viên đã nghỉ trả 422 `IDENTITY_EMPLOYEE_LEFT`.
- [x] **Security & Authorization:** Yêu cầu `USERS:CREATE` khi tạo tài khoản, `EMPLOYEES:UPDATE` khi cập nhật hồ sơ, truy vấn SPI vượt RLS theo phạm vi tập đoàn tránh lọt hồ sơ ở công ty khác.
- [x] **State & Business Rules:** Tài khoản liên kết sau khi ghi nhận nghỉ việc vẫn tuân thủ `BR-41`; tài khoản đang `PENDING` quá hạn nghỉ không thể kích hoạt.
- [x] **Concurrency & Idempotency:** Nhánh bất đồng bộ `AccountLinker.on(AccountCreated)` kiểm tra lại trạng thái nghỉ việc sau commit và khoá ngay nếu có race.
- [x] **External Failures:** `MailSendException` khi gửi email đổi mật khẩu không làm fail transaction đổi mật khẩu.

## Run
- `env -C /Users/tungnt/Desktop/Project/HRM-TASK-078 .agent/scripts/kit-run testcov`
