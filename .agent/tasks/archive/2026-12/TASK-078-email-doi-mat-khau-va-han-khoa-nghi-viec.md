---
id: TASK-078
title: Email đổi mật khẩu và hạn khoá nghỉ việc
status: done
type: feature
priority: P2
tags: []
size: S
template: 4
goal_ref: G6
change: 
depends_on: []
assignee:
branch: feature/TASK-078-email-doi-mat-khau-va-han-khoa-nghi-viec
worktree: ../HRM-TASK-078
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done: 2026-12-16
---
# TASK-078 — Email đổi mật khẩu và hạn khoá nghỉ việc
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS, shows the plan and asks
     "Approve this plan?"; on the human's yes it runs `kit-task plan-ok --by <name>` and the human Allows it (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Hoàn thiện 2 phần tồn đọng sau `TASK-023` (đã ghi trong `.agent/memory/STATE.md` và `docs/security/THREAT-MODEL.md` `SEC-20`):
1. Gửi email thông báo cho người dùng khi đổi mật khẩu thành công (thực hiện ngoài transaction qua `jobs:email` / notification, lỗi gửi email không làm fail thao tác đổi mật khẩu).
2. Khi tạo hoặc gán tài khoản liên kết vào một hồ sơ nhân viên đã có ngày nghỉ việc (dự kiến hoặc đã qua ngày nghỉ), tự đồng bộ đặt hạn khoá tài khoản (`deactivate_after`) hoặc từ chối kích hoạt nếu hồ sơ đã nghỉ việc theo `BR-41`.

Source: `STATE.md` ("Lập task sau TASK-023", 2026-12-15); SEC-20 (`docs/security/THREAT-MODEL.md`); US-49 (`docs/ba/stories/US-49-doi-mat-khau-va-quan-ly-phien-dang-nhap.md`), US-50 (`docs/ba/stories/US-50-tu-khoa-tai-khoan-khi-nghi-viec.md`), UC-30 (`docs/ba/use-cases/UC-30-bao-mat-tai-khoan-va-phien-dang-nhap.md`), BR-39, BR-41, FR-59, FR-62 (`docs/ba/REQUIREMENTS.md`).

**Hiện trạng (đã đọc code, 2026-12-16):**
- Đổi mật khẩu (`backend/src/main/java/vn/hrmpig/identity/internal/service/PasswordService.java`): kiểm tra mật khẩu hiện tại, `PasswordPolicy`, gọi `Account.changePassword` và ghi log, **chưa** phát sự kiện để gửi email thông báo.
- Cảnh báo email ở `identity` (`LoginAlertMailer`, `NewDeviceLogin`, `InvitationMailer`): dùng `@ApplicationModuleListener` (outbox sau commit) + `JavaMailSender` + `InvitationMailer.MailProperties`; riêng `LoginAlertMailer` bắt `MailException` ghi `log.warn` để không làm lỗi thao tác chính. `identity` không được phụ thuộc `notification` (`.agent/rules/project/modules.md`).
- Khoá tài khoản nghỉ việc (`Account`, `AccountDeactivationScheduler`, `IdentityFacade` / `IdentityFacadeImpl`, `EmployeeService`, `LeavingScheduler`): `EmployeeService.recordLeaving` gọi `IdentityFacade.scheduleDeactivation(accountId, leavingOn)` khi `accountId != null`; `Account.isActiveOn(today)` và `AccountDeactivationScheduler` khoá với lý do `Account.LEFT` sau `deactivateAfter` (giờ VN `Dates.today`).
- Liên kết tài khoản ↔ hồ sơ (`AccountService`, `AccountLinker`, `Employee`, `EmployeeRepository`): `AccountService.inviteAccount` chưa kiểm trạng thái nghỉ việc của hồ sơ; `AccountLinker.on(AccountCreated)` và `AccountLinker.link(Employee)` gán `accountId` nhưng chưa kiểm `TERMINATED`/`leavingOn < today` và chưa gọi `IdentityFacade.scheduleDeactivation` khi hồ sơ đã có `leavingOn`. `identity` không phụ thuộc `employee` (`modules.md`), cần SPI đảo phụ thuộc như `EmployeeScopeLookup` / `UnitHeadDirectory`.

## 2. Clarifications
- [x] Actor & permission — Đổi mật khẩu: chính chủ tài khoản đã đăng nhập (`POST /api/v1/auth/password`). Tạo tài khoản: quản trị hệ thống hoặc người có `USERS:CREATE` trong công ty (`AccountService`). Sửa/gán hồ sơ: người có `EMPLOYEES:CREATE`/`EMPLOYEES:UPDATE` trong phạm vi (`EmployeeService`).
- [x] Data & validation — Email đổi mật khẩu gửi tới `account.getEmail()`, kèm thời điểm theo giờ VN (`Asia/Ho_Chi_Minh`) và link `/me/sessions`. Kiểm nghỉ việc khi tạo/liên kết tài khoản dựa trên `EmployeeStatus.TERMINATED` hoặc `leavingOn < today` (giờ VN) và `leavingOn >= today`.
- [x] Edge cases — Lỗi SMTP (`MailException`) khi gửi email đổi mật khẩu chỉ ghi `log.warn`, thao tác đổi mật khẩu và huỷ phiên khác vẫn thành công. Hồ sơ `TERMINATED` hoặc `leavingOn < today` bị từ chối khi tạo tài khoản hoặc liên kết tài khoản hoạt động (kể cả race async qua `AccountCreated` sẽ khoá ngay). Hồ sơ `ACTIVE` có `leavingOn >= today` → gán `deactivateAfter = leavingOn` đồng thời ở `AccountService` và `AccountLinker`. Đổi mật khẩu sai/yếu không phát sự kiện gửi email.
- [x] Errors — Tạo tài khoản cho email của nhân viên đã nghỉ (`TERMINATED` hoặc quá `leavingOn`): `422 IDENTITY_EMPLOYEE_LEFT`; cập nhật hồ sơ đã nghỉ để gắn với tài khoản đang có: `409 EMPLOYEE_LEAVING_NOT_CANCELLABLE`; kích hoạt tài khoản đã quá hạn nghỉ: `403 IDENTITY_ACCOUNT_DEACTIVATED`.
- [x] Numbers — Theo chuẩn hiện có: email qua outbox `@ApplicationModuleListener`, thời điểm hiển thị `dd/MM/yyyy HH:mm` giờ VN, không đổi ngưỡng/timeout/kích thước bảng.
- [x] State — Tài khoản tạo cho hồ sơ đang chờ nghỉ (`leavingOn >= today`) mang `deactivateAfter = leavingOn`, vẫn kích hoạt và dùng được tới hết ngày `leavingOn`, sang `00:00` hôm sau `isActiveOn` trả `false` và job `00:05` chuyển `DISABLED` (`LEFT`). Hồ sơ đã `TERMINATED` / quá `leavingOn` không nhận tài khoản hoạt động.
- [x] Integrations — `JavaMailSender` (SMTP) trong `LoginAlertMailer`; đảo phụ thuộc `identity` → `employee` qua SPI `EmployeeLeavingLookup` (trong `vn.hrmpig.identity`, `EmployeeLeavingLookupImpl` ở `employee` dùng `REQUIRES_NEW` + `TenantContext.wholeGroup` để đọc vượt RLS).
- [x] Scope — Xem "Out of scope". Không thay đổi API contract/UI hay cấu trúc DB (`iam_account.deactivate_after`, `disabled_reason` đã có từ `TASK-023`).

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tài khoản X đang hoạt động When X đổi mật khẩu thành công Then hệ thống xếp hàng gửi email thông báo đổi mật khẩu tới email của X
- [x] AC2 — Given máy chủ SMTP tạm lỗi When X đổi mật khẩu thành công Then thao tác đổi mật khẩu vẫn thành công và ghi log lỗi gửi email (negative)
- [x] AC3 — Given hồ sơ nhân viên Y đã ghi nhận ngày nghỉ việc dự kiến 30/04 When quản trị tạo hoặc liên kết tài khoản vào Y Then tài khoản nhận hạn khoá tương ứng hết ngày 30/04 theo BR-41
- [x] AC4 — Given hồ sơ nhân viên Z đã ở trạng thái đã nghỉ việc When quản trị tạo hoặc liên kết tài khoản hoạt động vào Z Then hệ thống từ chối hoặc khoá ngay theo BR-41 (negative)

## Out of scope
- Tính năng MFA / 2FA (đang là rủi ro chấp nhận `R-01`, xem xét lại ở `TASK-079`).
- Thay đổi logic đổi mật khẩu, quản lý phiên và job khoá 00:05 đã hoàn thành ở `TASK-023`.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Email thông báo đổi mật khẩu (AC1, AC2):**
   - Thêm event nội bộ `PasswordChanged(UUID accountId, Instant at)` trong `vn.hrmpig.identity.internal.service`.
   - `PasswordService.change(...)` nhận `ApplicationEventPublisher`; sau khi `account.changePassword(...)` thành công thì phát `new PasswordChanged(accountId, clock.instant())`.
   - Mở rộng `LoginAlertMailer` với `@ApplicationModuleListener void on(PasswordChanged event)` và helper gửi email dùng chung `send(...)`, nạp `Account`, định dạng thời điểm giờ VN và link `/me/sessions`; khi `mail.send` ném `MailException` chỉ ghi `log.warn` và không làm fail thao tác đổi mật khẩu.
2. **Đồng bộ hạn khoá & chặn tạo/gán tài khoản cho hồ sơ nghỉ việc (AC3, AC4):**
   - Thêm SPI `EmployeeLeavingLookup` (`LeavingState(boolean terminated, LocalDate leavingOn)` + `hasLeft(LocalDate today)`) ở `vn.hrmpig.identity` để giữ ranh giới module (`ModularityTest`); `EmployeeLeavingLookupImpl` ở `employee` chạy `REQUIRES_NEW` read-only với `TenantContext.wholeGroup` tra theo email.
   - `AccountService.inviteAccount(...)`: kiểm `EmployeeLeavingLookup` — nếu `hasLeft(Dates.today(clock))` → ném `422 IdentityErrorCode.EMPLOYEE_LEFT`; nếu có `leavingOn` (hôm nay/tương lai) → gọi `account.scheduleDeactivation(leavingOn)`.
   - `ActivationService.activate` từ chối kích hoạt với `403 ACCOUNT_DEACTIVATED` nếu `account.hasLeft(Dates.today(clock))`.
   - `AccountLinker`: tiêm `Clock`; trong `link(Employee)` nếu nhân viên đã nghỉ (`TERMINATED` hoặc `leavingOn < WorkDay.today(clock)`) mà tìm thấy tài khoản cùng email → ném `409 EmployeeErrorCode.LEAVING_NOT_CANCELLABLE`, còn nếu có `leavingOn` tương lai/hôm nay → gọi `identity.scheduleDeactivation(accountId, leavingOn)`. Trong `on(AccountCreated)`: nếu hồ sơ đã nghỉ → gọi `identity.scheduleDeactivation(event.accountId(), WorkDay.today(clock).minusDays(1))` thay vì liên kết hoạt động; nếu có `leavingOn` → liên kết và gọi `identity.scheduleDeactivation`.

## 4. Test plan
`docs/qa/TASK-078.md` (AC1–AC4 qua `PasswordChangeIntegrationTest`, `AccountDeactivationIntegrationTest`).

## 5. Implementation steps
1. Viết test đỏ trong `PasswordChangeIntegrationTest` (AC1, AC2) và `AccountDeactivationIntegrationTest` (AC3, AC4), chạy xác nhận fail (4 fail/error).
2. Cài `PasswordChanged`, `PasswordService`, `LoginAlertMailer` cho AC1–AC2.
3. Cài `EmployeeLeavingLookup`, `IdentityErrorCode.EMPLOYEE_LEFT`, `AccountService`, `ActivationService`, `EmployeeLeavingLookupImpl`, `AccountLinker` cho AC3–AC4.
4. Cập nhật tài liệu (`THREAT-MODEL.md`, `RTM.md`, `identity.md`, `employee.md`, `docs/qa/TASK-078.md`), kiểm tra `kit-task size`, `kit-run lint`, `kit-run arch`, `kit-run testcov`, self-review, `kit-task verify`, `kit-task finish`.

## 7. Result
**Đã làm (SEC-20, BR-39, BR-41, FR-59, FR-62):**
- **Email thông báo đổi mật khẩu (AC1, AC2):** `PasswordService.change` phát `PasswordChanged(accountId, clock.instant())` sau khi đổi mật khẩu thành công; `LoginAlertMailer` lắng nghe qua `@ApplicationModuleListener` (outbox sau commit) gửi email thông báo kèm thời điểm giờ VN và link `/me/sessions`. Khi SMTP ném `MailException`, `LoginAlertMailer` ghi `log.warn` và không làm fail thao tác đổi mật khẩu.
- **Đồng bộ hạn khoá & chặn tạo/liên kết tài khoản cho hồ sơ nghỉ việc (AC3, AC4):**
  - SPI `EmployeeLeavingLookup` (ở `vn.hrmpig.identity`, `EmployeeLeavingLookupImpl` ở `employee` đọc toàn tập đoàn `REQUIRES_NEW` + `TenantContext.wholeGroup`): `AccountService.inviteAccount` từ chối `422 IDENTITY_EMPLOYEE_LEFT` nếu hồ sơ đã `TERMINATED` hoặc `leavingOn < hôm nay` (giờ VN), và tự đặt `deactivateAfter = leavingOn` nếu hồ sơ có ngày nghỉ việc dự kiến (`>= hôm nay`).
  - `ActivationService.activate` chặn kích hoạt tài khoản đã quá hạn nghỉ (`403 IDENTITY_ACCOUNT_DEACTIVATED`).
  - `AccountLinker.link(Employee)` từ chối `409 EMPLOYEE_LEAVING_NOT_CANCELLABLE` nếu gắn hồ sơ đã nghỉ vào tài khoản đang có và gọi `IdentityFacade.scheduleDeactivation` khi hồ sơ có `leavingOn`; nhánh bất đồng bộ `AccountLinker.on(AccountCreated)` kiểm tra tương tự (đặt hạn quá khứ nếu có race nghỉ việc, hoặc đồng bộ `leavingOn`).

**Kiểm chứng:**
- `kit-run arch`: pass (ArchUnit + depcruise 304 modules, 0 violations).
- `mvn checkstyle:check pmd:check`: pass (0 violations).
- `kit-run testcov`: pass — Backend Surefire 215 unit tests (`ModularityTest`, `ArchitectureTest`, ...) 0 failures; Failsafe 293 integration tests (bao gồm `PasswordChangeIntegrationTest` 7/7, `AccountDeactivationIntegrationTest` 7/7) 0 failures; JaCoCo coverage check passed (≥ 70%); Frontend Vitest 48 files / 252 tests + c8 passed.
- `kit-task size`: `287 / 300` (size S).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/identity.md`, `docs/modules/employee.md` |
| Data model (migrations → data-model doc) | n/a — không đổi cấu trúc bảng hay migration (dùng lại `iam_account.deactivate_after`, `disabled_reason` từ `TASK-023`) |
| API contract | n/a — không thêm endpoint hoặc thay đổi schema request/response OpenAPI |
| Security / personal data | `docs/security/THREAT-MODEL.md` (`SEC-20`) |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — dùng lại mô hình SPI đảo phụ thuộc (`EmployeeLeavingLookup` như `EmployeeScopeLookup`), không đổi bảng phụ thuộc `modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` (`FR-59`, `FR-62`) |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — self-review không có BLOCKER/MAJOR |
| ADR | n/a — không có quyết định kiến trúc toàn dự án mới |

## Risks / rollback notes

## Progress log
- 2026-12-16 17:14 — finished, PR to develop
- 2026-12-16 17:09 — checkpoint cp-2: docs(TASK-078): record self-review
- 2026-12-16 17:09 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — self-review [code 91673c6277d3]
- 2026-12-16 17:09 — checkpoint cp-1: feat(TASK-078): password change email and leaving deactivation sync on account create/link
- 2026-12-16 16:45 — started in worktree ../HRM-TASK-078 on feature/TASK-078-email-doi-mat-khau-va-han-khoa-nghi-viec (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
