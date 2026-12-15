---
id: TASK-023
title: Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-015, TASK-017]
assignee:
branch: feature/TASK-023-doi-mat-khau-quan-ly-phien-canh-bao-dang
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-14 22:20
started: 2026-12-14
done: 2026-12-15
---
# TASK-023 — Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-49 (Đổi mật khẩu và quản lý phiên đăng nhập, `docs/ba/stories/US-49-doi-mat-khau-va-quan-ly-phien-dang-nhap.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-024 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Tự khoá tài khoản khi nghỉ việc.
TASK-024 — Source: US-50 (Tự khoá tài khoản khi nghỉ việc, `docs/ba/stories/US-50-tu-khoa-tai-khoan-khi-nghi-viec.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

**Vấn đề:** chưa có MFA (ADR-0014, R-01) nên người dùng cần tự đổi mật khẩu, xem/đăng xuất phiên, được báo khi đăng nhập từ thiết bị lạ, quản trị thu hồi được mọi phiên của một tài khoản (BR-39, BR-40); và người đã nghỉ việc phải mất quyền truy cập đúng ngày (BR-41).

**Hiện trạng (đã đọc code, 2026-12-14):**
- Phiên: Spring Session Redis (`spring-boot-starter-session-data-redis`, namespace `hrm:session`, cookie `SESSION`, hết hạn 30 phút không hoạt động — `application.yml`, ADR-0004). Kho phiên đang là loại mặc định, **không đánh chỉ mục theo người dùng** (không có `FindByIndexNameSessionRepository`/`@EnableRedisIndexedHttpSession`) → hiện không liệt kê hay thu hồi được phiên của một tài khoản. Spring Boot 4.2.0.
- Đăng nhập: `AuthController.login` → `LoginService.login` (khoá tạm 15 phút sau 5 lần sai, `Account.MAX_FAILED_ATTEMPTS`/`LOCK_DURATION`; chỉ `AccountStatus.ACTIVE` đăng nhập được, còn lại trả `IDENTITY_BAD_CREDENTIALS`, không lộ email có tồn tại). Đăng xuất chỉ huỷ phiên hiện tại.
- Mỗi request: `AccountAccessRefresher` nạp lại quyền; tài khoản không còn active → huỷ phiên, 401. Tức là khoá tài khoản (`Account.disable()`, `AccountStatus.DISABLED`) đã làm phiên cũ hết hiệu lực ở request kế tiếp.
- Mật khẩu: chỉ kiểm độ dài 10–128 (`ActivateRequest` `@Size`); **chưa có** danh sách mật khẩu phổ biến, **chưa có** API đổi mật khẩu.
- Email: gửi đồng bộ qua `JavaMailSender` (`InvitationMailer`, `AdvanceMailer`…). Job định kỳ: `@Scheduled` theo giờ VN (`TransferScheduler` chạy 00:05, `WorkDay.ZONE`), không có ShedLock (một instance backend).
- Nghỉ việc: `EmployeeStatus` có `ACTIVE`/`TERMINATED` với chú thích "Leaving (TERMINATED) is handled in TASK-023", nhưng **chưa có** ngày nghỉ việc, thao tác ghi nhận/huỷ nghỉ việc hay chỗ nào đặt `TERMINATED`. `TASK-058` (P2, todo) định thêm trường ngày nghỉ việc vào hồ sơ — trùng một phần. Hợp đồng có `terminated_on` (chấm dứt hợp đồng) nhưng đó không phải nghỉ việc. Một tài khoản gắn tối đa một hồ sơ (`Employee.accountId`, `EmployeeFacade.profileByAccount`).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — đổi mật khẩu, xem/đăng xuất phiên: chính người dùng đã đăng nhập (phiên của mình). "Thu hồi mọi phiên" của tài khoản X: người có `USERS:UPDATE` trong công ty của X hoặc quản trị hệ thống (như khoá/mở khoá hiện có, `AccountService.loadManaged(id, Action.UPDATE)`), không có quyền → 403. Ghi nhận / huỷ nghỉ việc: người có quyền sửa hồ sơ (`Action.UPDATE` của hồ sơ, `EmployeeService` guard) — Q1.
- [x] Data & validation — mật khẩu mới 10–128 ký tự, không nằm trong danh sách ~10.000 mật khẩu phổ biến (kiểm không phân biệt hoa thường), khác mật khẩu hiện tại; áp cho cả đổi mật khẩu và kích hoạt lời mời (Q6, BR-39). Nghỉ việc: ngày làm việc cuối (bắt buộc, ≥ ngày vào làm), lý do (bắt buộc, ≤ 500 ký tự) — Q1. Cookie thiết bị: 32 byte ngẫu nhiên, DB chỉ lưu SHA-256 (Q9).
- [x] Edge cases — đổi mật khẩu sai mật khẩu hiện tại → không đổi, không huỷ phiên; sai liên tiếp tính vào khoá tạm 5 lần như đăng nhập. Đăng xuất phiên đã hết hạn / không phải của mình → 404. Lần đăng nhập đầu tiên (chưa có thiết bị nào) → không gửi cảnh báo (Q9). Gửi email lỗi → đăng nhập vẫn thành công, ghi log (Q9). Ghi nhận nghỉ việc với ngày đã qua → có hiệu lực ngay ở request kế tiếp. Huỷ nghỉ việc chỉ khi hồ sơ còn `ACTIVE`. Nghỉ việc mà hồ sơ không có tài khoản → chỉ đổi trạng thái hồ sơ. Job chạy lại nhiều lần không đổi kết quả (idempotent).
- [x] Errors — 400 `IDENTITY_WRONG_PASSWORD` (mật khẩu hiện tại sai), 400 `IDENTITY_WEAK_PASSWORD` (kèm lý do: quá ngắn / phổ biến / trùng mật khẩu cũ), 403 `IDENTITY_ACCOUNT_DEACTIVATED` "Tài khoản không còn hiệu lực" chỉ khi mật khẩu đúng (Q4; sai mật khẩu vẫn `IDENTITY_BAD_CREDENTIALS`), 404 phiên không tồn tại, 403 thiếu quyền, 400 `EMPLOYEE_LEAVING_INVALID` (ngày trước ngày vào làm), 409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE` (đã nghỉ). Lỗi theo RFC 9457 như hiện có.
- [x] Numbers — phiên hết hạn 30 phút không hoạt động (giữ ADR-0004); cookie thiết bị 1 năm; danh sách phổ biến ~10.000 dòng (~80 KB, nạp một lần vào bộ nhớ); job khoá chạy 00:05 giờ VN (Q3), dữ liệu cỡ vài trăm nhân sự.
- [x] State — hồ sơ: `ACTIVE` (có thể mang ngày nghỉ việc dự kiến) → `TERMINATED` khi qua hết ngày làm việc cuối; huỷ trước đó → xoá ngày, vẫn `ACTIVE`. Tài khoản: `ACTIVE` → `DISABLED` (lý do nghỉ việc) khi qua hết ngày đó; nhận lại người cũ ngoài phạm vi (Q5: quản trị "Mở khoá" như hiện có, mở khoá xoá luôn ngày khoá dự kiến).
- [x] Integrations — Redis (Spring Session, chuyển sang kho có chỉ mục theo tài khoản), SMTP (email cảnh báo, gửi sau commit qua `@ApplicationModuleListener` như `InvitationMailer`; SMTP lỗi → log). Module `employee` báo `identity` qua sự kiện (không gọi ngược, tránh vòng phụ thuộc vì `employee` đã dùng `identity`).
- [x] Scope — xem "Out of scope". Gộp `TASK-058` (ngày nghỉ việc trên danh sách/chi tiết hồ sơ) vào task này (Q2).

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Ai ghi nhận nghỉ việc, ở đâu? | HR có quyền sửa hồ sơ bấm "Ghi nhận nghỉ việc" ở chi tiết hồ sơ: ngày làm việc cuối + lý do; huỷ được trước ngày đó; hết ngày đó → hồ sơ `TERMINATED`, tài khoản khoá, mọi phiên kết thúc | Tùng Nguyễn / 2026-12-14 |
| Q2 | Gộp TASK-058? | Có — ngày nghỉ việc hiện ở danh sách và chi tiết hồ sơ; đóng TASK-058 | Tùng Nguyễn / 2026-12-14 |
| Q3 | Thời điểm khoá? | Job 00:05 giờ VN ngày hôm sau; đăng nhập/mỗi request cũng kiểm ngày | Tùng Nguyễn / 2026-12-14 |
| Q4 | Thông báo khi người đã nghỉ đăng nhập? | Chỉ khi mật khẩu đúng mới báo "Tài khoản không còn hiệu lực"; sai mật khẩu vẫn lỗi chung | Tùng Nguyễn / 2026-12-14 |
| Q5 | Nhận lại người đã nghỉ? | Ngoài phạm vi; quản trị mở khoá bằng chức năng sẵn có | Tùng Nguyễn / 2026-12-14 |
| Q6 | Danh sách mật khẩu phổ biến? | ~10.000 mật khẩu phổ biến (SecLists, MIT) đóng gói, kiểm offline; áp cho đổi mật khẩu và kích hoạt | Tùng Nguyễn / 2026-12-14 |
| Q7 | Phiên hiển thị gì? | Trình duyệt/HĐH, IP, lúc đăng nhập, hoạt động cuối, "Phiên này"; đăng xuất từng phiên; đổi mật khẩu giữ phiên hiện tại, huỷ phiên khác | Tùng Nguyễn / 2026-12-14 |
| Q8 | Ai được "Thu hồi mọi phiên"? | `USERS:UPDATE` trong công ty của tài khoản + quản trị hệ thống; nút ở danh sách tài khoản, có xác nhận | Tùng Nguyễn / 2026-12-14 |
| Q9 | Cảnh báo thiết bị lạ? | Cookie ngẫu nhiên 1 năm, HttpOnly, lưu băm; lần đăng nhập đầu tiên không gửi; email lỗi không chặn đăng nhập | Tùng Nguyễn / 2026-12-14 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi đang đăng nhập trên 2 thiết bị When tôi đổi mật khẩu với mật khẩu hiện tại đúng và mật khẩu mới "Hoa-sen-2026" Then mật khẩu được đổi và phiên trên thiết bị kia bị đăng xuất
- [x] AC2 — Given tôi đổi mật khẩu When mật khẩu mới là "12345678910" (nằm trong danh sách phổ biến) Then hệ thống từ chối và nêu lý do (negative)
- [x] AC3 — Given tôi đăng nhập thành công từ trình duyệt chưa từng dùng When đăng nhập xong Then tôi nhận email cảnh báo có thời điểm, IP, trình duyệt
- [x] AC4 — Given tôi có 3 phiên đang hoạt động When tôi chọn "Đăng xuất" một phiên Then phiên đó hết hiệu lực ngay ở lần gọi tiếp theo
- [x] AC5 — Given quản trị chọn tài khoản X When bấm "Thu hồi mọi phiên" Then mọi phiên của X hết hiệu lực
- [x] AC6 — Given X có ngày nghỉ việc 30/04 When hết ngày 30/04 Then tài khoản X bị khoá và mọi phiên của X hết hiệu lực
- [x] AC7 — Given tài khoản X đã khoá do nghỉ việc When X đăng nhập Then hệ thống báo tài khoản không còn hiệu lực (negative)
- [x] AC8 — Given HR huỷ quyết định nghỉ việc của X trước 30/04 When hết ngày 30/04 Then tài khoản X không bị khoá
- [x] AC9 — Given tôi đổi mật khẩu When mật khẩu hiện tại nhập sai Then hệ thống trả `IDENTITY_WRONG_PASSWORD`, mật khẩu và các phiên khác giữ nguyên (negative)
- [x] AC10 — Given lời mời kích hoạt When người dùng đặt mật khẩu nằm trong danh sách phổ biến Then hệ thống từ chối với `IDENTITY_WEAK_PASSWORD` (negative)
- [x] AC11 — Given tài khoản vừa kích hoạt chưa có thiết bị nào When đăng nhập lần đầu Then không gửi email cảnh báo và trình duyệt được ghi nhận là thiết bị đã biết
- [x] AC12 — Given người dùng không có `USERS:UPDATE` trong công ty của X When gọi "Thu hồi mọi phiên" của X Then 403 và phiên của X giữ nguyên (negative)
- [x] AC13 — Given tôi xem danh sách phiên When tải trang Then mỗi phiên có trình duyệt, IP, lúc đăng nhập, hoạt động cuối, phiên hiện tại được đánh dấu, và không lộ mã phiên thật
- [x] AC14 — Given X đã được ghi nhận nghỉ việc (ngày làm việc cuối 30/04) When HR xem danh sách hoặc chi tiết hồ sơ Then thấy ngày nghỉ việc của X (gộp TASK-058)
- [x] AC15 — Given HR ghi nhận nghỉ việc When ngày làm việc cuối trước ngày vào làm Then hệ thống từ chối với `EMPLOYEE_LEAVING_INVALID` (negative)
- [x] AC16 — Given hồ sơ X đã ở trạng thái đã nghỉ When HR huỷ nghỉ việc Then hệ thống từ chối với `EMPLOYEE_LEAVING_NOT_CANCELLABLE` (negative)

## Out of scope
- MFA, quên mật khẩu / đặt lại mật khẩu qua email, buộc đổi mật khẩu định kỳ (BR-39 không ép).
- Nhận lại người đã nghỉ (quy trình tái tuyển) — quản trị dùng "Mở khoá" sẵn có (Q5).
- Kiểm mật khẩu đã lộ qua dịch vụ ngoài (HaveIBeenPwned) — chỉ danh sách offline (Q6).
- Quyết toán khi nghỉ việc (thu hồi tài sản, phép, lương) và xuất phiếu lương PDF cho người đã nghỉ (BR-41 ghi chú, module lương sau).
- Giới hạn số phiên đồng thời, xem lịch sử đăng nhập (nhật ký truy cập là TASK-025).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**A. Phiên có chỉ mục theo tài khoản (nền cho AC1, AC4, AC5, AC6, AC13).** Đổi kho Spring Session sang loại có chỉ mục (`spring.session.redis.repository-type: indexed`) để tra phiên theo tài khoản (`FindByIndexNameSessionRepository`, chỉ mục principal = id tài khoản). Lúc đăng nhập ghi vào phiên: IP (đã qua `forward-headers-strategy`), User-Agent, thời điểm đăng nhập. Dịch vụ mới `AccountSessions` (identity): liệt kê phiên của một tài khoản, xoá một phiên, xoá mọi phiên trừ phiên hiện tại, xoá mọi phiên. Ra ngoài chỉ dùng **mã đại diện** = SHA-256 của id phiên (cắt 32 ký tự hex), không bao giờ trả id phiên thật (AC13). Trình duyệt/HĐH tách từ User-Agent bằng vài quy tắc đơn giản (Chrome/Edge/Firefox/Safari; Windows/macOS/iOS/Android/Linux), không thêm thư viện.
- `GET /api/v1/auth/sessions` → danh sách phiên của tôi (`current: true` cho phiên này).
- `DELETE /api/v1/auth/sessions/{handle}` → đăng xuất một phiên của tôi (404 nếu không thấy).
- `POST /api/v1/accounts/{id}/sessions/revoke` → thu hồi mọi phiên của X (`loadManaged(id, Action.UPDATE)` như khoá/mở khoá; ghi nhật ký).

**B. Chính sách mật khẩu + đổi mật khẩu (AC1, AC2, AC9, AC10).** `PasswordPolicy` (identity): 10–128 ký tự, không trùng danh sách phổ biến (tệp `identity/common-passwords.txt` ~10.000 dòng từ SecLists, MIT, nạp một lần, so sánh chữ thường), khác mật khẩu hiện tại → `IDENTITY_WEAK_PASSWORD` kèm `reason` (`TOO_SHORT|TOO_LONG|COMMON|SAME_AS_CURRENT`). `ActivationService` dùng chung policy. `POST /api/v1/auth/password {currentPassword, newPassword}`: kiểm mật khẩu hiện tại (sai → `IDENTITY_WRONG_PASSWORD`, tính vào bộ đếm khoá tạm như đăng nhập), băm mới, `changeSessionId()` cho phiên hiện tại, xoá mọi phiên khác, ghi nhật ký.

**C. Cảnh báo thiết bị lạ (AC3, AC11).** Bảng `identity.known_device (id, account_id, token_hash, user_agent, created_at, last_seen_at)`. Đăng nhập đúng: đọc cookie `HRM_DEVICE` (HttpOnly, Secure ngoài dev, SameSite=Lax, path `/api/v1/auth`, 1 năm); băm khớp thiết bị của tài khoản → cập nhật `last_seen_at`; không khớp → tạo token mới, lưu băm, đặt cookie, và **chỉ khi tài khoản đã có ít nhất 1 thiết bị** thì phát sự kiện `NewDeviceLogin` → `LoginAlertMailer` (`@ApplicationModuleListener`, sau commit) gửi email: thời điểm (giờ VN), IP, trình duyệt; lỗi SMTP → log WARN, không ảnh hưởng đăng nhập.

**D. Nghỉ việc (AC6–AC8, AC14–AC16, gộp TASK-058).**
- Module `employee`: cột `employee.leaving_on DATE NULL`, `employee.leaving_reason VARCHAR(500) NULL`. `PUT /api/v1/employees/{id}/leaving {lastDay, reason}` (ghi/sửa; `lastDay ≥ hireDate` nếu không → `EMPLOYEE_LEAVING_INVALID`), `DELETE /api/v1/employees/{id}/leaving` (huỷ; hồ sơ đã `TERMINATED` → 409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE`). Quyền: guard `Action.UPDATE` như sửa hồ sơ; ghi nhật ký (auditor sẵn có). Phát sự kiện công khai `EmployeeLeavingChanged(accountId, lastDay | null)` khi hồ sơ có tài khoản. Job `LeavingScheduler` 00:05 giờ VN: hồ sơ `ACTIVE` có `leaving_on < hôm nay` → `TERMINATED`. Danh sách + chi tiết hồ sơ trả và hiển thị `leavingOn` (AC14).
- Module `identity`: cột `account.deactivate_after DATE NULL`, `account.disabled_reason VARCHAR(20) NULL` (`LEFT`). Listener `EmployeeLeavingChanged` đặt/xoá `deactivate_after`. `Account.isActiveOn(today)` = `ACTIVE` và (`deactivate_after` null hoặc ≥ hôm nay) — dùng ở `LoginService` và `AccessService.isActive` nên **request kế tiếp sau nửa đêm đã bị chặn** dù job chưa chạy (Q3). Job `AccountDeactivationScheduler` 00:05 giờ VN: tài khoản quá hạn → `disable()` với lý do `LEFT` + xoá mọi phiên. `LoginService`: mật khẩu đúng mà tài khoản đã khoá do nghỉ việc → 403 `IDENTITY_ACCOUNT_DEACTIVATED` (AC7, Q4); sai mật khẩu vẫn `IDENTITY_BAD_CREDENTIALS`. "Mở khoá" xoá `deactivate_after` và `disabled_reason` (Q5). Danh sách tài khoản trả `disabledReason` để hiện "Đã khoá (nghỉ việc)".

**E. Giao diện (React + Ant Design, 4 trạng thái).** Trang mới "Bảo mật tài khoản" (`/me/sessions` — đổi từ `/account/security` khi làm, xem §7, link trong `AccountMenu`): form đổi mật khẩu (hiện tại / mới / nhập lại, báo lý do từ chối) + bảng phiên (Trình duyệt | IP | Đăng nhập | Hoạt động cuối | [Đăng xuất], "Phiên này" không có nút). `AccountsPage`: nút "Thu hồi mọi phiên" (xác nhận) + nhãn "Đã khoá (nghỉ việc)". Chi tiết hồ sơ: nút "Ghi nhận nghỉ việc" (form ngày + lý do), hiển thị ngày nghỉ việc dự kiến/đã nghỉ, nút "Huỷ nghỉ việc"; danh sách hồ sơ thêm cột "Ngày nghỉ việc". i18n vi/en. OpenAPI trước, `kit-run apigen`.

### Alternatives considered
- **Tự lưu bảng `account_session` trong PostgreSQL** song song Redis: kiểm soát hoàn toàn nhưng phải đồng bộ hai nơi, dễ lệch khi phiên hết hạn trong Redis → loại; kho có chỉ mục của Spring Session làm sẵn việc tra theo tài khoản.
- **Đếm "phiên cũ" bằng số phiên bản mật khẩu (`password_version` trong phiên)** thay vì xoá phiên: không cần chỉ mục nhưng không liệt kê/đăng xuất từng phiên được (AC4, AC13) → loại.
- **Identity gọi `EmployeeFacade` để biết ngày nghỉ việc**: tạo vòng phụ thuộc `employee ↔ identity` (employee đã dùng `CallerAccess`) → loại, dùng sự kiện.
- **Kiểm mật khẩu lộ qua HaveIBeenPwned (k-anonymity)**: phụ thuộc dịch vụ ngoài, gửi dữ liệu ra ngoài → loại theo Q6.

### Touches
- Backend `identity`: `AuthController`, `LoginService`, `ActivationService`, `AccessService`, `AccountService`, `AccountController`, `Account`, `IdentityErrorCode`, mới `AccountSessions`, `PasswordPolicy`, `DeviceRecognizer`, `LoginAlertMailer`, `AccountDeactivationScheduler`, `KnownDevice`; resource `common-passwords.txt`.
- Backend `employee`: `Employee`, `EmployeeService` (+ DTO danh sách/chi tiết), controller hồ sơ, mới `LeavingScheduler`, sự kiện công khai `EmployeeLeavingChanged`, mã lỗi.
- DB (Flyway): `identity.known_device`, `account.deactivate_after`, `account.disabled_reason`, `employee.leaving_on`, `employee.leaving_reason`.
- Cấu hình: `application.yml` (`spring.session.redis.repository-type: indexed`, cron 2 job), `.env.example` nếu thêm biến.
- API: `docs/api/openapi.yaml` (4 endpoint identity, 2 endpoint employee, trường mới), `frontend/src/shared/api/schema.d.ts` sinh lại.
- Frontend: `features/identity` (trang bảo mật, hooks), `features/access/AccountsPage`, `features/employee` (`EmployeePage`/`EmployeeDetails`/`EmployeesPage`), router, i18n.
- Người phụ thuộc: mọi request đã đăng nhập (đổi kho phiên), mọi `*IntegrationTest` (đăng nhập qua phiên Redis), `DevSeed` (không đổi dữ liệu).

### Risks
- **Đổi kho phiên sang indexed**: phiên đang mở trước khi deploy có thể mất (người dùng đăng nhập lại một lần) — chấp nhận, ghi trong PR. Kho indexed cần Redis keyspace notifications để dọn chỉ mục khi phiên hết hạn; Spring Session tự bật `notify-keyspace-events` (nếu Redis chặn lệnh CONFIG → lỗi khi khởi động, phát hiện ngay ở `kit-run up` và test tích hợp). Rollback: bỏ cấu hình indexed.
- **Hiệu năng**: thêm 1 truy vấn thiết bị lúc đăng nhập; `isActive` thêm so sánh ngày (cùng truy vấn hiện có) → không đáng kể.
- **Khoá nhầm người**: chỉ khoá khi `deactivate_after < hôm nay` (giờ VN) và job idempotent; test biên đúng ngày 30/04 23:59 vs 01/05 00:00.
- **Email cảnh báo bị lạm dụng/làm phiền**: chỉ gửi khi đăng nhập đúng mật khẩu từ thiết bị mới; không gửi lần đầu.
- **Lộ id phiên**: chỉ trả mã băm; test khẳng định (AC13).

### Slices
1. Chính sách mật khẩu + đổi mật khẩu (AC2, AC9, AC10) — backend + tests (~400).
2. Kho phiên có chỉ mục + `AccountSessions` + liệt kê / đăng xuất phiên / thu hồi mọi phiên + đổi mật khẩu huỷ phiên khác (AC1, AC4, AC5, AC12, AC13) — backend + tests (~500).
3. Thiết bị lạ + email cảnh báo (AC3, AC11) — migration, backend + tests (~400).
4. Nghỉ việc phía employee: cột, API ghi/huỷ, job, sự kiện, danh sách/chi tiết (AC14, AC15, AC16) — backend + tests (~500).
5. Nghỉ việc phía identity: hạn khoá, job, chặn đăng nhập/request, mở khoá (AC6, AC7, AC8) — backend + tests (~400).
6. OpenAPI + apigen + giao diện bảo mật tài khoản (đổi mật khẩu, phiên) + tests (~500).
7. Giao diện thu hồi phiên, nhãn nghỉ việc, ghi nhận/huỷ nghỉ việc, cột ngày nghỉ việc + tests (~500).
8. Tài liệu (module docs identity/employee, data model, threat model, BR/RTM, đóng TASK-058), review, verify.
Tổng ước tính ~3.200 dòng (dưới ngân sách M 6.000).

## 4. Test plan
<!-- Link docs/qa/TASK-023.md (create: .agent/scripts/kit-new testplan TASK-023) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-023.md`

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1 — `PasswordPolicy` + danh sách phổ biến, `POST /auth/password`, kích hoạt dùng chung policy (cp-2).
2. Slice 2 — kho phiên indexed (`spring.session.data.redis.*`), `AccountSessions`, liệt kê/đăng xuất phiên, thu hồi mọi phiên (cp-3).
3. Slice 3 — `HRM_DEVICE`, `iam_known_device`, `DeviceRecognizer`, `NewDeviceLogin` → `LoginAlertMailer` (cp-4).
4. Slice 4–5 — nghỉ việc phía employee (cột, API, `LeavingScheduler`, danh sách/chi tiết) + khoá phía identity (`deactivate_after`,
   `disabled_reason`, `isActiveOn`, `AccountDeactivationScheduler`, 403 `ACCOUNT_DEACTIVATED`, mở khoá xoá hạn); OpenAPI + apigen (cp-5).
5. Slice 6–7 — trang "Bảo mật tài khoản" `/me/sessions`, thu hồi phiên + nhãn nghỉ việc ở danh sách tài khoản, ghi nhận/huỷ nghỉ việc
   và cột ngày nghỉ việc (cp-6, cp-7).
6. Slice 8 — tài liệu, sửa lỗi review (transaction của job khoá), verify.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Đã làm (BR-39, BR-40, BR-41; US-49, US-50; gộp TASK-024, TASK-058):**
- Mật khẩu: 10–128 ký tự, chặn ~10.000 mật khẩu phổ biến (SecLists, MIT — `identity/common-passwords.txt` + NOTICE), khác mật khẩu
  hiện tại; áp cho kích hoạt và `POST /auth/password`. Đổi mật khẩu giữ phiên này (id mới) và đăng xuất mọi phiên khác.
- Phiên: Spring Session Redis có chỉ mục (sửa luôn tên property cũ `spring.session.redis.*` bị bỏ qua → `spring.session.data.redis.*`);
  `GET /auth/sessions`, `DELETE /auth/sessions/{handle}` (handle = SHA-256, không lộ id phiên), `POST /accounts/{id}/sessions/revoke`.
- Thiết bị lạ: cookie `HRM_DEVICE` + bảng `iam_known_device` (lưu băm); email cảnh báo (thời điểm giờ VN, IP, trình duyệt), không gửi
  lần đầu, lỗi SMTP không chặn đăng nhập.
- Nghỉ việc: `PUT`/`DELETE /employees/{id}/leaving`, cột `leaving_on`/`leaving_reason`, `leavingOn` ở danh sách và chi tiết; job 00:05
  chuyển hồ sơ `TERMINATED`; tài khoản bị chặn từ 00:00 ngày hôm sau (đăng nhập + mỗi request) và job 00:05 khoá (`LEFT`) + xoá phiên;
  đăng nhập đúng mật khẩu → 403 `IDENTITY_ACCOUNT_DEACTIVATED`; mở khoá xoá hạn khoá.
- UI: trang "Bảo mật tài khoản" (đổi mật khẩu + phiên), menu tài khoản có link; danh sách tài khoản có "Thu hồi mọi phiên" (xác nhận)
  và nhãn "Đã khoá (nghỉ việc)"; hồ sơ có "Ghi nhận / Đổi / Huỷ nghỉ việc" và cột "Ngày nghỉ việc"; trang kích hoạt báo mật khẩu quá phổ biến.

**Khác với kế hoạch (§3):**
- employee báo identity bằng gọi `IdentityFacade.scheduleDeactivation` trong cùng transaction thay vì sự kiện `EmployeeLeavingChanged`:
  employee vốn được phép dùng identity (không vòng phụ thuộc) và ghi đồng thời cả hai phía (không có khoảng lệch của outbox).
- URL trang là `/me/sessions` thay vì `/account/security`: quy tắc URL của dự án chỉ dùng từ của API (`paths.test.ts`).
- `EMPLOYEE_LEAVING_INVALID` trả 422 (lỗi nghiệp vụ của module employee đều là 422), không phải 400.
- Ghi nhận/đổi nghỉ việc khi hồ sơ đã `TERMINATED` cũng trả 409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE`.

**Kiểm chứng:** `kit-run testcov` (backend `mvn verify`: unit + Failsafe `*IntegrationTest` + JaCoCo; frontend vitest + c8), `kit-run lint`
(Checkstyle, PMD, ESLint), `kit-run api` (Spectral). Test mới: `PasswordPolicyTest`, `PasswordChangeIntegrationTest`,
`SessionManagementIntegrationTest`, `LoginAlertIntegrationTest`, `AccountDeactivationIntegrationTest`, `EmployeeLeavingIntegrationTest`,
`SecurityPage.test.tsx`, `AccountsPage.test.tsx`, `EmployeeLeaving.test.tsx` — ca kiểm thử `docs/qa/TASK-023.md` TC-01…TC-25.

**Docs impact:**
| Doc | Thay đổi |
|---|---|
| Module doc | `docs/modules/identity.md` (đổi mật khẩu, phiên, thiết bị lạ, khoá khi nghỉ việc), `docs/modules/employee.md` (nghỉ việc) |
| Data model | `docs/architecture/data-model.md` (`iam_known_device`, `iam_account.deactivate_after/disabled_reason`, `emp_employee.leaving_*`) |
| API contract | `docs/api/openapi.yaml` (6 endpoint mới, trường mới), `frontend/src/shared/api/schema.d.ts` sinh lại |
| Security / PII | `docs/security/THREAT-MODEL.md` (T-01, T-02, T-20, T-21, SEC-20), `docs/security/PII-REGISTER.md` |
| BA / RTM | `docs/ba/RTM.md` (FR-59…FR-62 done); TASK-058 đóng (gộp) |
| Glossary | n/a — không thêm thuật ngữ nghiệp vụ mới ("nghỉ việc", "phiên" đã có) |
| Architecture / ADR | n/a — dùng lại Spring Session (ADR-0004), outbox/email (ADR-0005); không có quyết định toàn dự án mới |
| Lessons | `.agent/memory/LESSONS.md` (2 dòng) |

**Việc còn lại (ngoài AC, ghi để lập task sau):** email báo khi đổi mật khẩu (SEC-20); tài khoản được gắn vào hồ sơ **sau** khi đã ghi nhận
nghỉ việc chưa tự nhận hạn khoá (HR ghi nhận lại là đủ). Phiên đang mở trước khi deploy có thể phải đăng nhập lại một lần (đổi namespace/kho phiên).

## Risks / rollback notes

## Progress log
- 2026-12-15 09:42 — finished, PR to develop
- 2026-12-15 09:36 — checkpoint cp-11: Record re-review
- 2026-12-15 09:36 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — re-review of cp-10 (log wording only) — by agent self-review [code c848a2bf9773]
- 2026-12-15 09:34 — checkpoint cp-10: Reword password-change log line (gitleaks false positive in test reports)
- 2026-12-15 09:18 — checkpoint cp-9: Record code review
- 2026-12-15 09:16 — Review: BLOCKER 0 · MAJOR 1 fixed (AccountDeactivationScheduler: self-invocation bypassed @Transactional, now TransactionTemplate + test on scheduledRun) · MINOR 2 → follow-up (password-change e-mail SEC-20; lock date for an account linked after leaving is recorded) — by agent self-review [code 82142910b787]
- 2026-12-15 09:15 — checkpoint cp-8: Slice 8: docs, review fix (scheduler transaction), close TASK-058
- 2026-12-15 09:05 — checkpoint cp-7: Slice 7: record/cancel leaving UI, leaving date column, page URL /me/sessions
- 2026-12-15 08:58 — checkpoint cp-6: Slice 6-7a: account security page (change password, sessions), revoke sessions + left label on accounts
- 2026-12-15 08:57 — checkpoint cp-6: Slice 6-7a: account security page (change password, sessions), revoke sessions + left label on accounts
- 2026-12-15 08:53 — checkpoint cp-5: Slices 4-5: employee leaving (record/cancel, job, list/detail), account lock after last day, OpenAPI + apigen
- 2026-12-15 08:47 — checkpoint cp-4: Slice 3: new-device alert (HRM_DEVICE cookie, iam_known_device, LoginAlertMailer)
- 2026-12-14 22:31 — checkpoint cp-3: Slice 2: indexed sessions, list/end own sessions, admin revoke all, password change ends other sessions
- 2026-12-14 22:25 — checkpoint cp-2: Slice 1: password policy (common list), change password API, activation policy
- 2026-12-14 22:20 — Plan approved by Tùng Nguyễn
- 2026-12-14 22:14 — checkpoint cp-1: Plan TASK-023: facts, clarifications Q1-Q9, ACs 1-16, solution, test plan
- 2026-12-14 22:08 — started on feature/TASK-023-doi-mat-khau-quan-ly-phien-canh-bao-dang (base: develop @ aafc8de)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
