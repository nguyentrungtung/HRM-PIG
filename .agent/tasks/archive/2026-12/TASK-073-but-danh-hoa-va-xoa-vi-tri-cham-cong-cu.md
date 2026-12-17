---
id: TASK-073
title: Bút danh hoá và xoá vị trí chấm công cũ
status: done
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G6
change: 
depends_on: [TASK-067]
assignee:
branch: feature/TASK-073-but-danh-hoa-va-xoa-vi-tri-cham-cong-cu
worktree: ../HRM-TASK-073
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 20:59
started: 2026-12-16
done: 2026-12-17
---
# TASK-073 — Bút danh hoá và xoá vị trí chấm công cũ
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
Cài đặt cơ chế bút danh hoá (pseudonymization) hồ sơ nhân sự nghỉ việc lâu năm (mặc định 10 năm theo cấu hình công ty) với bảng `emp_reidentification` mã hoá AES-256-GCM bằng khoá riêng `APP_REID_KEY`, màn hình tra lại danh tính chỉ dành cho vai trò Quản trị dữ liệu (`PRIVACY:VIEW` / `privacy.reidentify`, tách biệt khỏi Quản trị hệ thống, nhập lý do ≥ 10 ký tự, hiện 5 phút, không xuất file, ghi `audit_log`), giới hạn quyền xem giấy tờ không bắt buộc của người nghỉ > 2 năm, và job hằng tháng xoá IP/toạ độ chấm công sau 12 tháng kể từ khi chốt kỳ công.

Quan sát trực tiếp từ mã nguồn hiện tại trong worktree:
- `emp_employee` (`V202612102000__employee.sql`, `Employee.java`) đang đặt `date_of_birth date not null check (date_of_birth < hire_date)`, `phone varchar(10) not null`, `emergency_phone varchar(10)`, `email varchar(254) not null` (`uq_emp_employee_email`), `national_id bytea not null`, `national_id_hash varchar(64) not null`, `tax_code`/`social_insurance_no`/`bank_account` dùng `EncryptedStringConverter` (`FieldCipher`, khoá `APP_FIELD_ENC_KEY`) và bảng con `emp_dependent`. Vì vậy cần migration cho phép `date_of_birth` null (khi bút danh hoá), nới rộng `phone`/`emergency_phone` để chứa mã `PSN-...`, thêm `pseudonym`/`pseudonymized_at`, tạo bảng `emp_reidentification` và `emp_privacy_settings`.
- `CallerAccess.holds` (`CallerAccess.java`) và `can()` (`frontend/src/features/identity/api/useAuth.ts`) hiện trả `true` cho mọi quyền nếu `systemAdmin == true`; đồng thời `RoleTemplate.ADMIN` lấy tất cả `Feature.values()`. Để thực thi BR-43/AC3 (tách biệt `SYSTEM_ADMIN` và `privacy.reidentify`), cần thêm `Feature.PRIVACY` (loại trừ khỏi `RoleTemplate.ADMIN`), chặn `systemAdmin` trong `CallerAccess.canReidentify`/`can` phía backend lẫn `can()` phía frontend, và chặn gán đồng thời trong `RoleAssigner`/`RoleService`.
- `doc_type` (`V202612121400__document_module.sql`, `DocumentTypeService.DEFAULTS`) chưa có cờ phân biệt giấy tờ bắt buộc (`CONTRACT_SCAN`, `DECISION`) và không bắt buộc (`CCCD_SCAN`, `DEGREE`, `CERTIFICATE`, `HEALTH_CERT`); `EmployeeScopeLookup` (`document` ↔ `employee`) chưa mang `status`/`leavingOn`.
- `att_punch` (`V202612122200__attendance_punches_and_import.sql`) lưu `client_ip`, `latitude`, `longitude`, `work_date`, `punched_at`; `att_timesheet` (`V202612151200__attendance_close_versions.sql`) lưu `month`, `status` (`DRAFT`/`CLOSED`), `closed_at`.
- `backend/pom.xml` chưa cài ShedLock; các job nền hiện có (`LeavingScheduler`, `DocumentExpiryService`, …) dùng `@Scheduled` + `TransactionTemplate` + `TenantContext.wholeGroup(...)`, còn khoá tuần tự PostgreSQL dùng `pg_advisory_xact_lock` (`TimesheetRepository`). `.env.example` và `compose/.env.*.example` đã khai báo biến `APP_REID_KEY`.

Source: US-52 (`docs/ba/stories/US-52-but-danh-hoa-va-tra-lai-danh-tinh.md`), UC-32 (`docs/ba/use-cases/UC-32-but-danh-hoa-va-tra-lai-danh-tinh.md`), BR-43, FR-64, FR-65, FR-66 (`docs/ba/REQUIREMENTS.md`); ADR-0015 (`docs/adr/0015-luu-vinh-vien-va-but-danh-hoa.md`); SEC-18 (`docs/security/THREAT-MODEL.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Quản trị dữ liệu (tài khoản không phải `SYSTEM_ADMIN`, giữ vai trò có quyền `PRIVACY:VIEW` / `privacy.reidentify` trong công ty của hồ sơ) được tra lại danh tính (AC2) và xem/tải giấy tờ không bắt buộc của người nghỉ > 2 năm (kèm `DOCUMENTS:VIEW`). `SYSTEM_ADMIN` (Quản trị hệ thống), HR, `ADMIN` công ty không có `PRIVACY:VIEW` bị từ chối `403` (AC3); một tài khoản không được giữ đồng thời `SYSTEM_ADMIN` và `PRIVACY:VIEW` (BR-43). Job nền chạy với ngữ cảnh hệ thống (`wholeGroup`, actor `system`).
- [x] Data & validation — Cấu hình công ty `emp_privacy_settings.pseudonymize_after_years` (mặc định `10`, phạm vi `1..100`). Bảng `emp_reidentification` lưu `(id, group_id, company_id, pseudonym, employee_id, payload_enc, key_version, created_at)` với `payload_enc` JSON mã hoá AES-256-GCM bằng `APP_REID_KEY` (32 byte base64). Mã `PSN-<12 ký tự hex từ UUIDv7>` thay thế `full_name`, `national_id`, `national_id_hash`, `phone`, `email` (`psn-...@pseudonym.local`), `address`, `tax_code`, `social_insurance_no`, `bank_account`, xoá `date_of_birth` (`null`), `bank_name`, `emergency_*`, `account_id`, `emp_dependent` (lưu gốc trong `payload_enc`). Tra danh tính bắt buộc `pseudonym` không rỗng và `reason` sau `trim()` có `10..500` ký tự (UC-32 E2, BR-43). `doc_type.mandatory` mặc định `false` (`true` cho `CONTRACT_SCAN`, `DECISION`).
- [x] Edge cases — Idempotent: job bút danh hoá chỉ chọn `status = 'TERMINATED' AND leaving_on < cutoff AND pseudonymized_at IS NULL`; job xoá vị trí chấm công chỉ cập nhật dòng `att_punch` có `client_ip IS NOT NULL OR latitude IS NOT NULL OR longitude IS NOT NULL` thuộc kỳ công `CLOSED` có `closed_at < now - 12 months`. Cả hai job dùng `pg_advisory_xact_lock` tránh chạy trùng đồng thời. Không chạm kỳ công `DRAFT` hoặc đã mở lại (`closed_at IS NULL`), không chạm hồ sơ `ACTIVE` hoặc thiếu `leaving_on`. Hồ sơ đã bút danh hoá không cho sửa (`409 EMPLOYEE_PSEUDONYMIZED`).
- [x] Errors — RFC 9457 ProblemDetail: `401` chưa đăng nhập; `403` cho `SYSTEM_ADMIN` hoặc thiếu `PRIVACY:VIEW` / trộn vai trò (`IDENTITY_PRIVILEGE_ESCALATION`) / tải giấy tờ bị giới hạn sau 2 năm (`DOC_RETENTION_RESTRICTED`); `400` khi `reason` < 10 ký tự hoặc `pseudonymizeAfterYears` ngoài `1..100`; `404` khi `PSN` không tồn tại hoặc thuộc công ty khác (RLS); `409` (`EMPLOYEE_PSEUDONYMIZED`) khi sửa hồ sơ đã bút danh hoá; fail-fast khi khởi động nếu `APP_REID_KEY` thiếu hoặc sai 32 byte.
- [x] Numbers — Bút danh hoá sau `N` năm nghỉ việc (mặc định `10`); giữ quyền xem giấy tờ không bắt buộc với HR trong `2` năm sau `leaving_on`; xoá IP/toạ độ chấm công khi `closed_at` quá `12` tháng; phiên tra danh tính hiển thị tối đa `300` giây (`5` phút), `Cache-Control: no-store`, không xuất file; job bút danh hoá chạy `03:00` Chủ nhật hằng tuần, job xoá vị trí chạy `03:30` ngày 1 hằng tháng (giờ `Asia/Ho_Chi_Minh`, SOLUTION §7c).
- [x] State — `EmployeeStatus.TERMINATED` + `leaving_on < cutoff` + `pseudonymized_at is null` → gán `pseudonym` + `pseudonymized_at` (chuyển một chiều trên bản ghi hiển thị, tra gốc qua `emp_reidentification` chỉ đọc). `Timesheet.Status.CLOSED` + `closed_at < now - 12m` → xoá `client_ip`, `latitude`, `longitude` trên `att_punch`, giữ nguyên `punched_at`, `work_date`, `source`.
- [x] Integrations — n/a: không gọi hệ thống ngoài; nội bộ dùng `AuditFacade`, `OrganizationFacade`, `EmployeeScopeLookup` SPI (`employee` → `document`) và `CallerAccess` (`identity`) đúng DAG trong `.agent/rules/project/modules.md`.
- [x] Scope — Không xoá vĩnh viễn hồ sơ/hợp đồng/bảng công/phiếu lương/giấy tờ (ADR-0015); không thay đổi `RoleTemplate` 4 vai trò gốc (`ADMIN`, `HR`, `MANAGER`, `EMPLOYEE`) để không phá chuẩn khởi tạo công ty; không dựng màn hình riêng cài đặt `doc_type` nếu chưa có ngoài thêm trường `mandatory` vào API loại giấy tờ; xác nhận pháp chế R-03 là thủ tục ngoài hệ thống.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Cách khởi tạo và gán vai trò Quản trị dữ liệu (`PRIVACY:VIEW`) đảm bảo tách biệt khỏi `SYSTEM_ADMIN` (`BR-43` / `SEC-18`)? (a) [Khuyến nghị] Giữ 4 template gốc (`ADMIN`/`HR`/`MANAGER`/`EMPLOYEE`), loại `PRIVACY` khỏi `ADMIN`; `ADMIN` công ty (hoặc `SYSTEM_ADMIN` ở thao tác tạo vai trò) có thể tạo vai trò chứa `PRIVACY:VIEW` và gán cho tài khoản không phải `SYSTEM_ADMIN`, nhưng cấm cứng mọi `SYSTEM_ADMIN` giữ `PRIVACY:VIEW` hoặc gọi tra danh tính (`403`). (b) Thêm template thứ 5 "Quản trị dữ liệu" tự sinh cho công ty mới (cập nhật `AccessIntegrationTest`/`DevSeedIntegrationTest`). (c) Chặn `SYSTEM_ADMIN` cả việc gán vai trò chứa `PRIVACY:VIEW` cho người khác (chỉ `ADMIN` công ty được gán). | (a) Giữ 4 template gốc (loại `PRIVACY` khỏi `ADMIN`); `ADMIN` công ty hoặc `SYSTEM_ADMIN` tạo vai trò chứa `PRIVACY:VIEW` gán cho tài khoản không phải `SYSTEM_ADMIN`, nhưng cấm cứng `SYSTEM_ADMIN` giữ `PRIVACY:VIEW` hoặc gọi tra danh tính (`403`). | Tùng Nguyễn, 2026-12-16 |
| 2 | Danh sách loại giấy tờ bắt buộc (`mandatory = true`) HR vẫn xem được sau 2 năm nghỉ việc? (a) [Khuyến nghị] Mặc định `CONTRACT_SCAN` và `DECISION` là bắt buộc; `CCCD_SCAN`, `DEGREE`, `CERTIFICATE`, `HEALTH_CERT` là không bắt buộc (chặn HR sau 2 năm), cho phép chỉnh cờ `mandatory` qua API loại giấy tờ. (b) Chỉ `CONTRACT_SCAN` là bắt buộc. (c) Gồm `CONTRACT_SCAN`, `DECISION` và `CCCD_SCAN`. | (a) Mặc định `CONTRACT_SCAN` và `DECISION` là bắt buộc; `CCCD_SCAN`, `DEGREE`, `CERTIFICATE`, `HEALTH_CERT` là không bắt buộc (chặn HR sau 2 năm), cho phép chỉnh cờ `mandatory` qua API loại giấy tờ. | Tùng Nguyễn, 2026-12-16 |
| 3 | Hiển thị hồ sơ đã bút danh hoá trên danh sách nhân sự và công cụ kiểm soát lịch chạy? | (a) Hồ sơ đã bút danh hoá vẫn nằm trong bộ lọc Đã nghỉ việc với nhãn "Đã bút danh hoá" (khoá nút Sửa, hiện mã `PSN`); chỉ chạy theo lịch tuần (không có nút chạy tay tránh bấm nhầm) + màn hình cấu hình số năm (`1..100`). | Tùng Nguyễn, 2026-12-16 |
| 4 | Cơ chế quản lý khoá `APP_REID_KEY` và xoay vòng khoá (`key_version`)? | (a) Hỗ trợ 1 khoá đang dùng `APP_REID_KEY` (gắn `APP_REID_KEY_VERSION`, mặc định `1`) + tuỳ chọn `APP_REID_PREVIOUS_KEYS` (`version:base64` chỉ để giải mã bản ghi cũ khi xoay khoá), fail-fast khi khởi động nếu thiếu/sai 32 byte. | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given X nghỉ việc 01/03/2016 và công ty cấu hình 10 năm When job chạy sau 01/03/2026 Then họ tên, CCCD, ngày sinh, SĐT, email, địa chỉ, STK, MST, số BHXH của X được thay bằng mã PSN và số liệu công/lương vẫn giữ
- [x] AC2 — Given tôi có vai trò Quản trị dữ liệu When nhập mã PSN của X và lý do "Toà án yêu cầu cung cấp" Then thấy danh tính X trong 5 phút và có bản ghi nhật ký kèm lý do
- [x] AC3 — Given tôi là Quản trị hệ thống (không có vai trò Quản trị dữ liệu) When mở màn hình tra danh tính Then hệ thống từ chối (negative)
- [x] AC4 — Given lượt chấm công của kỳ công đã chốt 13 tháng trước When job xoá dữ liệu vị trí chạy Then IP và toạ độ bị xoá, giờ chấm công giữ nguyên

## Out of scope
- Xoá vĩnh viễn hồ sơ, hợp đồng, bảng công, bảng lương (ADR-0015 quy định lưu vĩnh viễn và bút danh hoá).
- Thủ tục pháp chế xác nhận thời hạn lưu trữ (R-03 do con người xác nhận ngoài code).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Schema & cấu hình môi trường (Flyway `V202612162100__...` & `V202612162110__...`)**:
   - Tạo `emp_privacy_settings` (cấu hình `pseudonymize_after_years` 1..100, mặc định 10, RLS `app_company_visible`) và `emp_reidentification` (`id`, `group_id`, `company_id`, `pseudonym`, `employee_id`, `payload_enc bytea`, `key_version`, `created_at`, RLS `app_company_visible`).
   - Mở rộng `emp_employee`: thêm `pseudonym`, `pseudonymized_at`, cho phép `date_of_birth` null (`ck_emp_employee_dob_before_hire`), nới `phone`/`emergency_phone` lên `varchar(40)` để chứa mã `PSN-...`.
   - Mở rộng `doc_type`: thêm `mandatory boolean not null default false`, đánh dấu `true` cho `CONTRACT_SCAN` và `DECISION`.
   - Thêm partial index `ix_att_punch_location_present` trên `att_punch` cho các dòng còn `client_ip`/`latitude`/`longitude`.
   - Khai báo `app.crypto.reid.key: ${APP_REID_KEY:}`, `key-version: ${APP_REID_KEY_VERSION:1}` và `previous-keys: ${APP_REID_PREVIOUS_KEYS:}` (định dạng `version:base64,...`) trong `application.yml`; bổ sung `APP_REID_KEY_VERSION: ${APP_REID_KEY_VERSION:-1}` và `APP_REID_PREVIOUS_KEYS: ${APP_REID_PREVIOUS_KEYS:-}` trong `compose.yaml`, fallback dev `APP_REID_KEY` (`# kit:allow-secret`) trong `compose/compose.dev.yaml` (`LESSONS.md` 2026-12-14/15), mô tả trong `.env.example` và key test trong `IntegrationTestSupport`.
2. **Tách biệt vai trò `privacy.reidentify` & chặn `SYSTEM_ADMIN` (`identity`)**:
   - Thêm `Feature.PRIVACY` (loại trừ khỏi `RoleTemplate.ADMIN.all()`), hằng số `IdentityPermissions.PRIVACY_REIDENTIFY_AUTHORITY = "PRIVACY:VIEW"` và biểu thức `PRIVACY_REIDENTIFY = "!hasRole('SYSTEM_ADMIN') and hasAuthority('PRIVACY:VIEW')"`.
   - Bổ sung `CallerAccess.canReidentify(UUID companyId)` và nhánh chặn `feature == Feature.PRIVACY` trong `CallerAccess.can(...)` để `systemAdmin` luôn trả `false`.
   - Trong `RoleAssigner.assign` và `RoleService.update`: từ chối (`403 IDENTITY_PRIVILEGE_ESCALATION`) nếu gán vai trò chứa `Feature.PRIVACY` cho tài khoản `systemAdmin` hoặc thêm `Feature.PRIVACY` vào vai trò đang được gán cho `systemAdmin`.
   - Phía frontend `can(me, companyId, authority)` không cho `me.systemAdmin` đi tắt qua quyền `'PRIVACY:VIEW'`.
3. **Mã hoá `APP_REID_KEY`, Job bút danh hoá hằng tuần & API tra danh tính (`employee`)**:
   - Tạo `ReidCryptoProperties` + `ReidCipher` (AES-256-GCM với `key_version` 1 byte + IV 12 byte + AAD `version`): mã hoá bản ghi mới bằng khoá hiện hành `APP_REID_KEY` + `APP_REID_KEY_VERSION` (mặc định `1`), giải mã chọn khoá theo `key_version` trong header ciphertext từ khoá hiện hành hoặc `APP_REID_PREVIOUS_KEYS` (`version:base64,...`) để hỗ trợ xoay vòng khoá; fail-fast lúc khởi động nếu khoá hiện hành hoặc bất kỳ khoá cũ nào thiếu/sai 32 byte.
   - `PseudonymizationScheduler` (`@Scheduled(cron = "${app.employee.pseudonymize-cron:0 0 3 * * SUN}", zone = "Asia/Ho_Chi_Minh")`) chạy qua `TransactionTemplate` (không tự gọi nội bộ `@Transactional`, kèm integration test gọi thẳng `scheduledRun()` theo `LESSONS.md` 2026-12-15) trong `TenantContext.wholeGroup` với `pg_advisory_xact_lock`: duyệt từng công ty lấy `pseudonymize_after_years` (mặc định 10), tìm `emp_employee` thoả `status = TERMINATED`, `leaving_on < today.minusYears(years)`, `pseudonymized_at is null`. Sinh mã `PSN-<12 ký tự hex từ UUIDv7>`, đóng gói JSON toàn bộ thông tin định danh gốc (kể cả `dependents`, `emergencyContact`, `accountId`), mã hoá qua `ReidCipher` lưu vào `emp_reidentification`, cập nhật các trường định danh trên `emp_employee` thành mã `PSN` (và `date_of_birth = null` ở DB để triệt tiêu PII, `account_id = null`, `dependents` rỗng), giữ nguyên `code`, `hire_date`, `leaving_on`, hợp đồng, quá trình công tác, bảng công, phiếu lương; ghi `AuditLog`. Để giữ tương thích ngược OpenAPI (`oasdiff` trong `kit-ci api` cấm đổi trường `required` `Employee.dateOfBirth` thành `nullable`), API map `dateOfBirth = null` của hồ sơ đã bút danh hoá sang giá trị giữ chỗ `"1900-01-01"` kèm các trường tuỳ chọn mới `pseudonym` và `pseudonymizedAt` (UI hiển thị `"—"` và nhãn `"Đã bút danh hoá"` khi `pseudonymizedAt != null`).
   - `ReidentificationService` + `ReidentificationController` (`POST /api/v1/employees/reidentify` với `@PreAuthorize(IdentityPermissions.PRIVACY_REIDENTIFY)`): validate `pseudonym` không rỗng, `reason` sau `trim()` có `10..500` ký tự; tìm `emp_reidentification` (qua RLS) và kiểm tra `caller.canReidentify(entry.getCompanyId())`; giải mã `payload_enc`; ghi `AuditEntry` (`AuditAction.VIEW_SENSITIVE`, `entityType = "EMPLOYEE"`, `entityId`, `fields = ["REIDENTIFY", "pseudonym=...", "reason=..."]`); trả `ReidentifyResponse` kèm `expiresAt = now + 300s`, `ttlSeconds = 300` và header `Cache-Control: no-store`.
   - `PrivacySettingsService` + `PrivacySettingsController`: `GET/PUT /api/v1/companies/{companyId}/privacy-settings` (1..100 năm). Chặn sửa/ghi nghỉ việc lên hồ sơ đã bút danh hoá (`409 EMPLOYEE_PSEUDONYMIZED`).
4. **Giới hạn giấy tờ không bắt buộc sau 2 năm nghỉ việc (`document` + `employee`)**:
   - Mở rộng `EmployeeScopeLookup.EmployeeScope` thêm `EmployeeStatus` / `terminated` và `LocalDate leavingOn` trong `EmployeeScopeLookupImpl`.
   - Trong `DocumentAccessGuard` & `EmployeeDocumentService`: nếu `!docType.isMandatory()` và nhân viên đã nghỉ việc quá 2 năm (`terminated && leavingOn != null && today.isAfter(leavingOn.plusYears(2))`), chỉ tài khoản có `caller.canReidentify(emp.companyId())` (Quản trị dữ liệu, không phải `SYSTEM_ADMIN`) mới xem được tên file và tải/xoá (`downloadUrl`, `content`, `delete`); người khác bị ẩn trong danh sách (`canAccess = false`) và nhận `403 DOC_RETENTION_RESTRICTED`. Giấy tờ bắt buộc (`CONTRACT_SCAN`, `DECISION`) và hồ sơ nghỉ ≤ 2 năm giữ nguyên quyền hiện tại.
5. **Job hằng tháng xoá IP/toạ độ chấm công cũ (`attendance`)**:
   - `PunchLocationPurgeScheduler` (`@Scheduled(cron = "${app.attendance.punch-location-purge-cron:0 30 3 1 * *}", zone = "Asia/Ho_Chi_Minh")`) chạy qua `TransactionTemplate` (kèm integration test gọi trực tiếp `scheduledRun()` theo `LESSONS.md` 2026-12-15) trong `TenantContext.wholeGroup` với `pg_advisory_xact_lock`: tính `cutoff = now.minusMonths(12)`, cập nhật `att_punch` thuộc kỳ công `att_timesheet` có `status = 'CLOSED'` và `closed_at < cutoff` (theo `company_id` và `work_date >= t.month and work_date < t.month + 1 month`) đang còn `client_ip`/`latitude`/`longitude`, đặt 3 cột này về `null` và giữ nguyên `punched_at`, `work_date`, `source`; ghi `AuditEntry` theo từng công ty có bản ghi bị xoá vị trí.
6. **UI tra lại danh tính & hiển thị trạng thái bút danh hoá (`frontend`)**:
   - Thêm `ReidentifyPage` (`/employees/reidentify`), hook `useReidentify` và màn hình/khối cấu hình số năm bút danh hoá (`1..100`, không có nút chạy tay job để tránh bấm nhầm) trong `frontend/src/features/employee/`, hiển thị hồ sơ đã bút danh hoá trong bộ lọc "Đã nghỉ việc" kèm nhãn `"Đã bút danh hoá"` + mã `PSN` trên `EmployeesPage`/`EmployeePage` (khoá/ẩn nút Sửa khi đã bút danh hoá).
   - `ReidentifyPage` có form `Mã PSN` + `Lý do` (≥ 10 ký tự), thẻ kết quả đếm ngược 5 phút tự xoá state sau 300 giây, không có nút xuất file, cảnh báo từ chối nếu là `SYSTEM_ADMIN` hoặc thiếu `PRIVACY:VIEW`. Thêm mục menu, route, i18n (`vi`/`en`), `FEATURES` trong `useAccess.ts` và cập nhật `docs/api/openapi.yaml` + `docs/ba/RTM.md`.

### Alternatives considered
- **Dùng chung `FieldCipher` (`APP_FIELD_ENC_KEY`) cho `emp_reidentification`**: bị loại vì ADR-0015 và SEC-18 yêu cầu khoá riêng độc lập `APP_REID_KEY` để việc giải mã trường nhạy cảm thông thường không tự mở khoá được bảng tái định danh.
- **Lưu `pseudonymize_after_years` trên bảng `org_company` thay vì `emp_privacy_settings`**: bị loại vì `org_company` thuộc module `organization`, sẽ chạm chéo `CompanyController`/`CompanyRequest`/`OrganizationFacade` và các test hiện hữu; đặt `emp_privacy_settings` trong `employee` (theo mẫu `adv_settings` của module `advance`) giữ nguyên ranh giới sở hữu `employee/**` và tránh xung đột song song.
- **Thêm `DATA_ADMIN` làm phần tử thứ 5 trong `RoleTemplate`**: bị loại vì `AccessIntegrationTest.everyCompanyGetsTheFourTemplateRoles` kiểm tra cứng công ty mới có đúng 4 template (`HR`, `Nhân viên`, `Quản lý`, `Quản trị`); dùng `Feature.PRIVACY` (tách khỏi `RoleTemplate.ADMIN`) cho phép tạo vai trò "Quản trị dữ liệu" mà không phá cấu trúc template hiện hữu.
- **Thêm cột `reason` vào bảng `audit_log`**: bị loại vì `audit_log` và `AuditEntry` đã dùng `fields text[]` (`AuditFieldLabels` hiển thị giữ nguyên chuỗi lạ) và `audit/` nằm ngoài vùng sở hữu; ghi `["REIDENTIFY", "pseudonym=...", "reason=..."]` vào `fields` đáp ứng đầy đủ AC2 mà không phải sửa module `audit` hay `reporting`.

### Touches
- **Migrations**:
  - `backend/src/main/resources/db/migration/V202612162100__employee_pseudonymization.sql` (`emp_privacy_settings`, `emp_reidentification`, cột/index/constraint trên `emp_employee`)
  - `backend/src/main/resources/db/migration/V202612162110__document_mandatory_and_attendance_location_purge.sql` (`doc_type.mandatory`, partial index trên `att_punch`)
- **Backend — `identity` (hook tối thiểu phân quyền `privacy.reidentify`)**:
  - `Feature.java`, `IdentityPermissions.java`, `CallerAccess.java`, `RoleTemplate.java`, `RoleAssigner.java`, `RoleService.java`
- **Backend — `employee`**:
  - Entities/Repos: `Employee.java`, `EmployeeRepository.java`, `ReidentificationEntry.java`, `ReidentificationRepository.java`, `PrivacySettings.java`, `PrivacySettingsRepository.java`, `EmployeeField.java`
  - Services/Crypto/Jobs: `ReidCryptoProperties.java`, `ReidCipher.java`, `PseudonymizationScheduler.java`, `ReidentificationService.java`, `PrivacySettingsService.java`, `EmployeeMapper.java`, `EmployeeService.java`, `EmployeeScopeLookupImpl.java`, `EmployeeErrorCode.java`
  - Controllers/DTOs: `ReidentificationController.java`, `PrivacySettingsController.java`, `ReidentifyRequest.java`, `ReidentifyResponse.java`, `PrivacySettingsRequest.java`, `PrivacySettingsResponse.java`, `EmployeeResponse.java`, `EmployeeListItem.java`
- **Backend — `document`**:
  - `EmployeeScopeLookup.java`, `DocumentType.java`, `DocumentTypeRequest.java`, `DocumentTypeResponse.java`, `DocumentTypeService.java`, `DocumentAccessGuard.java`, `EmployeeDocumentService.java`, `DocumentErrorCode.java`
- **Backend — `attendance`**:
  - `AttendancePunchRepository.java`, `PunchLocationPurgeScheduler.java`
- **Config & Env**:
  - `backend/src/main/resources/application.yml`, `compose/compose.dev.yaml`, `.env.example` (xác nhận `APP_REID_KEY`), `backend/src/test/java/vn/hrmpig/support/IntegrationTestSupport.java`
- **Frontend**:
  - `frontend/src/features/employee/**` (`ReidentifyPage.tsx`, `useReidentify.ts`, cập nhật `EmployeePage.tsx`, `EmployeesPage.tsx`, `EmployeeDetails.tsx`, `index.ts`)
  - Hook tối thiểu: `frontend/src/features/identity/api/useAuth.ts`, `frontend/src/features/access/api/useAccess.ts`, `frontend/src/shared/paths.ts`, `frontend/src/app/router.tsx`, `frontend/src/app/navigation.ts`, `frontend/src/shared/i18n/{vi,en}.ts`, `frontend/src/shared/api/schema.d.ts`
- **Docs**:
  - `docs/api/openapi.yaml`, `docs/qa/TASK-073.md`, `docs/ba/RTM.md`, `docs/modules/{employee,document,attendance,identity}.md`, `docs/architecture/data-model.md`, `docs/security/THREAT-MODEL.md`

### Risks
- **Rủi ro mất khoá `APP_REID_KEY`**: mất khoá sẽ không giải mã được `emp_reidentification`. Giảm thiểu: fail-fast khi khởi động nếu thiếu/sai độ dài, tách biệt biến môi trường khỏi DB backup, tài liệu hoá trong `.env.example` và `ReidCryptoProperties`.
- **Ràng buộc DB trên `emp_employee` khi xoá trường định danh**: `date_of_birth` đang `NOT NULL` kèm `check (date_of_birth < hire_date)`, `phone` đang `varchar(10)`, `email` và `national_id_hash` có unique index. Giảm thiểu: nới DDL trong `V202612162100`, tạo giá trị `PSN` duy nhất cho `email`/`national_id_hash`, bảo vệ bằng integration test trên PostgreSQL thật.
- **Ảnh hưởng test hiện hữu khi thêm `app.crypto.reid.key` và `Feature.PRIVACY`**: mọi `@SpringBootTest` kế thừa `IntegrationTestSupport` sẽ cần thuộc tính mới; `AccessIntegrationTest` / `DevSeedIntegrationTest` kiểm tra cứng 4 template roles. Giảm thiểu: cấp key test trong `IntegrationTestSupport`, giữ 4 template trong `RoleTemplate`, loại `Feature.PRIVACY` khỏi `RoleTemplate.ADMIN`.
- **Breaking change trên `docs/api/openapi.yaml` (`oasdiff` trong `kit-ci api`)**: Đổi `Employee.dateOfBirth` (đang `required` không nullable) sang nullable sẽ làm đỏ gate `oasdiff`. Giảm thiểu: giữ `date_of_birth = null` dưới DB, serialize `"1900-01-01"` khi `pseudonymizedAt != null` và chỉ thêm trường tuỳ chọn mới `pseudonym`/`pseudonymizedAt`; chạy kiểm tra `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` trước khi hoàn tất.
- **Va chạm `AtomicLong SEQ`, bảng lỗi Frontend & đồng bộ song song (`TASK-071`, `TASK-077`)**: Cấp dải riêng `912_000_000_000L`..`915_000_000_000L` cho các integration test của `TASK-073` (`PseudonymizationIntegrationTest`, `ReidentificationIntegrationTest`, `DocumentRetentionIntegrationTest`, `PunchLocationPurgeIntegrationTest`); frontend có test duyệt đủ mọi mã lỗi backend (`LESSONS.md` 2026-12-15). Khi merge cùng `TASK-071`, giữ `Feature.CORRESPONDENCE` trong `RoleTemplate.ADMIN` và `Feature.PRIVACY` ngoài `ADMIN`; thông báo rõ cho `TASK-077` về trường `emp_employee.date_of_birth` có thể `null` sau bút danh hoá.
- **Rollback**: mỗi migration/tính năng là additive; nếu cần rollback trước khi chạy job thực tế trên prod, `kit-task rollback` khôi phục mã nguồn và đảo DDL ở bản nháp; một khi đã bút danh hoá hồ sơ thật, dữ liệu gốc vẫn khôi phục được qua `emp_reidentification` + `APP_REID_KEY`.

### Slices
1. **Slice 1 — Migrations, `APP_REID_KEY` cipher & tách biệt quyền `privacy.reidentify`** (~250 LOC): `V202612162100`, `V202612162110`, `ReidCryptoProperties` + `ReidCipher`, `Feature.PRIVACY`, `CallerAccess.canReidentify`, chặn trộn `SYSTEM_ADMIN` + `PRIVACY:VIEW` trong `RoleAssigner`/`RoleService`, `IntegrationTestSupport`, `ReidCipherTest`.
2. **Slice 2 — Job bút danh hoá & cấu hình số năm theo công ty** (~350 LOC): `emp_privacy_settings`, `emp_reidentification`, `Employee` fields & guards (`409 EMPLOYEE_PSEUDONYMIZED`), `PseudonymizationScheduler`, `PrivacySettingsService/Controller`, `PseudonymizationIntegrationTest` (AC1 + biên + idempotency).
3. **Slice 3 — API tra lại danh tính & kiểm soát truy cập `audit_log`** (~250 LOC): `ReidentificationService/Controller` (`POST /api/v1/employees/reidentify`, `Cache-Control: no-store`, `reason` ≥ 10 ký tự, ghi `audit_log` kèm lý do), `ReidentificationIntegrationTest` (AC2 + AC3 + cross-tenant).
4. **Slice 4 — Giới hạn giấy tờ không bắt buộc > 2 năm & job xoá IP/GPS chấm công > 12 tháng** (~300 LOC): `doc_type.mandatory`, `EmployeeScopeLookup` bổ sung `leavingOn`/`terminated`, `DocumentAccessGuard` + `EmployeeDocumentService`, `PunchLocationPurgeScheduler` + `AttendancePunchRepository`, `DocumentRetentionIntegrationTest` + `PunchLocationPurgeIntegrationTest` (AC4 + biên).
5. **Slice 5 — OpenAPI, Frontend tra lại danh tính (5 phút, không export) & Living docs** (~350 LOC): `docs/api/openapi.yaml`, `schema.d.ts`, `useAuth.can` chặn `systemAdmin` cho `PRIVACY:VIEW`, `ReidentifyPage` + đếm ngược 5 phút + nhãn bút danh hoá, `router`/`navigation`/`i18n`/`useAccess`, `reidentify.test.tsx`, cập nhật `RTM.md` & `docs/modules/*`.

## 4. Test plan
Xem kế hoạch kiểm thử chi tiết tại [docs/qa/TASK-073.md](../../docs/qa/TASK-073.md) (12 test cases: TC-01 đến TC-12 bao phủ AC1–AC4, `APP_REID_KEY`, tách biệt vai trò `SYSTEM_ADMIN` vs `PRIVACY:VIEW`, giới hạn giấy tờ không bắt buộc > 2 năm, xoá IP/GPS kỳ công đóng > 12 tháng, UI 5 phút không export).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1: Viết test unit `ReidCipherTest` (red) → Flyway `V202612162100`, `V202612162110`, `ReidCipher`, `Feature.PRIVACY` + tách biệt `SYSTEM_ADMIN` → green & checkpoint.
2. Slice 2: Viết `PseudonymizationIntegrationTest` (red) → `PrivacySettings`, `ReidentificationEntry`, `PseudonymizationScheduler`, guard hồ sơ đã bút danh hoá → green & checkpoint.
3. Slice 3: Viết `ReidentificationIntegrationTest` (red) → `ReidentificationService/Controller` + audit log → green & checkpoint.
4. Slice 4: Viết `DocumentRetentionIntegrationTest` & `PunchLocationPurgeIntegrationTest` (red) → `DocumentAccessGuard` (> 2 năm) & `PunchLocationPurgeScheduler` (> 12 tháng) → green & checkpoint.
5. Slice 5: Cập nhật `openapi.yaml`, `schema.d.ts`, frontend `ReidentifyPage` + `reidentify.test.tsx` (red → green), kiểm tra `ModularityTest`, cập nhật living docs (`RTM.md`, `docs/modules/*`, `data-model.md`, `THREAT-MODEL.md`) → verify & finish.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- **Thay đổi hành vi & mã nguồn**:
  - Flyway `V202612162100__employee_pseudonymization.sql` & `V202612162110__document_mandatory_and_attendance_location_purge.sql`: thêm `emp_privacy_settings`, `emp_reidentification` (RLS `app_company_visible`), cột `pseudonym`/`pseudonymized_at` trên `emp_employee` (`date_of_birth` nullable), cột `doc_type.mandatory` (`CONTRACT_SCAN`, `DECISION` mặc định `true`), partial index `ix_att_punch_location_present`.
  - Mã hoá độc lập `ReidCryptoProperties` + `ReidCipher` (`APP_REID_KEY`, `APP_REID_KEY_VERSION`, `APP_REID_PREVIOUS_KEYS`, fail-fast khi thiếu/sai 32 byte); khai báo trong `application.yml`, `compose.yaml`, `compose/compose.dev.yaml`, `.env.example`, `IntegrationTestSupport`.
  - Phân quyền `Feature.PRIVACY` (loại trừ khỏi `RoleTemplate.ADMIN`), chặn `SYSTEM_ADMIN` giữ `PRIVACY:VIEW` hoặc gọi tra danh tính (`CallerAccess`, `RoleAssigner`, `RoleService`, frontend `can()`).
  - `PseudonymizationScheduler` (Chủ nhật `03:00` giờ VN, `TransactionTemplate` + `pg_advisory_xact_lock` + `@SchedulerLock`), `PrivacySettingsController`/`Service` (`1..100` năm), `ReidentificationController`/`Service` (`POST /api/v1/employees/reidentify`, `Cache-Control: no-store`, `ttlSeconds = 300`, `AuditLog` kèm lý do `10..500` ký tự), chặn sửa hồ sơ đã bút danh hoá (`409 EMPLOYEE_PSEUDONYMIZED`), giữ `Employee.dateOfBirth` non-nullable trên OpenAPI bằng giữ chỗ `"1900-01-01"` khi `pseudonymizedAt != null`.
  - Giới hạn xem/tải/xoá giấy tờ không bắt buộc của nhân viên nghỉ > 2 năm (`DocumentAccessGuard`, `EmployeeDocumentService`, `EmployeeScopeLookup`, `403 DOC_RETENTION_RESTRICTED`) và job hằng tháng `PunchLocationPurgeScheduler` (xoá `client_ip`/`latitude`/`longitude` của kỳ công `CLOSED` quá 12 tháng, giữ nguyên `punched_at`/`work_date`/`source`).
  - Frontend: `ReidentifyPage` (`/employees/reidentify`, đếm ngược tự xoá 5 phút, không nút xuất file, chặn `SYSTEM_ADMIN`), `PrivacySettingsModal` (cấu hình 1..100 năm, không nút chạy tay), nhãn `"Đã bút danh hoá"` trên `EmployeesPage`/`EmployeeDetails` (hiển thị `"—"` thay `"1900-01-01"`, khoá sửa trên `EmployeePage`), cột/tuỳ chọn `mandatory` trong `DocumentTypesModal`, và test `reidentify.test.tsx`, `document/__tests__/errors.test.ts`, `access/__tests__/errors.test.ts`.
- **Kiểm chứng (`kit-run` sau khi gộp `origin/develop`)**:
  - `.agent/scripts/kit-run format && .agent/scripts/kit-run testcov`: Backend Surefire `246/246` pass, Backend Failsafe `335/335` pass, `jacoco:check` pass (`BUILD SUCCESS`); Frontend Vitest `57/57` files (`317/317` tests) pass + `c8` coverage pass.
  - `.agent/scripts/kit-run lint`, `typecheck`, `arch` (`ArchitectureTest` + `depcruise`: 0 vi phạm), `docs` (`103/103` diagrams OK), `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` (0 error, 3 non-blocking enum-added warnings).
  - Tất cả 12/12 ca kiểm thử trong `docs/qa/TASK-073.md` đạt `pass`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/employee.md`, `docs/modules/document.md`, `docs/modules/attendance.md`, `docs/modules/identity.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | `docs/security/THREAT-MODEL.md` |
| Glossary (`docs/GLOSSARY.md`) | `n/a — khái niệm bút danh hoá và tái định danh đã có trong ADR-0015 / docs/GLOSSARY.md` |
| Architecture / module boundaries | `n/a — giữ nguyên DAG module hiện hành (employee -> document qua EmployeeScopeLookup SPI)` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `n/a — cài đặt theo ADR-0015 đã phê duyệt (docs/adr/0015-luu-vinh-vien-va-but-danh-hoa.md)` |

## Risks / rollback notes

## Progress log
- 2026-12-16 23:10 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop merge (TASK-077), EmployeeScopeLookupImpl conflict resolution and EmployeeIntegrationTest suffix fix — self-review [code 46cbf6e14769]
- 2026-12-16 22:15 — finished, PR to develop
- 2026-12-16 22:01 — checkpoint cp-8: Record self-review in TASK-073
- 2026-12-16 22:01 — Review: BLOCKER 0 · MAJOR 2 fixed · MINOR 0 — self-review [code ccd154c56abf]
- 2026-12-16 22:01 — checkpoint cp-7: Fix test company codes and finalize TASK-073 QA & docs
- 2026-12-16 21:39 — checkpoint cp-6: Slice 5: Reidentify UI, privacy settings, and living docs
- 2026-12-16 21:25 — checkpoint cp-5: Slice 4: document 2y retention and punch location purge
- 2026-12-16 21:16 — checkpoint cp-4: Slice 3: re-identification API, access separation, and audit log
- 2026-12-16 21:12 — checkpoint cp-3: Slice 2: pseudonymization scheduler and privacy settings
- 2026-12-16 21:07 — checkpoint cp-2: Slice 1: migrations, ReidCipher, and privacy role separation
- 2026-12-16 20:59 — checkpoint cp-1: plan approved and test plan ready
- 2026-12-16 20:59 — Plan approved by Tùng Nguyễn
- 2026-12-16 20:32 — started in worktree ../HRM-TASK-073 on feature/TASK-073-but-danh-hoa-va-xoa-vi-tri-cham-cong-cu (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
