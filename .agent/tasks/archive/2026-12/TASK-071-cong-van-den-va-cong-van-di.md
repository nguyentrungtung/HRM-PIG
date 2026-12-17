---
id: TASK-071
title: Công văn đến và công văn đi
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: []
assignee:
branch: feature/TASK-071-cong-van-den-va-cong-van-di
worktree: ../HRM-TASK-071
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 20:59
started: 2026-12-16
done: 2026-12-17
---
# TASK-071 — Công văn đến và công văn đi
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
Vấn đề: Văn thư, lãnh đạo và người soạn văn bản hiện chưa có phân hệ tập trung để quản lý sổ công văn theo năm, cấp số đến tự động, theo dõi chuyển xử lý kèm hạn và nhắc quá hạn cho công văn đến, cũng như trình ký công văn đi và cấp số tuần tự không trùng/không nhảy số sau khi được duyệt.

Mục tiêu: Dựng module `correspondence` (M2, E9) gồm 3 bảng `cor_register`, `cor_letter`, `cor_assignment` theo `.agent/rules/project/modules.md` và `docs/architecture/data-model.md`, phục vụ quản lý sổ công văn theo năm, công văn đến (`US-42`, `UC-25`, `BR-34`, `FR-52`) và công văn đi (`US-43`, `UC-26`, `BR-35`, `BR-10`, `FR-53`).

Hiện trạng code đã kiểm tra trên đĩa:
- Backend chưa có package `vn.hrmpig.correspondence` và Frontend chưa có `frontend/src/features/correspondence/`.
- `backend/src/main/java/vn/hrmpig/workflow/`:
  - `WorkflowFacade` đã hỗ trợ `submitSystemRequest`, `cancelSystemRequest`, `requestInfo` và phát sự kiện outbox `RequestDecided` (`APPROVED`, `REJECTED`, `CANCELLED`, `STEP_APPROVED`, `REVOKED`).
  - `RequestTypeTemplate` hiện có 8 mẫu (`ANNUAL_LEAVE` .. `ADVANCE_PURCHASE`), chưa có mẫu cho công văn đi; `V202612141710__workflow_add_advance_template.sql` đang giới hạn `ck_wf_request_type_template_code` cho 8 mẫu này. `RequestTypeTemplateService` tự động tạo loại đơn mẫu khi `CompanyCreated` và lúc khởi động ứng dụng.
- `backend/src/main/java/vn/hrmpig/document/AttachmentFacade.java` (`AttachmentService`): đã hỗ trợ `store`, `read`, `metadata`, `delete` với kiểm tra magic bytes (`FileValidator`) + quét virus ClamAV fail-closed và lưu trên Garage S3 theo `ownerModule` + `companyId` + RLS.
- `backend/src/main/java/vn/hrmpig/identity/`: `Feature.java` và `RoleTemplate.java` hiện có 15 nhóm quyền (`ORGANIZATION` .. `ONBOARDING`), chưa có `CORRESPONDENCE`; `docs/api/openapi.yaml` cũng liệt kê enum `Feature` và `RequestTypeTemplate`.
- `backend/src/main/java/vn/hrmpig/notification/`: `.agent/rules/project/modules.md` đã cho phép `notification` phụ thuộc `correspondence`, nhưng `notification/package-info.java` hiện chỉ khai báo `allowedDependencies` tới `shared`, `organization`, `identity`, `employee`, `workflow`, `document`. `V202612161410__notification_module.sql` và `NotificationKind.java` hiện chỉ có 5 giá trị `REQUEST_ASSIGNED`, `REQUEST_REMINDER`, `REQUEST_APPROVED`, `REQUEST_REJECTED`, `ANNOUNCEMENT`.
- `backend/src/main/java/vn/hrmpig/advance/`: đã có mẫu chuẩn cho module dùng `WorkflowFacade` + `@ApplicationModuleListener` (`AdvanceWorkflowListener` nạp `CurrentTenant` + `TenantSessions.apply` + khoá `PESSIMISTIC_WRITE`), `AttachmentFacade`, và đếm số tuần tự theo năm.
- `frontend/src/app/navigation.ts`, `router.tsx`, `shared/paths.ts`, `features/access/api/useAccess.ts`: nhóm menu `office` ("Hành chính") hiện có `assets` và `advances`, chưa có đường dẫn cho `correspondence`.

Source: US-42 (`docs/ba/stories/US-42-cong-van-den-dang-ky-va-chuyen-xu-ly.md`), US-43 (`docs/ba/stories/US-43-cong-van-di-trinh-ky-va-cap-so.md`), UC-25 (`docs/ba/use-cases/UC-25-quan-ly-cong-van-den.md`), UC-26 (`docs/ba/use-cases/UC-26-quan-ly-cong-van-di.md`), BR-34, BR-35, BR-10, FR-52, FR-53 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7b); `docs/architecture/data-model.md`; `.agent/rules/project/modules.md`; `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Bổ sung `Feature.CORRESPONDENCE`. Theo `RoleTemplate` chuẩn của hệ thống và `UC-25`/`UC-26`: `ADMIN` đủ 5 quyền; `HR` (Văn thư) có `VIEW/CREATE/UPDATE/DELETE` (quản lý sổ, đăng ký công văn đến, chuyển xử lý, phát hành công văn đi); `MANAGER` (Lãnh đạo) có `VIEW/CREATE/UPDATE` (xem trong phạm vi đơn vị/được giao, chuyển xử lý công văn đến, soạn & trình ký công văn đi); `EMPLOYEE` có `VIEW/CREATE` (xem công văn được giao/tự soạn, hoàn thành lượt xử lý được giao, soạn & trình ký công văn đi). Quản lý sổ (`cor_register`), đăng ký công văn đến (`POST /incoming`) và phát hành công văn đi (`POST /outgoing/{id}/publish`) yêu cầu phạm vi công ty (`caller.reaches(companyId, null, null)`). Sửa/trình ký/huỷ dự thảo công văn đi chỉ cho người soạn hoặc người có `CORRESPONDENCE:UPDATE` phạm vi công ty.
- [x] Data & validation —
  - `cor_register`: `direction` (`INCOMING` | `OUTGOING`), `name` (bắt buộc, 1..100 ký tự, duy nhất theo `(company_id, direction, year, lower(name))`), `code` (tuỳ chọn ≤ 30 ký tự để ghép `formatted_number`), `year` (`2000..2100`), `current_number` (`>= 0`, mặc định `0`), `active` (mặc định `true`), `is_default` (tối đa 1 sổ mặc định đang `active` mỗi `(company_id, direction, year)`).
  - `cor_letter`: `register_id`, `direction`, `year`, `number` (`> 0`, bắt buộc với `INCOMING`, `null` với `OUTGOING` khi chưa duyệt, unique `(register_id, year, number)` khi `not null`), `formatted_number`, `subject` (bắt buộc, 1..500), `content` (≤ 2000), `status`. Công văn đến bắt buộc thêm `original_number` (1..100), `document_date`, `received_date`, `sender` (1..255), tuỳ chọn `scan_attachment_id`. Công văn đi bắt buộc thêm `recipient` (1..255), `author_*`, `workflow_request_id` (khi đã trình ký), tuỳ chọn `draft_attachment_id`, và bắt buộc `scan_attachment_id` khi phát hành (`PUBLISHED`).
  - `cor_assignment`: `letter_id`, `position`, `assignee_employee_id` (bắt buộc đang làm việc và thuộc công ty), `instruction` (ý kiến chỉ đạo, bắt buộc 1..1000), `due_date` (hạn xử lý, bắt buộc), `status` (`PENDING` | `COMPLETED`), `result_note` (≤ 1000), `reminded_at`.
  - Tệp scan (`PDF`, `JPG`, `PNG`) và tệp dự thảo (`PDF`, `JPG`, `PNG`, `DOC`, `DOCX`) tối đa `20 MB`, kiểm tra magic bytes + ClamAV qua `AttachmentFacade`.
- [x] Edge cases — (1) Duyệt đồng thời nhiều công văn đi cùng sổ (AC5): thực hiện `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`) trên dòng `cor_register` sau khi khoá dòng `cor_letter` (thứ tự khoá nhất quán tránh deadlock) + unique index `(register_id, year, number)` → cấp số liên tiếp không trùng, không nhảy số. (2) Từ chối khi trình ký (AC6): giữ `number = null`, không tăng `cor_register.current_number`, chuyển `cor_letter.status` về `DRAFT` kèm `last_rejection_reason` để sửa và trình lại trên cùng bản ghi `cor_letter`. (3) Luồng duyệt chưa cấu hình bước nào (`OUTGOING_LETTER` chưa có bước duyệt hiệu lực): từ chối trình ký (`422 COR_APPROVAL_ROUTE_NOT_CONFIGURED`) yêu cầu cấu hình bước duyệt thay vì tự duyệt và cấp số ngay. (4) Quy tắc sửa sau khi tạo/cấp số: số công văn (`number`, `year`, `register_id`) bất biến sau khi cấp; Văn thư chỉ được sửa mô tả/scan khi công văn đến chưa `COMPLETED` và công văn đi ở `DRAFT` (ở `NUMBERED` chỉ cho gắn scan để phát hành); `PUBLISHED`/`COMPLETED` khoá hoàn toàn (`409`). (5) Quá hạn xử lý công văn đến (AC3): scheduler dùng `findForUpdateSkipLockedById` + `reminded_at` idempotent, chỉ nhắc một lần khi `due_date < today` (`Asia/Ho_Chi_Minh`) và `status == PENDING`. (6) Sổ ngừng hoạt động (`active = false`) hoặc sai hướng (`INCOMING`/`OUTGOING`): từ chối đăng ký/trình ký mới. (7) Sửa/chuyển trạng thái đồng thời: `@Version` (`StaleEdits`) + khoá `PESSIMISTIC_WRITE`.
- [x] Errors — RFC 9457 `ProblemDetail` qua `CorrespondenceErrorCode`: `400` lỗi trường nhập / tệp rỗng hoặc quá 20 MB hoặc sai định dạng (`DOC_*`); `401` chưa đăng nhập; `403` thiếu quyền `CORRESPONDENCE:*` hoặc ngoài phạm vi; `404` không thấy hoặc khác công ty (RLS); `409` trùng tên sổ (`COR_REGISTER_NAME_EXISTS`), xung đột phiên bản (`StaleEdits`), sai trạng thái / đã khoá (`COR_INVALID_STATE`); `422` sai loại sổ / sổ khoá (`COR_REGISTER_DIRECTION_MISMATCH`, `COR_REGISTER_INACTIVE`), chưa cấu hình bước duyệt công văn đi (`COR_APPROVAL_ROUTE_NOT_CONFIGURED`), nhân viên xử lý không hợp lệ / chưa có tài khoản nhận thông báo (`COR_INVALID_ASSIGNEE`), phát hành công văn đi thiếu bản scan (`COR_SCAN_REQUIRED`); `503` ClamAV không khả dụng (`DOC_VIRUS_SCAN_UNAVAILABLE`).
- [x] Numbers — Độ dài trường chuẩn như trên; tệp đính kèm ≤ `20 MB`; phân trang mặc định `size = 20`, tối đa `100` (`PageResponse.MAX_SIZE`); quét quá hạn công văn đến mỗi ngày lúc `08:00` (`Asia/Ho_Chi_Minh`, cấu hình được qua `app.correspondence.overdue-cron`); `p95 < 1 s` (NFR-01).
- [x] State —
  - Công văn đến (`INCOMING`, BR-34): `NEW` (Mới) → `IN_PROGRESS` (Đang xử lý, khi chuyển xử lý lượt đầu) → `COMPLETED` (Hoàn thành, khi mọi lượt `cor_assignment` đều `COMPLETED`). Cho phép chuyển thêm/chuyển lại khi đang `IN_PROGRESS`.
  - Công văn đi (`OUTGOING`, BR-35): `DRAFT` (Dự thảo) → `PENDING_APPROVAL` (Chờ duyệt) → `NUMBERED` (Đã cấp số, khi workflow `APPROVED`) → `PUBLISHED` (Đã phát hành, khi Văn thư đính kèm scan đã ký); `PENDING_APPROVAL` → `DRAFT` (khi workflow `REJECTED` hoặc người soạn rút/huỷ trình ký); `DRAFT` → `CANCELLED` (khi huỷ bỏ dự thảo).
- [x] Integrations — `correspondence` chỉ phụ thuộc `shared`, `audit`, `organization`, `identity`, `employee`, `workflow`, `document` (khớp `.agent/rules/project/modules.md`). Tích hợp `workflow` qua `WorkflowFacade.submitSystemRequest(..., "OUTGOING_LETTER", ...)` + `cancelSystemRequest` + `requestInfo` và `@ApplicationModuleListener` lắng nghe `RequestDecided`. Tích hợp `document` qua `AttachmentFacade` (`ownerModule = "correspondence"`). Tích hợp `notification` bằng sự kiện outbox `CorrespondenceAssigned` & `CorrespondenceOverdue` (chỉ mang IDs theo ADR-0005) → `CorrespondenceNotificationListener` tạo `ntf_notification` (`CORRESPONDENCE_ASSIGNED`, `CORRESPONDENCE_REMINDER`) và xếp hàng email (`NotificationEmailRequested`); `WorkflowNotificationListener` đã tự thông báo duyệt/từ chối cho người trình ký. Ghi nhật ký các thao tác chính qua `AuditFacade`.
- [x] Scope — Trong phạm vi: quản lý sổ công văn theo năm, đăng ký/cấp số/chuyển xử lý/hoàn thành/nhắc quá hạn công văn đến, soạn thảo/trình ký/cấp số tuần tự/từ chối về sửa/phát hành kèm scan công văn đi, thông báo in-app + email, UI đầy đủ 4 trạng thái. Ngoài phạm vi: ký số / đóng dấu điện tử trên file PDF (đã ghi ở Out of scope theo `PROJECT.md`).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Phạm vi xem công văn của `EMPLOYEE` và quy ước định dạng số công văn (`formatted_number`)? (a) [Khuyến nghị] `EMPLOYEE` chỉ xem công văn mình tự soạn hoặc được chuyển xử lý; `formatted_number` ghép `<number>/<year>` hoặc `<number>/<year>/<code>` nếu sổ có mã. (b) `EMPLOYEE` xem toàn bộ công văn trong đơn vị; `formatted_number` chỉ là số nguyên. (c) Chỉ `HR` và `MANAGER` xem sổ công văn; `EMPLOYEE` chỉ xem lượt được giao qua Thông báo. | (a) `EMPLOYEE` chỉ xem công văn mình tự soạn hoặc được chuyển xử lý; `formatted_number` ghép `<number>/<year>` hoặc `<number>/<year>/<code>` nếu sổ có mã. | Tùng Nguyễn, 2026-12-16 |
| 2 | Cơ chế nhắc quá hạn công văn đến (AC3)? (a) [Khuyến nghị] Quét `08:00` hằng ngày, nhắc 1 lần duy nhất khi quá hạn (`due_date < today`) cho người được giao (`X`). (b) Nhắc 1 lần cho cả người được giao (`X`) và người chuyển xử lý (Lãnh đạo). (c) Nhắc lặp lại mỗi ngày cho đến khi hoàn thành. | (a) Quét `08:00` hằng ngày, nhắc 1 lần duy nhất khi quá hạn (`due_date < today`) cho người được giao (`X`). | Tùng Nguyễn, 2026-12-16 |
| 3 | Quy tắc chỉnh sửa thông tin & đính kèm công văn sau khi đã cấp số hoặc chuyển xử lý? | (a) Số công văn (`number`, `year`, `register_id`) bất biến sau khi cấp; Văn thư (`CORRESPONDENCE:UPDATE` phạm vi công ty) được sửa mô tả/scan khi công văn đến chưa `COMPLETED` và công văn đi ở `DRAFT`; ở `NUMBERED` chỉ cho gắn bản scan để phát hành; `PUBLISHED`/`COMPLETED` khoá hoàn toàn (`409`). | Tùng Nguyễn, 2026-12-16 |
| 4 | Luồng trình ký lại công văn đi sau khi bị từ chối (AC6) và xử lý khi chưa cấu hình bước duyệt? | (a) Trình ký lại trên cùng bản ghi `cor_letter` (cập nhật `workflow_request_id` mới, lưu `last_rejection_reason`); nếu công ty chưa cấu hình bước duyệt cho `OUTGOING_LETTER` thì báo lỗi `422` (`COR_APPROVAL_ROUTE_NOT_CONFIGURED`) yêu cầu cấu hình thay vì tự duyệt cấp số ngay. | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given sổ công văn đến 2027 đang ở số 15 When tôi đăng ký công văn mới Then công văn nhận số đến 16
- [x] AC2 — Given công văn số 16 When lãnh đạo chuyển cho X kèm ý kiến và hạn 20/03 Then X nhận thông báo và công văn ở Đang xử lý
- [x] AC3 — Given quá 20/03 mà X chưa hoàn thành When hệ thống quét Then X nhận nhắc quá hạn (negative)
- [x] AC4 — Given sổ công văn đi 2027 đang ở số 41 When dự thảo của tôi được duyệt xong Then công văn nhận số 42
- [x] AC5 — Given hai công văn được duyệt gần như cùng lúc When cấp số Then hai công văn nhận 42 và 43, không trùng
- [x] AC6 — Given dự thảo bị từ chối When xử lý Then không cấp số và dự thảo về trạng thái sửa (negative)

## Out of scope
- Ký số / trình ký điện tử trên file PDF (non-goal giai đoạn 2 trong `PROJECT.md`).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Phân quyền (`identity`), mẫu đơn `workflow`, kiểu thông báo (`notification`) & Flyway migrations**:
   - Thêm `CORRESPONDENCE` vào `vn.hrmpig.identity.Feature` và `RoleTemplate` (`ADMIN` toàn quyền, `HR` `VIEW/CREATE/UPDATE/DELETE`, `MANAGER` `VIEW/CREATE/UPDATE`, `EMPLOYEE` `VIEW/CREATE`).
   - Thêm `OUTGOING_LETTER("Công văn đi", ...)` vào `vn.hrmpig.workflow.internal.entity.RequestTypeTemplate` với các trường hệ thống `register_name`, `subject`, `recipient` (`FieldType.TEXT`, `required = true`) và đưa `OUTGOING_LETTER` vào `systemOnly()`.
   - Bổ sung `CORRESPONDENCE_ASSIGNED`, `CORRESPONDENCE_REMINDER` vào `NotificationKind` và thêm `"correspondence"` vào `notification/package-info.java` (`@ApplicationModule(allowedDependencies = {..., "correspondence"})`, khớp `.agent/rules/project/modules.md`).
   - Flyway migrations theo tiền tố đã cấp:
     - `V202612162000__iam_add_correspondence_permission.sql`: backfill `CORRESPONDENCE` vào `iam_role_permission` cho các vai trò mẫu hiện có (`on conflict do nothing`).
     - `V202612162010__workflow_add_outgoing_letter_template.sql`: nới ràng buộc `ck_wf_request_type_template_code` trên `wf_request_type` cho phép `'OUTGOING_LETTER'` (mẫu giống `V202612141710__workflow_add_advance_template.sql`); `RequestTypeTemplateService` tự sinh loại đơn cho mọi công ty.
     - `V202612162020__correspondence_module.sql`: tạo 3 bảng `cor_register`, `cor_letter`, `cor_assignment` chuẩn UUIDv7 (ADR-0008), cột `group_id` + `company_id` + bật RLS `app_company_visible(group_id, company_id)` (ADR-0003), cột audit + `version`, và cập nhật ràng buộc check `kind` trên `ntf_notification` thêm `'CORRESPONDENCE_ASSIGNED'`, `'CORRESPONDENCE_REMINDER'`:
       - `cor_register`: `direction` (`INCOMING` | `OUTGOING`), `name` (`varchar(100)`), `code` (`varchar(30)`), `year` (`int`), `current_number` (`int >= 0`), `active` (`boolean`), `is_default` (`boolean`); unique `uq_cor_register_name (company_id, direction, year, lower(name))`, partial unique `uq_cor_register_default (company_id, direction, year) where is_default and active`.
       - `cor_letter`: `register_id` (FK `cor_register`), `direction`, `year`, `number` (`int > 0`, nullable khi dự thảo), `formatted_number` (`varchar(50)`), `subject` (`varchar(500)`), `content` (`text`), `original_number`, `document_date`, `received_date`, `sender`, `recipient`, `author_employee_id`, `author_account_id`, `author_unit_id`, `author_name`, `workflow_request_id`, `last_rejection_reason`, `numbered_at`, `published_at`, `published_by_account_id`, `published_by_name`, `draft_attachment_id`, `draft_attachment_name`, `scan_attachment_id`, `scan_attachment_name`, `status` (`NEW`, `IN_PROGRESS`, `COMPLETED`, `DRAFT`, `PENDING_APPROVAL`, `NUMBERED`, `PUBLISHED`, `CANCELLED`). Check constraints: `(direction = 'INCOMING' and status in ('NEW', 'IN_PROGRESS', 'COMPLETED') and number is not null)` hoặc `(direction = 'OUTGOING' and ((status in ('DRAFT', 'PENDING_APPROVAL', 'CANCELLED') and number is null) or (status in ('NUMBERED', 'PUBLISHED') and number is not null)))`. Unique partial index `uq_cor_letter_register_year_number (register_id, year, number) where number is not null` và `uq_cor_letter_workflow_request (workflow_request_id) where workflow_request_id is not null`.
       - `cor_assignment`: `letter_id` (FK `cor_letter on delete cascade`), `position` (`int`), `assigned_by_account_id`, `assigned_by_name`, `assignee_employee_id`, `assignee_account_id`, `assignee_unit_id`, `assignee_name`, `instruction` (`varchar(1000)`), `due_date` (`date`), `status` (`PENDING` | `COMPLETED`), `result_note` (`varchar(1000)`), `completed_at`, `completed_by_account_id`, `reminded_at`. Unique `(letter_id, position)`, index quá hạn `(due_date) where status = 'PENDING' and reminded_at is null`.

2. **Nghiệp vụ `correspondence` (ADR-0010) & Tích hợp `workflow` / `document` / `notification` / `audit`**:
   - Public API (`vn.hrmpig.correspondence`): `package-info.java` (`@ApplicationModule(allowedDependencies = {"shared", "audit", "organization", "identity", "employee", "workflow", "document"})`), `CorrespondenceFacade` (`notificationAssignmentInfo(UUID assignmentId)`), sự kiện `CorrespondenceAssigned(letterId, assignmentId, companyId, assigneeAccountId)`, `CorrespondenceOverdue(letterId, assignmentId, companyId, assigneeAccountId)`.
   - `CorrespondenceRegisterService`: quản lý sổ công văn theo năm (`list`, `create`, `update`), giữ tối đa 1 sổ `is_default` active theo `(companyId, direction, year)`.
   - `IncomingCorrespondenceService`:
     - Định dạng `formatted_number`: ghép `<number>/<year>` (hoặc `<number>/<year>/<code>` khi sổ có `code`); quy tắc xem với `EMPLOYEE` (chỉ có `VIEW` cá nhân): chỉ xem danh sách/chi tiết công văn mình tự soạn hoặc được chuyển xử lý (`cor_assignment`).
     - Đăng ký công văn đến (`registerIncoming`): kiểm `CORRESPONDENCE:CREATE` + phạm vi công ty, kiểm tra `scanAttachmentId` (nếu có) qua `AttachmentFacade.metadata`, khoá `cor_register` bằng `SELECT ... FOR UPDATE` (`findForUpdateById`), kiểm đúng `direction == INCOMING` và `active`, tăng `current_number += 1`, tạo `cor_letter` (`status = NEW`), ghi `AuditFacade`. (AC1)
     - Chuyển xử lý (`assign`): kiểm `CORRESPONDENCE:UPDATE` đạt phạm vi, kiểm tra nhân viên xử lý đang làm việc thuộc công ty qua `EmployeeFacade.profile`, tạo `cor_assignment(PENDING)`, chuyển `cor_letter.status` sang `IN_PROGRESS`, phát `CorrespondenceAssigned` (outbox). (AC2)
     - Hoàn thành lượt xử lý (`completeAssignment`): người xử lý được giao hoặc `CORRESPONDENCE:UPDATE` đạt phạm vi đánh dấu `COMPLETED` kèm `resultNote`; nếu không còn lượt `PENDING` nào thì `cor_letter.status` chuyển `COMPLETED`.
   - `OutgoingCorrespondenceService` & `CorrespondenceWorkflowListener`:
     - Tạo/sửa/huỷ dự thảo (`createDraft`, `updateDraft`, `cancelDraft`): `status = DRAFT`, `number = null`; chỉ sửa khi `DRAFT`. Công văn đến sau khi đăng ký giữ bất biến `(number, year, register_id)` và chỉ cho Văn thư sửa mô tả/scan khi chưa `COMPLETED`; công văn đã `COMPLETED`/`PUBLISHED` khoá chỉnh sửa hoàn toàn (`409 COR_INVALID_STATE`).
     - Trình ký (`submit`): kiểm trạng thái `DRAFT`, kiểm tra `OUTGOING_LETTER` đã cấu hình bước duyệt hợp lệ qua `WorkflowFacade` (nếu không có bước duyệt nào → trả `422 COR_APPROVAL_ROUTE_NOT_CONFIGURED`, không tự cấp số), lưu `status = PENDING_APPROVAL`, gọi `WorkflowFacade.submitSystemRequest(companyId, caller.accountId(), "OUTGOING_LETTER", values)` (trình ký lại sau khi bị từ chối thực hiện trên cùng bản ghi `cor_letter`, cập nhật `workflow_request_id` mới và ghi `AuditFacade`).
     - `CorrespondenceWorkflowListener` (`@ApplicationModuleListener`): nạp `CurrentTenant` + `TenantSessions.apply(entityManager, context)` trực tiếp trên giao dịch sẵn có của listener (tuyệt đối KHÔNG mở `TransactionTemplate(REQUIRES_NEW)` lồng nhau bên trong `@ApplicationModuleListener` để tránh deadlock `HikariPool` pool size 5 theo `LESSONS.md` 2026-12-16), khoá `cor_letter` (`findForUpdateByWorkflowRequestId`):
       - Khi `Outcome.APPROVED` và đang `PENDING_APPROVAL`: khoá `cor_register` bằng `SELECT ... FOR UPDATE`, tăng `current_number += 1`, gán `number`, `year`, `formattedNumber`, `numberedAt`, chuyển `status = NUMBERED`. (AC4, AC5)
       - Khi `Outcome.REJECTED`: giữ `number = null` (không tăng sổ), lấy `rejectionReason` từ `WorkflowFacade.requestInfo`, chuyển về `DRAFT` (`lastRejectionReason`). (AC6)
       - Khi `Outcome.CANCELLED`: nếu đang `PENDING_APPROVAL` → quay về `DRAFT`.
     - Phát hành (`publish`): `CORRESPONDENCE:UPDATE` phạm vi công ty trên công văn `NUMBERED`, bắt buộc có `scanAttachmentId` hợp lệ qua `AttachmentFacade.metadata`, chuyển `status = PUBLISHED`, ghi `publishedAt`/`publishedBy`.
   - `CorrespondenceOverdueScheduler`: `@Scheduled(cron = "${app.correspondence.overdue-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")` dùng `TransactionTemplate` (không tự gọi nội bộ `@Transactional` theo `LESSONS.md` 2026-12-15; tách phương thức `scanOverdue(LocalDate today)` và có test gọi trực tiếp `scheduledRun()`), dùng `TenantContext.wholeGroup` + `findForUpdateSkipLockedById` trên các `cor_assignment` có `status = PENDING`, `due_date < today`, `reminded_at is null`; đặt `reminded_at = clock.instant()` và phát `CorrespondenceOverdue`. (AC3)
   - `CorrespondenceNotificationListener` (trong `notification`): lắng nghe `CorrespondenceAssigned` và `CorrespondenceOverdue`, gọi `CorrespondenceFacade.notificationAssignmentInfo` và `NotificationService.createAndQueueEmails(...)` tạo `ntf_notification` + xếp hàng email.
   - `CorrespondenceAttachmentService`: upload (`POST .../correspondence/attachments`, kiểm tra `file.getSize()` trước `file.getBytes()` theo `LESSONS.md` 2026-12-16) và tải/xem (`GET .../correspondence/letters/{id}/attachments/{attachmentId}`) qua `AttachmentFacade` (`ownerModule = "correspondence"`, tối đa `20 MB`, kiểm tra magic bytes + ClamAV fail-closed).
   - Endpoints REST (`/api/v1`, tag `correspondence` trong `docs/api/openapi.yaml`):
     - `GET/POST /companies/{companyId}/correspondence/registers`, `PUT /correspondence/registers/{id}`
     - `GET/POST /companies/{companyId}/correspondence/incoming`, `GET/PUT /correspondence/incoming/{id}`, `POST /correspondence/incoming/{id}/assign`, `POST /correspondence/incoming/{id}/assignments/{assignmentId}/complete`
     - `GET/POST /companies/{companyId}/correspondence/outgoing`, `GET/PUT /correspondence/outgoing/{id}`, `POST /correspondence/outgoing/{id}/submit`, `POST /correspondence/outgoing/{id}/cancel`, `POST /correspondence/outgoing/{id}/publish`
     - `POST /companies/{companyId}/correspondence/attachments`, `GET /correspondence/letters/{id}/attachments/{attachmentId}`
   - `CorrespondenceDevSeed` (`@DevSeedOnly`, `order = 70`): tạo sổ đến/đi năm hiện tại và công văn mẫu đủ trạng thái (mọi assertion trong test phải lọc theo phạm vi `correspondence`, không đếm tổng cả bảng theo `LESSONS.md` 2026-12-14).

3. **Frontend (`frontend/src/features/correspondence/` & điều hướng)**:
   - Chạy `kit-run apigen` sinh type từ `docs/api/openapi.yaml` vào `frontend/src/shared/api/schema.d.ts`.
   - Dựng `features/correspondence/` theo chuẩn `project-structure.md` với đủ 4 trạng thái UI (Empty, Loading, Error, Success):
     - `CorrespondenceRegistersPage.tsx` (`/correspondence/registers`): quản lý sổ công văn đến/đi theo năm, bật/tắt sổ mặc định.
     - `IncomingLettersPage.tsx` (`/correspondence/incoming`): tìm theo số/ký hiệu gốc/nơi gửi/trích yếu, lọc trạng thái/năm/quá hạn, modal/drawer `[+ Đăng ký]` công văn đến kèm tải bản scan và hiển thị số đến vừa cấp (AC1).
     - `IncomingLetterDetailPage.tsx` (`/correspondence/incoming/:id`): thông tin công văn, xem/tải bản scan, nút `[Chuyển xử lý]` (chọn người xử lý, ý kiến chỉ đạo, hạn xử lý — AC2), bảng lịch sử lượt xử lý (đánh dấu quá hạn, nút `[Hoàn thành]` kèm kết quả).
     - `OutgoingLettersPage.tsx` (`/correspondence/outgoing`): tab "Tất cả" / "Dự thảo của tôi", nút `[+ Dự thảo]`, bảng `[Số đi | Ngày | Trích yếu | Nơi nhận | Trạng thái]` (AC4).
     - `OutgoingLetterDetailPage.tsx` (`/correspondence/outgoing/:id`): sửa dự thảo khi `DRAFT` (hiển thị alert lý do bị từ chối nếu có — AC6), nút `[Trình ký]` / `[Huỷ trình ký]`, timeline các bước duyệt từ `workflow`, nút `[Phát hành]` (đính kèm bản scan đã ký) khi đã cấp số `NUMBERED`.
   - Cập nhật `paths.ts`, `navigation.ts` (nhóm `office` "Hành chính"), `router.tsx`, `useAccess.ts` (`FEATURES` thêm `CORRESPONDENCE`), `i18n` (`vi.ts`, `en.ts`).

### Alternatives considered
1. **Cấp số công văn đi bằng PostgreSQL `SELECT ... FOR UPDATE` trên `cor_register` vs `SEQUENCE` PostgreSQL động theo từng sổ/năm**: chọn `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`) trên bảng `cor_register` (đúng `SOLUTION.md` §7b) kết hợp unique index `(register_id, year, number)` vì mỗi công ty tạo nhiều sổ theo từng năm không cần DDL `CREATE SEQUENCE`, tuần tự hoá giao dịch đồng thời không trùng/không nhảy số (AC5), và không bao giờ giữ lại khe số khi rollback.
2. **Dùng lại `WorkflowFacade.submitSystemRequest` với `RequestTypeTemplate.OUTGOING_LETTER` vs tự viết bảng bước duyệt riêng trong `correspondence`**: chọn `WorkflowFacade` (giống `advance`, ADR-0022) để tái sử dụng trọn vẹn luồng duyệt nhiều bước có điều kiện (BR-10), uỷ quyền duyệt (BR-12), nhắc duyệt quá hạn và lịch sử phê duyệt mà không nhân đôi code.
3. **Mở rộng `NotificationKind` thêm `CORRESPONDENCE_ASSIGNED`/`CORRESPONDENCE_REMINDER` vs dùng lại `REQUEST_ASSIGNED`/`REQUEST_REMINDER`**: chọn thêm 2 enum mới kèm cập nhật check constraint `ntf_notification` để phân biệt rõ trên UI/báo cáo thông báo công văn với thông báo đơn từ, chi phí sửa rất nhỏ và đúng ranh giới trong `modules.md`.

### Touches
- **Backend**:
  - `backend/src/main/resources/db/migration/V202612162000__iam_add_correspondence_permission.sql`, `V202612162010__workflow_add_outgoing_letter_template.sql`, `V202612162020__correspondence_module.sql`
  - `backend/src/main/java/vn/hrmpig/identity/`: `Feature.java`, `internal/entity/RoleTemplate.java`
  - `backend/src/main/java/vn/hrmpig/workflow/`: `internal/entity/RequestTypeTemplate.java`
  - `backend/src/main/java/vn/hrmpig/notification/`: `package-info.java`, `internal/entity/NotificationKind.java`, `internal/service/CorrespondenceNotificationListener.java`
  - `backend/src/main/java/vn/hrmpig/correspondence/`: `package-info.java`, `CorrespondenceFacade.java`, `CorrespondenceAssigned.java`, `CorrespondenceOverdue.java`, `LetterDirection.java`, `LetterStatus.java`, `internal/entity/*`, `internal/repository/*`, `internal/dto/*`, `internal/service/*`, `internal/controller/*`
  - `backend/src/test/java/vn/hrmpig/correspondence/`: unit tests (`CorrespondenceRulesTest`) & integration tests (`CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`)
- **API Contract**: `docs/api/openapi.yaml` (tag `correspondence`, cập nhật `Feature`, `RequestTypeTemplate`, `NotificationKind`), `frontend/src/shared/api/schema.d.ts` (generated)
- **Frontend**:
  - `frontend/src/features/correspondence/` (`index.ts`, `api/*`, `components/*`, `pages/*`, `__tests__/*`)
  - `frontend/src/features/access/api/useAccess.ts`, `frontend/src/shared/paths.ts`, `frontend/src/app/navigation.ts`, `frontend/src/app/router.tsx`, `frontend/src/shared/i18n/{vi,en}.ts`
- **Living docs (khi finish)**: `docs/modules/correspondence.md`, `docs/architecture/data-model.md`, `docs/architecture/SOLUTION.md` (§7c), `docs/ba/RTM.md`

### Risks
- **Ràng buộc module (`ModularityTest` / `ArchitectureTest`)**: `ModularityTest` sẽ fail nếu `correspondence` đụng `*.internal.*` của module khác hoặc `notification/package-info.java` chưa khai báo `"correspondence"`. Khắc phục: chỉ gọi qua `WorkflowFacade`, `AttachmentFacade`, `EmployeeFacade`, `OrganizationFacade`, `AuditFacade`, cập nhật `notification/package-info.java`, và chạy `kit-run arch` sớm ở Slice 1/3.
- **Race condition, deadlock HikariPool & `AtomicLong SEQ` khi chạy test đồng thời (AC5)**: Hai `RequestDecided` hoặc `registerIncoming` chạy song song trên cùng sổ, hoặc mở `TransactionTemplate(REQUIRES_NEW)` lồng nhau trong `@ApplicationModuleListener` làm kẹt `HikariPool` (pool size 5, `LESSONS.md` 2026-12-16). Khắc phục: luôn khoá `cor_letter` trước `cor_register` (`SELECT ... FOR UPDATE`), `CorrespondenceWorkflowListener` dùng `TenantSessions.apply(entityManager, context)` trực tiếp trên giao dịch sẵn có của listener (không `REQUIRES_NEW` lồng nhau); cấp dải `AtomicLong SEQ` riêng `910_000_000_000L` (`CorrespondenceIncomingIntegrationTest`) và `911_000_000_000L` (`CorrespondenceOutgoingIntegrationTest`) tách khỏi mọi test hiện hữu và `TASK-073`/`TASK-077`/`069`/`074`, kiểm chứng bằng test đa luồng `ExecutorService` + `CountDownLatch` trên Testcontainers PostgreSQL.
- **Đồng bộ merge song song & bản đồ mã lỗi frontend**: `TASK-073` cũng sửa `Feature.java` và `RoleTemplate.java` (`PRIVACY` loại khỏi `ADMIN`). Khi merge, giữ `Feature.CORRESPONDENCE` nằm trong `RoleTemplate.ADMIN` và `Feature.PRIVACY` nằm ngoài `ADMIN`. Frontend `features/correspondence/api/errors.ts` phải có unit test duyệt đủ toàn bộ enum `CorrespondenceErrorCode` (`LESSONS.md` 2026-12-15).
- **RLS & cô lập công ty (ADR-0003)**: Scheduler quá hạn và `@ApplicationModuleListener` chạy ngoài HTTP session nên không có `TenantContext` nếu không nạp tường minh. Khắc phục: luôn dùng `TenantContext` + `TenantSessions.apply` giống `ApprovalReminderScheduler` / `AdvanceWorkflowListener`, và có integration test truy cập chéo công ty (404).
- **Quá hạn múi giờ & idempotency (AC3)**: Đổi ngày theo UTC có thể lệch 7 giờ so với ngày làm việc VN. Khắc phục: tính `today` theo `ZoneId.of("Asia/Ho_Chi_Minh")` từ `Clock`, khoá `findForUpdateSkipLockedById` và lưu `reminded_at`.

### Slices
1. **Slice 1 (~350 LOC): Phân quyền `CORRESPONDENCE`, mẫu `OUTGOING_LETTER`, `NotificationKind` & 3 Flyway migrations** — `Feature.CORRESPONDENCE`, `RoleTemplate`, `RequestTypeTemplate.OUTGOING_LETTER`, `NotificationKind`, `notification/package-info.java`, `V202612162000__...`, `V202612162010__...`, `V202612162020__...`. Xác minh: `kit-run arch` + test hiện có của `identity`/`workflow`/`notification`.
2. **Slice 2 (~460 LOC): Domain `correspondence`, quản lý sổ & luồng công văn đến (`register`, `incoming`, `assign`, `complete`)** — entities, repositories (`findForUpdateById`), `CorrespondenceErrorCode`, `CorrespondenceGuard`, `CorrespondenceRules`, `CorrespondenceRegisterService`, `IncomingCorrespondenceService`, `CorrespondenceAttachmentService`, `CorrespondenceRulesTest` (unit red → green). Xác minh: `kit-run typecheck` + `CorrespondenceRulesTest`.
3. **Slice 3 (~480 LOC): Luồng công văn đi, cấp số sau duyệt (`WorkflowFacade` + `RequestDecided`), quét quá hạn & thông báo** — `OutgoingCorrespondenceService`, `CorrespondenceWorkflowListener`, `CorrespondenceOverdueScheduler`, `CorrespondenceNotificationListener` (trong `notification`), `CorrespondenceFacadeImpl`, `CorrespondenceController`, `CorrespondenceDevSeed`. Xác minh: `kit-run arch`.
4. **Slice 4 (~460 LOC): OpenAPI `correspondence`, `apigen` & Integration tests (AC1–AC6, concurrency AC5, RLS)** — cập nhật `docs/api/openapi.yaml`, chạy `kit-run apigen`, viết `CorrespondenceIncomingIntegrationTest` (AC1–AC3, RLS, 401/403/404) và `CorrespondenceOutgoingIntegrationTest` (AC4, AC5 đa luồng `SELECT ... FOR UPDATE`, AC6 từ chối về `DRAFT`, phát hành kèm scan). Xác minh: `kit-run api` + `kit-run test` (targeted backend).
5. **Slice 5 (~480 LOC): Frontend khung `correspondence`, sổ công văn & Công văn đến** — `api/*`, `errors.ts`, `paths.ts`, `navigation.ts`, `router.tsx`, `useAccess.ts`, `i18n` (`vi.ts`, `en.ts`), `CorrespondenceRegistersPage.tsx`, `IncomingLettersPage.tsx`, `IncomingLetterDetailPage.tsx` + Vitest tests (AC1–AC3, 4 trạng thái UI). Xác minh: `kit-run lint` + `kit-run typecheck` + `kit-run arch`.
6. **Slice 6 (~450 LOC): Frontend Công văn đi (dự thảo, trình ký, cấp số, phát hành kèm scan)** — `OutgoingLettersPage.tsx`, `OutgoingLetterDetailPage.tsx` + Vitest tests (AC4–AC6, 4 trạng thái UI). Xác minh: `kit-run check` + `kit-run test`.
7. **Slice 7 (~150 LOC): Living docs & tổng kiểm thử** — viết `docs/modules/correspondence.md`, cập nhật `docs/architecture/data-model.md`, `docs/architecture/SOLUTION.md` (§7c), `docs/ba/RTM.md`, chạy `kit-review` và `kit-task verify`.

## 4. Test plan
<!-- Link docs/qa/TASK-071.md (create: .agent/scripts/kit-new testplan TASK-071) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
Xem bộ ca kiểm thử chi tiết (AC1–AC6, boundary, negative, concurrency `SELECT ... FOR UPDATE` cho AC5, phân quyền/RLS 401/403/404, kiến trúc module) tại `docs/qa/TASK-071.md`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Cài đặt Slice 1: cập nhật `Feature.CORRESPONDENCE`, `RoleTemplate`, `RequestTypeTemplate.OUTGOING_LETTER`, `NotificationKind`, `notification/package-info.java`, viết 3 Flyway migrations (`V202612162000__...`, `V202612162010__...`, `V202612162020__...`) và chạy `kit-run arch` + test cũ liên quan → `kit-task checkpoint`.
2. Cài đặt Slice 2: dựng domain `correspondence`, entities, repositories, `CorrespondenceRegisterService`, `IncomingCorrespondenceService`, `CorrespondenceAttachmentService`, `CorrespondenceRulesTest` (red → green) → `kit-run typecheck` + unit test → `kit-task checkpoint`.
3. Cài đặt Slice 3: cài đặt `OutgoingCorrespondenceService`, `CorrespondenceWorkflowListener`, `CorrespondenceOverdueScheduler`, `CorrespondenceNotificationListener`, `CorrespondenceFacadeImpl`, `CorrespondenceController`, `CorrespondenceDevSeed` → `kit-run arch` → `kit-task checkpoint`.
4. Cài đặt Slice 4: cập nhật `docs/api/openapi.yaml`, chạy `kit-run apigen`, viết và chạy `CorrespondenceIncomingIntegrationTest` + `CorrespondenceOutgoingIntegrationTest` (red → green cho AC1–AC6, concurrency AC5, RLS) → `kit-run api` + targeted backend tests → `kit-task checkpoint`.
5. Cài đặt Slice 5: dựng khung frontend `features/correspondence` (sổ công văn + công văn đến, navigation/router/i18n/`useAccess`) + Vitest tests AC1–AC3 (red → green) → `kit-run check` → `kit-task checkpoint`.
6. Cài đặt Slice 6: dựng `OutgoingLettersPage` & `OutgoingLetterDetailPage` + Vitest tests AC4–AC6 (red → green) → `kit-run check` + `kit-run test` → `kit-task checkpoint`.
7. Cài đặt Slice 7: cập nhật living docs (`docs/modules/correspondence.md`, `docs/architecture/data-model.md`, `docs/architecture/SOLUTION.md`, `docs/ba/RTM.md`), chạy `kit-review` và `kit-task verify` → `kit-task checkpoint`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
Hoàn thành trọn gói module `correspondence` (`US-42`, `US-43`, `UC-25`, `UC-26`, `BR-34`, `BR-35`, `BR-10`, `FR-52`, `FR-53`):
- **Backend**:
  - Quyền `Feature.CORRESPONDENCE` + `RoleTemplate` + `V202612162000__iam_add_correspondence_permission.sql`; mẫu đơn `RequestTypeTemplate.OUTGOING_LETTER` + `WorkflowFacade.hasConfiguredRoute` + `V202612162010__workflow_add_outgoing_letter_template.sql`; `NotificationKind` (`CORRESPONDENCE_ASSIGNED`, `CORRESPONDENCE_REMINDER`) + `CorrespondenceNotificationListener` trong `notification`.
  - Migration `V202612162020__correspondence_module.sql` (`cor_register`, `cor_letter`, `cor_assignment` kèm check trạng thái–số, partial unique index chống trùng số, RLS `app_company_visible`).
  - `CorrespondenceRegisterService`, `IncomingCorrespondenceService`, `IncomingQueryService`, `OutgoingCorrespondenceService`, `OutgoingQueryService`, `CorrespondenceWorkflowListener` (giao dịch listener hiện có + `TenantSessions.apply`, khoá `cor_letter` → `cor_register` `SELECT ... FOR UPDATE`), `CorrespondenceOverdueScheduler` (`@SchedulerLock` + `TransactionTemplate` + `reminded_at` idempotency, 08:00 `Asia/Ho_Chi_Minh`), `CorrespondenceAttachmentService` (`AttachmentFacade` + ClamAV fail-closed), `CorrespondenceGuard`, `CorrespondenceFacadeImpl`, `CorrespondenceController`, `CorrespondenceDevSeed`.
  - Hợp đồng API `docs/api/openapi.yaml` + sinh `frontend/src/shared/api/schema.d.ts`.
- **Frontend**:
  - `frontend/src/features/correspondence/` (`CorrespondenceRegistersPage`, `IncomingLettersPage`, `IncomingLetterDetailPage`, `OutgoingLettersPage`, `OutgoingLetterDetailPage`, các modal và kiểm tra `ErrorAlert` + `useRef` khoá gửi đúp + `useConfirm`), cập nhật `useAccess.ts`, `paths.ts`, `navigation.ts`, `router.tsx`, `i18n` (`vi.ts`, `en.ts`).
- **Xác minh (`.agent/scripts/kit-run testcov`, `.agent/scripts/kit-run docs && .agent/scripts/kit-run trace`, `kit-run api`, `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api`)**:
  - Backend Surefire: 226/226 unit + ArchUnit/Modularity tests pass (`CorrespondenceRulesTest`: 3, `ModularityTest`: 1, `ArchitectureTest`: 9).
  - Backend Failsafe: 329/329 integration tests pass (`CorrespondenceIncomingIntegrationTest`: 5, `CorrespondenceOutgoingIntegrationTest`: 5, bao gồm AC5 đồng thời `ExecutorService(2)` + `CountDownLatch`, AC3 `scheduledRun()`, 401/403/404 RLS).
  - JaCoCo coverage (`-Dcoverage.min=0.70`): `All coverage checks have been met.`
  - Frontend Vitest + `c8 --check-coverage --lines 70`: 55/55 test files, 291/291 tests pass (`errors.test.ts`: 19, `incoming.test.tsx`: 3, `outgoing.test.tsx`: 4).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/correspondence.md`, `docs/modules/README.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thêm trường PII mới; tái sử dụng RLS `app_company_visible`, `CallerAccess.reaches`, và `AttachmentFacade` quét ClamAV (`docs/security/THREAT-MODEL.md`) |
| Glossary (`docs/GLOSSARY.md`) | n/a — thuật ngữ `Công văn đến/đi` và `Sổ công văn` đã có sẵn trong `docs/GLOSSARY.md` |
| Architecture / module boundaries | `docs/architecture/SOLUTION.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — dùng lại khoá dòng PostgreSQL (`SOLUTION.md` §7b) và `WorkflowFacade` (`ADR-0022`), không phát sinh quyết định kiến trúc mới |

## Risks / rollback notes

## Progress log
- 2026-12-17 01:01 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after deduplicating correspondence helpers [code d0c748b39f6d]
- 2026-12-17 00:35 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after UTC timezone fix in retention tests [code b4e8265af16d]
- 2026-12-17 00:01 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop sync (TASK-077/#68, TASK-073/#67) [code 5d1761627fe9]
- 2026-12-16 23:08 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop sync (TASK-074/#69) [code 83b36391cdcd]
- 2026-12-16 22:47 — finished, PR to develop
- 2026-12-16 22:40 — checkpoint cp-9: Slice 7: record self-review for TASK-071
- 2026-12-16 22:39 — Review: BLOCKER 0 · MAJOR 1 fixed · MINOR 0 — self-review [code d1611c32a24b]
- 2026-12-16 22:39 — checkpoint cp-8: Slice 7: living docs, QA statuses, self-review fix, full testcov green
- 2026-12-16 21:48 — checkpoint cp-7: Slice 6: outgoing correspondence UI + tests
- 2026-12-16 21:40 — checkpoint cp-6: Slice 5: correspondence registers and incoming UI + tests
- 2026-12-16 21:22 — checkpoint cp-5: Slice 4: OpenAPI correspondence contract, apigen schema, incoming & outgoing integration tests
- 2026-12-16 21:17 — checkpoint cp-4: Slice 3: outgoing flow, workflow listener, overdue scheduler, notifications, controller, dev seed
- 2026-12-16 21:11 — checkpoint cp-3: Slice 2: correspondence entities, repositories, registers, incoming flow, CorrespondenceRulesTest
- 2026-12-16 21:05 — checkpoint cp-2: Slice 1: CORRESPONDENCE permission, OUTGOING_LETTER template, NotificationKind, Flyway migrations
- 2026-12-16 20:59 — checkpoint cp-1: plan approved and test plan ready
- 2026-12-16 20:59 — Plan approved by Tùng Nguyễn
- 2026-12-16 20:32 — started in worktree ../HRM-TASK-071 on feature/TASK-071-cong-van-den-va-cong-van-di (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
