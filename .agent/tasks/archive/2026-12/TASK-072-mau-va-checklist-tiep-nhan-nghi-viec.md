---
id: TASK-072
title: Mẫu và checklist tiếp nhận, nghỉ việc
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G9
change: 
depends_on: []
assignee:
branch: feature/TASK-072-mau-va-checklist-tiep-nhan-nghi-viec
worktree: ../HRM-TASK-072
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 17:19
started: 2026-12-16
done: 2026-12-16
---
# TASK-072 — Mẫu và checklist tiếp nhận, nghỉ việc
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
Vấn đề: Khi có nhân viên mới vào làm hoặc nhân viên nghỉ việc, HR và các bộ phận liên quan (IT, Hành chính, Quản lý) hiện chưa có công cụ lập mẫu việc chuẩn theo công ty và theo dõi tiến độ bàn giao/thu hồi tài sản, dẫn đến dễ sót việc hoặc đóng hồ sơ nghỉ việc khi tài sản chưa được thu hồi.

Mục tiêu: Dựng module `onboarding` (M2, E11) gồm 3 bảng `onb_template`, `onb_checklist`, `onb_item` để HR cấu hình mẫu checklist tiếp nhận/nghỉ việc theo công ty, tự sinh checklist khi tạo nhân viên hoặc khai báo ngày nghỉ, tự liệt kê tài sản nhân viên đang giữ qua `AssetFacade` để thu hồi đơn giản (không biên bản theo `TASK-059`), cho phép người phụ trách đánh dấu hoàn thành, và chặn đóng hồ sơ/checklist nghỉ việc nếu còn việc chưa xong trừ khi HR bỏ qua kèm lý do.

Hiện trạng code đã kiểm tra trên đĩa:
- `backend/src/main/java/vn/hrmpig/employee/internal/service/EmployeeService.java`:
  - `create(EmployeeRequest)` và `createImported(EmployeeRequest)` cùng đi qua `createRecord(...)`, lưu `Employee`, gọi `assignments.start(saved)`, `linker.recheckAfterCommit(saved)`, `auditor.record(...)` nhưng **chưa** phát sự kiện `EmployeeHired`.
  - `recordLeaving(UUID, LeavingRequest)` (`PUT /api/v1/employees/{id}/leaving`) cập nhật `leavingOn`, `leavingReason` (trạng thái giữ `ACTIVE`), gọi `IdentityFacade.scheduleDeactivation(...)` nhưng **chưa** phát sự kiện nghỉ việc và chưa sinh checklist.
  - `cancelLeaving(UUID)` (`DELETE /api/v1/employees/{id}/leaving`) xoá `leavingOn`/`leavingReason` khi `status == ACTIVE`.
  - `LeavingScheduler.applyDue(LocalDate)` (00:05 `Asia/Ho_Chi_Minh`) chuyển `Employee.status` sang `EmployeeStatus.TERMINATED` sau ngày nghỉ cuối (BR-41) và chưa phát `EmployeeTerminated`. Lưu ý: `.agent/rules/project/modules.md` đã liệt kê `EmployeeHired`, `EmployeeTerminated` ở Public API của `employee`, nhưng trên đĩa hiện chỉ có `ContractExpiring`.
- `backend/src/main/java/vn/hrmpig/asset/AssetFacade.java` & `internal/service/AssetService.java`:
  - `AssetFacade.heldBy(UUID employeeId)` đã có sẵn, trả về `List<HeldAsset(id, code, name, since)>` sắp theo `code`.
  - `AssetService.takeBack(UUID id, AssetReturnRequest)` thu hồi tài sản theo `AssetCondition` (`GOOD -> IN_STOCK`, `BROKEN -> BROKEN`, `LOST -> LOST`) và thêm dòng `RETURNED` append-only vào `ast_asset_event`, nhưng `AssetFacade` chưa có hàm public để `onboarding` thu hồi tài sản (và `AssetCondition` đang nằm trong `asset.internal.entity`).
- `backend/src/main/java/vn/hrmpig/identity/Feature.java` & `internal/entity/RoleTemplate.java`:
  - `Feature` hiện có 14 nhóm chức năng (`ORGANIZATION` .. `ADVANCES`), chưa có `ONBOARDING`. `RoleTemplateService` tự tạo 4 vai trò mẫu (`ADMIN`, `HR`, `MANAGER`, `EMPLOYEE`) khi có `CompanyCreated`. `IdentityFacade` đã có `callerRoleIds(accountId, companyId)` và `roleExistsInCompany(companyId, roleId)`.
- `frontend/src/features/employee/pages/EmployeePage.tsx` & `components/LeavingPanel.tsx`:
  - Đã có giao diện khai báo/đổi/huỷ ngày nghỉ (`LeavingPanel`) và 4 tab (hồ sơ, công tác, hợp đồng, giấy tờ); chưa có `frontend/src/features/onboarding/`.

Source: US-46 (`docs/ba/stories/US-46-mau-checklist-tiep-nhan-va-nghi-viec.md`), US-47 (`docs/ba/stories/US-47-thuc-hien-checklist-nghi-viec-va-ban-giao-tai-san.md`), UC-28 (`docs/ba/use-cases/UC-28-checklist-tiep-nhan-va-nghi-viec.md`), BR-37, BR-31, FR-48, FR-56, FR-57 (`docs/ba/REQUIREMENTS.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Bổ sung `Feature.ONBOARDING`. `ADMIN` có đủ quyền; `HR` có `VIEW/CREATE/UPDATE/DELETE` (tạo/sửa mẫu, thêm việc, bỏ qua có lý do theo BR-37, đóng checklist); `MANAGER` và `EMPLOYEE` có `VIEW` (backfill qua migration cho vai trò mẫu hiện có). Xem checklist: `ONBOARDING:VIEW` trong phạm vi `DataScope`, hoặc người dùng đang là người phụ trách ít nhất một việc trong checklist. Đánh dấu hoàn thành việc (`complete`): `ONBOARDING:UPDATE` hoặc chính người phụ trách (`assignee_employee_id` khớp hồ sơ tài khoản, hoặc `assignee_role_id` thuộc `IdentityFacade.callerRoleIds` tại công ty). Bỏ qua việc / đóng checklist: bắt buộc `ONBOARDING:UPDATE`. Thiếu quyền → 403; khác công ty → 404 (RLS + filter).
- [x] Data & validation — `onb_template`: `kind` (`ONBOARDING` | `OFFBOARDING`), `name` (bắt buộc, ≤ 100 ký tự, duy nhất theo `(company_id, kind, lower(name))`), `description` (≤ 500), `active` (mặc định `true`), `is_default` (tối đa 1 mẫu `active` mặc định mỗi `(company_id, kind)`), `asset_return_role_id` (tuỳ chọn cho mẫu `OFFBOARDING`, mặc định là vai trò mẫu `HR` của công ty), `items` (`jsonb`, ≥ 1 việc). Mỗi việc mẫu: `id` (`uuid`), `title` (bắt buộc, ≤ 200), `description` (≤ 500), `assigneeKind` (`ROLE` | `EMPLOYEE`, bắt buộc — AC2), `assigneeRoleId` (bắt buộc và thuộc công ty nếu `ROLE`), `assigneeEmployeeId` (bắt buộc, thuộc công ty và đang làm việc nếu `EMPLOYEE`), `dueOffsetDays` (nguyên trong `[-365, 365]`, mặc định `0` = đúng ngày vào/nghỉ). `onb_checklist`: `employee_id`, `template_id` (nullable khi nghỉ việc chỉ có tài sản thu hồi mà chưa có mẫu), `kind`, `reference_date`, `status` (`OPEN` | `CLOSED` | `CANCELLED`), thông tin đóng (`closed_at`, `closed_by_account_id`, `closed_by_email`). `onb_item`: `source_kind` (`TEMPLATE` | `ASSET_RETURN` | `MANUAL`), `title` (≤ 200), `description` (≤ 500), `assignee_kind`/`assignee_role_id`/`assignee_employee_id`, `asset_id` + `asset_code` (khác null khi `ASSET_RETURN`), `due_date`, `status` (`PENDING` | `DONE` | `SKIPPED`), `note` (≤ 500), `skip_reason` (bắt buộc non-blank ≤ 500 khi `SKIPPED` — AC5).
- [x] Edge cases — (1) Công ty chưa có mẫu mặc định: tạo nhân viên không sinh checklist rỗng; khai báo nghỉ việc nếu nhân viên đang giữ tài sản (`AssetFacade.heldBy`) vẫn sinh checklist `OFFBOARDING` (`template_id = null`) chứa các việc `ASSET_RETURN`, còn nếu không có cả mẫu lẫn tài sản thì không sinh checklist rỗng. (2) Khai báo lại/dời ngày nghỉ khi checklist `OFFBOARDING` đang `OPEN`: cập nhật `reference_date`, tính lại `due_date` cho việc `PENDING` (`TEMPLATE` và `ASSET_RETURN`), và bổ sung tài sản mới giao chưa có trong checklist (tránh trùng nhờ partial unique index `(checklist_id, asset_id)`). (3) Huỷ ngày nghỉ (`DELETE /employees/{id}/leaving`): chuyển checklist `OPEN` sang `CANCELLED`. (4) Tài sản trong việc `ASSET_RETURN` đã được thu hồi/chuyển chỗ bên `asset` trước khi bấm Hoàn thành: `AssetFacade.returnFromChecklist` kiểm tra nếu tài sản vẫn `IN_USE` bởi đúng `employeeId` thì thu hồi và ghi `ast_asset_event`; nếu không còn do nhân viên đó giữ thì không làm sai lệch chủ sở hữu hiện tại và vẫn cho đánh dấu `DONE`. (5) Sửa/đóng đồng thời: `@Version` (`StaleEdits`) trên mẫu và khoá bản ghi checklist khi xử lý việc/đóng.
- [x] Errors — RFC 9457 `ProblemDetail` qua `OnboardingErrorCode`: `400` lỗi validate trường (thiếu tiêu đề, thiếu `assigneeKind`/`assigneeRoleId`/`assigneeEmployeeId`, `skipReason` trống, thiếu `returnCondition` khi hoàn thành việc `ASSET_RETURN`); `403` không có quyền hoặc không phải người phụ trách; `404` không tìm thấy hoặc khác công ty (RLS); `409` trùng tên mẫu (`ONBOARDING_TEMPLATE_NAME_EXISTS`), xung đột phiên bản, checklist không ở trạng thái `OPEN` (`ONBOARDING_CHECKLIST_NOT_OPEN`), việc đã xử lý (`ONBOARDING_ITEM_ALREADY_RESOLVED`); `422` thiếu/sai người phụ trách (`ONBOARDING_ASSIGNEE_REQUIRED`), đóng hồ sơ/checklist khi còn việc `PENDING` (`ONBOARDING_INCOMPLETE_ITEMS`, kèm danh sách tên việc chưa xong).
- [x] Numbers — Tối đa `100` việc mỗi mẫu/checklist; `dueOffsetDays` trong `[-365, 365]`; phân trang danh sách checklist mặc định `size = 20`, tối đa `100`; đáp ứng `p95 < 1 s` (NFR-01); dữ liệu lưu theo vòng đời hồ sơ nhân sự (ADR-0015).
- [x] State — `onb_checklist`: `OPEN -> CLOSED` (chỉ khi mọi `onb_item` có trạng thái `DONE` hoặc `SKIPPED` với `skip_reason` hợp lệ), `OPEN -> CANCELLED` (khi huỷ ngày nghỉ việc). `CLOSED` và `CANCELLED` là trạng thái cuối. `onb_item`: `PENDING -> DONE`, `PENDING -> SKIPPED` (chỉ HR có `ONBOARDING:UPDATE` và có `skip_reason`).
- [x] Integrations — `onboarding` chỉ phụ thuộc `shared`, `organization`, `identity`, `employee`, `asset` (đúng DAG `.agent/rules/project/modules.md`). `employee` không phụ thuộc `onboarding`: chỉ phát `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`, `EmployeeTerminated` qua `ApplicationEventPublisher`. `onboarding` lắng nghe đồng bộ bằng `@EventListener` trong cùng transaction khi HR tạo nhân viên hoặc khai báo/huỷ nghỉ để checklist xuất hiện ngay lập tức trên UI (`NewEmployeePage` chuyển thẳng tới `/employees/:id`, `LeavingPanel` làm mới tại chỗ). `onboarding` gọi `AssetFacade.heldBy(employeeId)` và `AssetFacade.returnFromChecklist(...)`; gọi `IdentityFacade` (`roleExistsInCompany`, `callerRoleIds`, `companyTemplateRoleId`, `companyRoles`) và `EmployeeFacade` (`summary`, `profile`, `profileByAccount`, `activeEmployees`, `employeeLabels`). Lưu ý kiến trúc: `LeavingScheduler` vẫn tự chuyển `Employee.status = TERMINATED` sau ngày nghỉ cuối để khoá đăng nhập đúng hạn (BR-41); "Đóng hồ sơ nghỉ việc" (AC4/AC5, US-47) là thao tác đóng `onb_checklist` loại `OFFBOARDING` trên trang checklist và tab Checklist của hồ sơ nhân viên.
- [x] Scope — Trong phạm vi: CRUD mẫu `ONBOARDING`/`OFFBOARDING`, tự sinh checklist khi tạo/nhập nhân viên hoặc khai báo ngày nghỉ, liệt kê và thu hồi tài sản đơn giản qua `AssetFacade`, hoàn thành/bỏ qua việc có lý do, chặn đóng khi còn việc chưa xong, UI mẫu + danh sách/chi tiết checklist + tab trên `EmployeePage`. Ngoài phạm vi: biên bản bàn giao có ký (đã bỏ ở `TASK-059`), quyết toán lương/phép khi nghỉ việc (`TASK-076`), gửi thông báo/email nhắc hạn checklist qua `notification`.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Cơ chế đóng hồ sơ nghỉ việc (AC4/AC5) vs `LeavingScheduler` | CONFIRMED: đóng hồ sơ nghỉ việc (AC4/AC5) áp dụng cho checklist `OFFBOARDING` (`OPEN → CLOSED`), còn `LeavingScheduler` vẫn tự chuyển `Employee.status = TERMINATED` sau ngày nghỉ cuối để khoá đăng nhập đúng hạn theo BR-41. | Tùng Nguyễn, 2026-12-16 |
| 2 | Người phụ trách mặc định cho mục tự động `Thu hồi <tài sản>` | CONFIRMED: mặc định giao cho vai trò `HR` của công ty (cho phép chọn vai trò khác trên mẫu `OFFBOARDING`). | Tùng Nguyễn, 2026-12-16 |
| 3 | Thông báo / nhắc hạn checklist qua `notification` | CONFIRMED: để ngoài phạm vi `TASK-072` (tách task sau nếu cần). | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given mẫu "Tiếp nhận" có việc "Cấp laptop" (phụ trách: IT, hạn: ngày vào làm) When tôi tạo nhân viên mới ngày vào 01/04 Then checklist của nhân viên có việc "Cấp laptop" hạn 01/04 giao cho IT
- [x] AC2 — Given tôi tạo việc không chọn người phụ trách When lưu mẫu Then hệ thống báo thiếu người phụ trách (negative)
- [x] AC3 — Given X nghỉ việc 30/04 và đang giữ laptop "LT-001" When tôi khai báo ngày nghỉ Then checklist nghỉ việc của X có việc "Thu hồi LT-001"
- [x] AC4 — Given checklist còn việc "Thu hồi LT-001" chưa xong When tôi đóng hồ sơ nghỉ việc Then hệ thống không cho (negative)
- [x] AC5 — Given tôi bỏ qua việc kèm lý do "Mất, đã bồi thường" When đóng hồ sơ Then hồ sơ được đóng và lý do được lưu

## Out of scope
- Biên bản bàn giao / thu hồi có ký xác nhận (đã bỏ ở luồng tài sản đơn giản theo `TASK-059`).
- Quyết toán lương/phép khi nghỉ việc (thuộc luồng lương `TASK-076`).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Phân quyền (`identity`) & Migration DB**:
   - Thêm `ONBOARDING` vào `vn.hrmpig.identity.Feature` và `RoleTemplate` (`HR`: `VIEW/CREATE/UPDATE/DELETE`, `MANAGER`/`EMPLOYEE`: `VIEW`, `ADMIN`: toàn bộ).
   - Bổ sung vào `IdentityFacade`: `Optional<UUID> companyTemplateRoleId(UUID companyId, String templateCode)` (để gán mặc định vai trò `HR` cho việc thu hồi tài sản khi chưa cấu hình vai trò riêng) và `List<RoleOption> companyRoles(UUID companyId)` (`RoleOption(UUID id, String name, String templateCode)`) để form cấu hình mẫu chọn vai trò phụ trách mà không đòi hỏi quyền `USERS:VIEW`.
   - Flyway `V202612161500__iam_add_onboarding_permission.sql`: backfill quyền `ONBOARDING` cho các vai trò mẫu hiện có trong `iam_role_permission`.
   - Flyway `V202612161510__onboarding_module.sql`: tạo 3 bảng `onb_template`, `onb_checklist`, `onb_item` theo chuẩn UUIDv7 (ADR-0008), cột `group_id` + `company_id` + bật RLS `app_company_visible(group_id, company_id)` (ADR-0003):
     - `onb_template`: `id`, `group_id`, `company_id`, `kind` (`ONBOARDING` | `OFFBOARDING`), `name` (`varchar(100)`), `description` (`varchar(500)`), `active` (`boolean`), `is_default` (`boolean`), `asset_return_role_id` (`uuid`, nullable), `items` (`jsonb` chứa danh sách `{id, title, description, assigneeKind, assigneeRoleId, assigneeEmployeeId, dueOffsetDays}`), cột audit + `version`. Unique index: `uq_onb_template_name (company_id, kind, lower(name))`; partial unique index: `uq_onb_template_default (company_id, kind) where is_default and active`.
     - `onb_checklist`: `id`, `group_id`, `company_id`, `employee_id` (FK `emp_employee`), `template_id` (nullable FK `onb_template`), `kind` (`ONBOARDING` | `OFFBOARDING`), `reference_date` (`date`), `status` (`OPEN` | `CLOSED` | `CANCELLED`), `closed_at`, `closed_by_account_id`, `closed_by_email`, cột audit + `version`. Partial unique index: `uq_onb_checklist_active (employee_id, kind) where status <> 'CANCELLED'`; index: `ix_onb_checklist_company_kind_status (company_id, kind, status, reference_date desc)`.
     - `onb_item`: `id`, `group_id`, `company_id`, `checklist_id` (FK `onb_checklist on delete cascade`), `position` (`int`), `source_kind` (`TEMPLATE` | `ASSET_RETURN` | `MANUAL`), `title` (`varchar(200)`), `description` (`varchar(500)`), `assignee_kind` (`ROLE` | `EMPLOYEE`), `assignee_role_id` (`uuid`), `assignee_employee_id` (`uuid`), `asset_id` (`uuid`), `asset_code` (`varchar(40)`), `due_date` (`date`), `status` (`PENDING` | `DONE` | `SKIPPED`), `completed_at`, `completed_by_account_id`, `completed_by_email`, `note` (`varchar(500)`), `skip_reason` (`varchar(500)`), cột audit + `version`. Check constraints: `ck_onb_item_assignee` (khớp đúng 1 loại `ROLE`/`EMPLOYEE`), `ck_onb_item_skip_reason` (`(status = 'SKIPPED') = (skip_reason is not null and btrim(skip_reason) <> '')`), `ck_onb_item_asset` (`(source_kind = 'ASSET_RETURN') = (asset_id is not null)`). Partial unique index: `uq_onb_item_checklist_asset (checklist_id, asset_id) where asset_id is not null`.

2. **Sự kiện từ `employee` & mở rộng `AssetFacade`**:
   - Ở `vn.hrmpig.employee`: bổ sung các public event record `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`, `EmployeeTerminated`.
   - `EmployeeService.createRecord(...)` phát `EmployeeHired(groupId, companyId, employeeId, unitId, fullName, hireDate)` sau `save`.
   - `EmployeeService.recordLeaving(...)` phát `EmployeeLeavingRecorded(groupId, companyId, employeeId, unitId, fullName, leavingOn, reason)` sau `save`.
   - `EmployeeService.cancelLeaving(...)` phát `EmployeeLeavingCancelled(groupId, companyId, employeeId)` sau `save`.
   - `LeavingScheduler.apply(...)` phát `EmployeeTerminated(groupId, companyId, employeeId, today)` khi chuyển `TERMINATED`.
   - Ở `vn.hrmpig.asset.AssetFacade`: thêm `enum ReturnCondition { GOOD, BROKEN, LOST }`, `record ReturnOutcome(boolean released, String assetCode)`, và phương thức `returnFromChecklist(UUID companyId, UUID employeeId, UUID assetId, ReturnCondition condition, LocalDate date, String note, UUID actorAccountId, String actorEmail)`. `AssetService` kiểm tra tài sản thuộc `companyId`; nếu còn `IN_USE` và `holderEmployeeId.equals(employeeId)` thì gọi `asset.release(AssetRules.returned(...))` và ghi `AssetEventAction.RETURNED` vào `ast_asset_event`; nếu tài sản đã được thu hồi/chuyển người giữ từ trước thì trả `released = false` (idempotent, không ghi đè chủ mới).

3. **Nghiệp vụ `onboarding` (ADR-0010: `controller -> service -> repository` + `OnboardingFacade`)**:
   - `OnboardingTemplateService`: CRUD mẫu, kiểm tra từng việc bắt buộc có `assigneeKind` + `assigneeRoleId` (qua `IdentityFacade.roleExistsInCompany`) hoặc `assigneeEmployeeId` (qua `EmployeeFacade.summary`, cùng công ty & đang làm việc) — lỗi trả 422 `ONBOARDING_ASSIGNEE_REQUIRED` (AC2). Khi đánh dấu `isDefault = true`, tự bỏ cờ mặc định của mẫu cùng `(companyId, kind)` khác trong cùng transaction.
   - `OnboardingLifecycleService`:
     - `@EventListener on(EmployeeHired)`: tìm mẫu mặc định `active` loại `ONBOARDING`; nếu có thì tạo `onb_checklist(OPEN, hireDate)` và các `onb_item(TEMPLATE)` với `dueDate = hireDate.plusDays(dueOffsetDays)` (AC1).
     - `@EventListener on(EmployeeLeavingRecorded)`: nếu đã có checklist `OFFBOARDING` đang `OPEN` → cập nhật `referenceDate = leavingOn`, tính lại `dueDate` các việc `PENDING` (`TEMPLATE` + `ASSET_RETURN`) và bổ sung tài sản đang giữ mới từ `AssetFacade.heldBy(employeeId)`. Nếu chưa có checklist active → lấy mẫu mặc định `OFFBOARDING` (có thể null) + `AssetFacade.heldBy(employeeId)`; nếu có ít nhất 1 việc mẫu hoặc 1 tài sản đang giữ thì tạo `onb_checklist(OPEN, leavingOn)` cùng các việc mẫu và 1 việc `ASSET_RETURN` (`"Thu hồi " + code + " — " + name`, `dueDate = leavingOn`, phụ trách theo `assetReturnRoleId` hoặc vai trò `HR`) cho mỗi tài sản (AC3).
     - `@EventListener on(EmployeeLeavingCancelled)`: chuyển checklist `OFFBOARDING` đang `OPEN` sang `CANCELLED`.
     - `syncHeldAssets(UUID checklistId)`: cho phép HR đồng bộ thủ công nếu tài sản mới được cấp thêm sau khi khai báo nghỉ việc.
   - `OnboardingChecklistService`:
     - `completeItem(checklistId, itemId, CompleteItemRequest)`: kiểm tra quyền (`ONBOARDING:UPDATE` hoặc người phụ trách theo `assigneeEmployeeId`/`assigneeRoleId`), kiểm tra checklist `OPEN` và item `PENDING`. Nếu `sourceKind == ASSET_RETURN`: bắt buộc `returnCondition` (`GOOD` | `BROKEN` | `LOST`), gọi `AssetFacade.returnFromChecklist(...)`. Đánh dấu `DONE`, lưu actor/thời điểm/ghi chú.
     - `skipItem(checklistId, itemId, SkipItemRequest)`: bắt buộc `ONBOARDING:UPDATE` và `reason` non-blank, đánh dấu `SKIPPED`, lưu `skipReason` (AC5).
     - `closeChecklist(checklistId)`: bắt buộc `ONBOARDING:UPDATE`, khoá checklist kiểm tra tất cả `onb_item` không còn `PENDING` (và mọi `SKIPPED` có `skipReason` non-blank); nếu còn việc `PENDING` → ném `BusinessException(ONBOARDING_INCOMPLETE_ITEMS)` (`422`) kèm danh sách việc chưa xong (AC4); nếu hợp lệ → chuyển `CLOSED`, ghi `closedAt`/`closedBy` (AC5).
   - Endpoints REST (`/api/v1`, tag `onboarding` trong `docs/api/openapi.yaml`):
     - `GET/POST /companies/{companyId}/onboarding-templates`, `GET/PUT /onboarding-templates/{id}`, `GET /companies/{companyId}/onboarding-assignees`.
     - `GET /companies/{companyId}/checklists`, `GET /companies/{companyId}/onboarding-items/mine`, `GET /employees/{employeeId}/checklists`, `GET /checklists/{id}`.
     - `POST /checklists/{id}/items`, `POST /checklists/{id}/sync-assets`, `POST /checklists/{id}/items/{itemId}/complete`, `POST /checklists/{id}/items/{itemId}/skip`, `POST /checklists/{id}/close`.
   - `OnboardingDevSeed` (`order = 60`, `@DevSeedOnly`): seed 1 mẫu `ONBOARDING` và 1 mẫu `OFFBOARDING` mặc định cho các công ty demo.

4. **Frontend (`frontend/src/features/onboarding/` & tích hợp UI)**:
   - Chạy `kit-run apigen` sinh type vào `frontend/src/shared/api/schema.d.ts`.
   - Tạo `features/onboarding/`:
     - `ChecklistTemplatesPage.tsx` (`/onboarding-templates`): tab Tiếp nhận / Nghỉ việc, danh sách mẫu, modal tạo/sửa mẫu với danh sách việc (Tiêu đề, Phụ trách: Vai trò / Nhân viên cụ thể, Hạn ± ngày), thông báo lỗi trường rõ ràng khi thiếu người phụ trách (AC2).
     - `ChecklistsPage.tsx` (`/checklists`): tab "Việc của tôi" và "Tất cả checklist", lọc loại/trạng thái, cột tiến độ `x/y`.
     - `ChecklistDetailPage.tsx` (`/checklists/:id`): tiêu đề + tiến độ, bảng việc `[Việc | Phụ trách | Hạn | Trạng thái | Hành động]`, modal hoàn thành thu hồi tài sản (chọn tình trạng `Tốt` / `Hỏng` / `Mất`, ngày, ghi chú), modal bỏ qua nhập lý do bắt buộc, nút `[Đóng hồ sơ nghỉ việc]` (hoặc `[Đóng checklist]`) hiển thị alert danh sách việc chưa xong nếu 422.
     - `EmployeeChecklistsTab.tsx` (export qua `features/onboarding/index.ts`): nhúng thành tab "Checklist" trên `EmployeePage.tsx` để HR/người phụ trách xem và xử lý checklist tiếp nhận/nghỉ việc + đóng hồ sơ nghỉ việc ngay trên hồ sơ nhân viên.
   - Đủ 4 trạng thái UI (empty, loading, error, success), hỗ trợ `i18n` (`vi.ts` / `en.ts`), cập nhật `paths.ts`, `navigation.ts`, `router.tsx`, `useAccess.ts`.

### Alternatives considered
1. **Nghe sự kiện `employee` bằng `@EventListener` đồng bộ vs `@ApplicationModuleListener` (outbox async)**: chọn `@EventListener` đồng bộ trong cùng transaction tạo nhân viên / khai báo nghỉ việc vì `NewEmployeePage` chuyển hướng ngay sang `/employees/:id` sau `201` và `LeavingPanel` làm mới dữ liệu ngay sau `204`; xử lý đồng bộ giúp checklist xuất hiện tức thì, không bị race condition hay cần polling.
2. **Đóng hồ sơ nghỉ việc tại `onb_checklist` (`OPEN -> CLOSED`) vs chặn `LeavingScheduler` (`EmployeeStatus.TERMINATED`)**: chọn chặn đóng ở `onb_checklist` (khớp wireframe `[Đóng hồ sơ nghỉ việc]` trong US-47 và bước 5 UC-28 "HR đóng checklist") vì `LeavingScheduler` phải khoá quyền đăng nhập nhân viên nghỉ việc đúng ngày theo BR-41; nếu khoá tài khoản bị chặn bởi một đầu việc IT chưa tick thì sẽ tạo lỗ hổng bảo mật.
3. **Lưu việc của mẫu trong `jsonb` trên `onb_template` vs tạo bảng con `onb_template_item`**: chọn `jsonb` trên `onb_template` để giữ đúng 3 bảng `onb_template`, `onb_checklist`, `onb_item` đã chốt ở `docs/architecture/data-model.md`, vẫn validate đủ vai trò/nhân viên và offset ở tầng service.

### Touches
- **Backend**:
  - `backend/src/main/resources/db/migration/V202612161500__iam_add_onboarding_permission.sql`, `V202612161510__onboarding_module.sql`
  - `backend/src/main/java/vn/hrmpig/identity/`: `Feature.java`, `IdentityFacade.java`, `internal/entity/RoleTemplate.java`, `internal/service/IdentityFacadeImpl.java`
  - `backend/src/main/java/vn/hrmpig/employee/`: `EmployeeHired.java`, `EmployeeLeavingRecorded.java`, `EmployeeLeavingCancelled.java`, `EmployeeTerminated.java`, `internal/service/EmployeeService.java`, `internal/service/LeavingScheduler.java`
  - `backend/src/main/java/vn/hrmpig/asset/`: `AssetFacade.java`, `internal/service/AssetService.java`
  - `backend/src/main/java/vn/hrmpig/onboarding/`: `package-info.java`, `OnboardingFacade.java`, `ChecklistKind.java`, `ChecklistStatus.java`, `internal/entity/*`, `internal/repository/*`, `internal/dto/*`, `internal/service/*`, `internal/controller/*`
  - `backend/src/test/java/vn/hrmpig/onboarding/`: unit tests (`OnboardingRulesTest`) & integration tests (`OnboardingTemplateIntegrationTest`, `OnboardingChecklistIntegrationTest`)
- **API Contract**: `docs/api/openapi.yaml` (tag `onboarding`, schema `Feature` thêm `ONBOARDING`), `frontend/src/shared/api/schema.d.ts` (generated)
- **Frontend**:
  - `frontend/src/features/onboarding/` (`index.ts`, `api/*`, `components/*`, `pages/*`, `__tests__/*`)
  - `frontend/src/features/employee/pages/EmployeePage.tsx` (thêm tab Checklist import qua `../../onboarding`)
  - `frontend/src/features/access/api/useAccess.ts`, `frontend/src/shared/paths.ts`, `frontend/src/app/navigation.ts`, `frontend/src/app/router.tsx`, `frontend/src/shared/i18n/{vi,en}.ts`
- **Living docs (khi finish)**: `docs/modules/onboarding.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`

### Risks
- **Ràng buộc module & vòng phụ thuộc**: `ModularityTest` và `ArchitectureTest` sẽ fail nếu `onboarding` chạm `asset.internal.*` hoặc `employee` phụ thuộc `onboarding`; frontend `.dependency-cruiser.cjs` sẽ fail nếu `features/onboarding` import ngược `features/employee`. Khắc phục: mọi giao tiếp qua `AssetFacade` / public events của `employee`; `EmployeePage` import `EmployeeChecklistsTab` một chiều từ `features/onboarding/index.ts`.
- **RLS & bảo mật dữ liệu (ADR-0003)**: thiếu `group_id`/`company_id` hoặc chính sách `app_company_visible` trên bất kỳ bảng `onb_*` nào sẽ làm lọt dữ liệu giữa công ty. Khắc phục: bật RLS cho cả 3 bảng và có integration test cô lập đa công ty (404).
- **Xung đột đồng thời / trùng lặp checklist**: gọi `recordLeaving` song song hoặc sửa mẫu cùng lúc. Khắc phục: partial unique index `uq_onb_checklist_active`, `uq_onb_item_checklist_asset`, `@Version` trên `onb_template`/`onb_checklist`/`onb_item`, kiểm tra trong test tích hợp.
- **Test Vitest + Ant Design**: hạn chế timeout bằng config Vitest sẵn có (15s) và chỉ render component tối thiểu theo từng ca kiểm thử.

### Slices
1. **Slice 1 (~350 LOC): Quyền `ONBOARDING`, sự kiện `employee`, mở rộng `AssetFacade` & Flyway migrations** — `Feature.ONBOARDING`, `RoleTemplate`, `IdentityFacade`, 4 event records của `employee`, `AssetFacade.returnFromChecklist`, 2 file SQL migration (`iam` + `onboarding`). Xác minh: `kit-run typecheck` + `kit-run arch` + test cũ của `employee`/`asset`/`identity`.
2. **Slice 2 (~450 LOC): Domain `onboarding` & quản lý mẫu (`onb_template`) + OpenAPI phần mẫu** — `package-info.java`, `ChecklistTemplate`, `Checklist`, `ChecklistItem`, repositories, `OnboardingTemplateService`, `OnboardingController` (template + assignees), unit tests + IT cho AC2. Xác minh: `kit-run api` + `kit-run test` (targeted).
3. **Slice 3 (~480 LOC): Tự sinh checklist khi tạo nhân viên / khai báo nghỉ việc & thực thi / bỏ qua / đóng hồ sơ** — `OnboardingLifecycleService` (`@EventListener` cho `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`), `OnboardingChecklistService` (`completeItem` + `AssetFacade.returnFromChecklist`, `skipItem`, `closeChecklist`, `syncHeldAssets`), `OnboardingFacade`, `OnboardingDevSeed`, OpenAPI phần checklist + `kit-run apigen`. Xác minh: `kit-run api` + `OnboardingChecklistIntegrationTest` chứng minh AC1, AC3, AC4, AC5 và RLS.
4. **Slice 4 (~450 LOC): Frontend khung feature `onboarding` & trang quản lý mẫu** — `useOnboarding.ts`, `errors.ts`, `paths.ts`, `navigation.ts`, `router.tsx`, `useAccess.ts`, `i18n`, `ChecklistTemplatesPage.tsx` + Vitest test AC2. Xác minh: `kit-run lint` + `kit-run typecheck` + `kit-run arch`.
5. **Slice 5 (~480 LOC): Frontend trang danh sách/chi tiết checklist, thu hồi tài sản & tab Checklist trên `EmployeePage`** — `ChecklistsPage.tsx`, `ChecklistDetailPage.tsx`, `EmployeeChecklistsTab.tsx`, tích hợp tab vào `EmployeePage.tsx` + Vitest tests cho AC1, AC3, AC4, AC5 (4 trạng thái UI). Xác minh: `kit-run check` + `kit-run test`.
6. **Slice 6 (~150 LOC): Living docs & tổng kiểm thử** — cập nhật `docs/modules/onboarding.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, review mã nguồn (`kit-review`), `kit-task verify`.

## 4. Test plan
<!-- Link docs/qa/TASK-072.md (create: .agent/scripts/kit-new testplan TASK-072) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
Xem chi tiết bộ ca kiểm thử (bao gồm AC1–AC5, boundary, negative, state, concurrency, RLS/security, architecture) tại `docs/qa/TASK-072.md`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Cài đặt Slice 1: cập nhật `Feature.ONBOARDING`, `RoleTemplate`, `IdentityFacade`, phát các sự kiện `EmployeeHired`/`EmployeeLeavingRecorded`/`EmployeeLeavingCancelled`/`EmployeeTerminated`, bổ sung `AssetFacade.returnFromChecklist`, viết Flyway migrations `onb_*` + `iam` và chạy `kit-run arch` + `kit-run test` (targeted) → `kit-task checkpoint`.
2. Cài đặt Slice 2: viết entities/repositories `onb_*`, `OnboardingTemplateService`, `OnboardingRulesTest` + `OnboardingTemplateIntegrationTest` (red → green cho AC2), cập nhật phần mẫu trong `docs/api/openapi.yaml` → `kit-run check` + `kit-task checkpoint`.
3. Cài đặt Slice 3: viết `OnboardingLifecycleService`, `OnboardingChecklistService`, `OnboardingFacade`, `OnboardingDevSeed`, `OnboardingChecklistIntegrationTest` (red → green cho AC1, AC3, AC4, AC5, RLS, concurrency), hoàn thiện `docs/api/openapi.yaml` + chạy `kit-run apigen` → `kit-run check` + `kit-task checkpoint`.
4. Cài đặt Slice 4: dựng `features/onboarding` (hooks, routes, menu, `useAccess`, `i18n`, `ChecklistTemplatesPage`) + Vitest test AC2 (red → green) → `kit-run check` + `kit-task checkpoint`.
5. Cài đặt Slice 5: dựng `ChecklistsPage`, `ChecklistDetailPage`, `EmployeeChecklistsTab`, nhúng tab vào `EmployeePage.tsx` + Vitest tests AC1, AC3, AC4, AC5 (red → green) → `kit-run check` + `kit-task checkpoint`.
6. Cài đặt Slice 6: cập nhật `docs/modules/onboarding.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, chạy `kit-task verify` và hoàn tất review → `kit-task checkpoint`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
Hoàn thành trọn gói module `onboarding` (`US-46`, `US-47`, `UC-28`, `BR-37`, `FR-48`, `FR-56`, `FR-57`):
- **Backend**:
  - Quyền `Feature.ONBOARDING` + backfill `V202612161500__iam_add_onboarding_permission.sql`, `IdentityFacade` (`companyTemplateRoleId`, `companyRoles`, `roleNamesByIds`).
  - Sự kiện công khai `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`, `EmployeeTerminated` từ `employee`, và `AssetFacade.returnFromChecklist` (`AssetFacadeImpl`, `ChecklistAssetReturner`).
  - Migration `V202612161510__onboarding_module.sql` (`onb_template`, `onb_checklist`, `onb_item` kèm RLS `app_company_visible`).
  - `OnboardingTemplateService`, `OnboardingLifecycleService`, `OnboardingChecklistService`, `OnboardingGuard` (kiểm quyền theo công ty + `caller.reaches(...)`), `OnboardingDevSeed`, `OnboardingFacadeImpl`, REST controllers và `docs/api/openapi.yaml`.
- **Frontend**:
  - Sinh `frontend/src/shared/api/schema.d.ts`, dựng `frontend/src/features/onboarding/` (`ChecklistTemplatesPage`, `TemplateFormModal`, `ChecklistsPage`, `ChecklistDetailPage`, `ChecklistPanel`, `EmployeeChecklistsTab`), gắn tab `Checklist` vào `EmployeePage`, cập nhật `navigation.ts`, `router.tsx`, `useAccess.ts`, `paths.ts`, `i18n` (`vi.ts`, `en.ts`).
- **Xác minh (`.agent/scripts/kit-run testcov`)**:
  - Backend Surefire: 218/218 unit + ArchUnit/Modularity tests pass (`OnboardingRulesTest`: 3).
  - Backend Failsafe: 307/307 integration tests pass (`OnboardingChecklistIntegrationTest`: 9, `OnboardingTemplateIntegrationTest`: 5).
  - JaCoCo coverage (`-Dcoverage.min=0.70`): đạt ngưỡng (`All coverage checks have been met`).
  - Frontend Vitest + `c8 --check-coverage --lines 70`: 51/51 test files, 258/258 tests pass (`templates.test.tsx`: 2, `checklists.test.tsx`: 3).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/onboarding.md`, `docs/modules/employee.md`, `docs/modules/asset.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thêm trường PII mới; RLS và phạm vi dữ liệu tuân theo thiết kế sẵn có ở `docs/security/THREAT-MODEL.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ domain mới |
| Architecture / module boundaries | n/a — `onboarding` đã được khai báo sẵn trong `.agent/rules/project/modules.md` và `docs/architecture/SOLUTION.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — không có quyết định kiến trúc liên dự án mới ngoài phạm vi `docs/adr/` hiện có |

## Risks / rollback notes

## Progress log
- 2026-12-16 — merged in PR #65 (merge commit 21b73be); closed and archived
- 2026-12-16 19:41 — finished, PR to develop
- 2026-12-16 19:36 — checkpoint cp-8: record self-review for TASK-072
- 2026-12-16 19:36 — Review: BLOCKER 0 · MAJOR 2 fixed · MINOR 1 fixed — self-review [code 519ce9e0a530]
- 2026-12-16 19:36 — checkpoint cp-7: Slice 6: self-review fixes, living docs and QA refs
- 2026-12-16 19:26 — checkpoint cp-6: Slice 5: frontend checklists UI & EmployeePage tab
- 2026-12-16 17:53 — checkpoint cp-5: Slice 4: frontend onboarding templates UI
- 2026-12-16 17:44 — checkpoint cp-4: Slice 3: lifecycle listeners, checklist actions, AssetFacade return, OpenAPI + apigen
- 2026-12-16 17:33 — checkpoint cp-3: Slice 2: onboarding domain, template CRUD & validation tests
- 2026-12-16 17:26 — checkpoint cp-2: Slice 1: Feature.ONBOARDING, employee events, AssetFacade return, Flyway migrations
- 2026-12-16 17:19 — Plan approved by Tùng Nguyễn
- 2026-12-16 16:51 — checkpoint cp-1: plan §1-§4 va docs/qa/TASK-072.md
- 2026-12-16 15:47 — started in worktree ../HRM-TASK-072 on feature/TASK-072-mau-va-checklist-tiep-nhan-nghi-viec (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
