---
id: TASK-018
title: Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm
status: done
type: feature
priority: P2
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-017]
assignee:
branch: feature/TASK-018-truong-tuy-chinh-cho-ho-so-dieu-chuyen-v
worktree: ../HRM-TASK-018
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-13 23:13
started: 2026-12-13
done: 2026-12-14
---
# TASK-018 — Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm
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
Trường tuỳ chỉnh cho hồ sơ. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-03 (Khai báo trường tuỳ chỉnh cho hồ sơ, `docs/ba/stories/US-03-khai-bao-truong-tuy-chinh-cho-ho-so.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-019 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Điều chuyển và kiêm nhiệm.
TASK-019 — Source: US-04 (Điều chuyển và kiêm nhiệm, `docs/ba/stories/US-04-dieu-chuyen-va-kiem-nhiem.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).
Thêm: FR-06 phần "quá trình công tác" trong "Hồ sơ của tôi" (RTM giao TASK-018). FR-04, FR-05; BR-05, BR-07.

Facts (đọc code, 2026-12-13):
- `emp_employee` giữ `company_id`, `unit_id`, `job_title`, `manager_id` trực tiếp; chưa có bảng quá trình công tác hay trường tuỳ chỉnh.
- Nhiều module đọc đơn vị hiện tại của nhân viên (identity `AccessService`, workflow `ApproverResolver`, attendance,
  document) → giữ `emp_employee.unit_id/job_title/manager_id` là "vị trí chính hiện tại", lịch sử nằm ở bảng mới.
- `EmployeeService.update` đã từ chối đổi công ty (`EMPLOYEE_COMPANY_CHANGE`, "is a transfer"); hiện vẫn cho đổi đơn vị,
  chức danh, quản lý ngay trên form.
- `EmployeeRequest` dùng chung cho tạo, sửa và nhập Excel (TASK-021).
- Lỗi theo trường: RFC 9457 `errors[] {field, message}` (`GlobalExceptionHandler`).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — khai báo trường, điều chuyển, kiêm nhiệm: `EMPLOYEES:UPDATE` ở công ty + với tới hồ sơ (và đơn vị
  đích); xem: `EMPLOYEES:VIEW`; nhân viên xem quá trình công tác của mình (FR-06). Thiếu quyền → 403, ngoài phạm vi → 404 (Q4).
- [x] Data & validation — trường: tên ≤ 100, duy nhất trong công ty (không phân biệt hoa thường, trong số trường đang dùng);
  kiểu TEXT (≤ 500 ký tự) / NUMBER (số thập phân) / DATE (ISO) / SELECT (1 giá trị, 1–50 lựa chọn ≤ 100 ký tự); ≤ 30 trường đang
  dùng mỗi công ty. Công tác: ngày hiệu lực bắt buộc, đơn vị cùng công ty, chức danh ≤ 100, quản lý như hồ sơ (Q1, Q4).
- [x] Edge cases — 2 điều chuyển cùng lúc: khoá hàng `emp_employee`; chỉ 1 điều chuyển chờ; không chèn vào giữa lịch sử (Q2);
  bật "bắt buộc" khi đã có hồ sơ trống: chỉ kiểm ở lần lưu sau (Q4); trường ẩn: giữ giá trị, không kiểm.
- [x] Errors — 422 `EMPLOYEE_CUSTOM_VALUE` (errors theo `customValues.<id>`), 409 `EMPLOYEE_CUSTOM_FIELD_EXISTS`, 422
  `EMPLOYEE_CUSTOM_FIELD` (đổi kiểu, quá 30, lựa chọn sai), 422 `EMPLOYEE_ASSIGNMENT_COMPANY` (AC5), 422
  `EMPLOYEE_TRANSFER_DATE`, 409 `EMPLOYEE_TRANSFER_PENDING`, 422 `EMPLOYEE_TRANSFER_REQUIRED` (sửa đơn vị trên form).
- [x] Numbers — ≤ 30 trường/công ty; lịch sử công tác vài chục dòng/người → không phân trang; job áp dụng điều chuyển 00:05 hằng ngày.
- [x] State — dòng công tác chính: đã áp dụng (start ≤ hôm nay) / chờ hiệu lực (start > hôm nay, huỷ được) / đã kết thúc
  (có end_date). Kiêm nhiệm: đang giữ / đã kết thúc. Trường: đang dùng / đã ẩn (không bật lại trong task này).
- [x] Integrations — n/a: không gọi ngoài; module khác tiếp tục đọc `emp_employee.unit_id` (đơn vị chính hiện tại).
- [x] Scope — xem "Out of scope".

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Điều chuyển sang công ty khác? | CONFIRMED: chỉ trong cùng công ty; sang công ty khác = nghỉ ở công ty cũ + hồ sơ mới (làm sau) | Tùng Nguyễn, 2026-12-13 |
| Q2 | Ngày hiệu lực điều chuyển? | CONFIRMED: ≥ ngày bắt đầu dòng chính hiện tại; ≤ hôm nay áp dụng ngay; tương lai chờ, job 00:05 áp dụng; tối đa 1 điều chuyển chờ, huỷ được trước ngày hiệu lực | Tùng Nguyễn, 2026-12-13 |
| Q3 | Kiêm nhiệm ảnh hưởng phạm vi dữ liệu/duyệt? | CONFIRMED: chỉ ghi nhận; phạm vi dữ liệu, người duyệt, ca làm theo đơn vị chính | Tùng Nguyễn, 2026-12-13 |
| Q4 | Ai khai báo trường, sửa định nghĩa? | CONFIRMED: EMPLOYEES:UPDATE; đổi tên/bắt buộc/thứ tự/thêm lựa chọn, không đổi kiểu; xoá = ẩn giữ giá trị; ≤ 30 trường; danh sách chọn 1 giá trị; bắt buộc kiểm ở lần lưu sau; không có trong file nhập Excel | Tùng Nguyễn, 2026-12-13 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi là HR công ty A When tôi thêm trường "Size áo" kiểu danh sách chọn (S, M, L) Then form hồ sơ của công ty A có trường "Size áo"
- [x] AC2 — Given trường "Size áo" đánh dấu bắt buộc When tôi lưu hồ sơ bỏ trống trường này Then hệ thống báo lỗi tại trường "Size áo" (negative)
- [x] AC3 — Given công ty B không khai báo "Size áo" When HR công ty B mở hồ sơ Then không thấy trường "Size áo" (negative)
- [x] AC4 — Given nhân viên X thuộc phòng Kế toán When tôi điều chuyển X sang phòng Kinh doanh hiệu lực 01/02 Then từ 01/02 X thuộc Kinh doanh và quá trình công tác vẫn giữ dòng Kế toán
- [x] AC5 — Given X thuộc công ty A When tôi gán kiêm nhiệm cho X ở một đơn vị của công ty B Then hệ thống từ chối vì kiêm nhiệm chỉ trong cùng công ty (negative)

## Out of scope
- Điều chuyển sang công ty khác (Q1); kiêm nhiệm tính vào phạm vi dữ liệu / người duyệt (Q3).
- Trường tuỳ chỉnh trong file nhập Excel (Q4): nhập Excel không kiểm trường tuỳ chỉnh bắt buộc.
- Bật lại trường đã ẩn; xoá hẳn giá trị; trường nhiều giá trị.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
**Trường tuỳ chỉnh (US-03)**
- Bảng `emp_custom_field` (group_id, company_id, name, type TEXT/NUMBER/DATE/SELECT, options jsonb, required, position,
  active, audit, version; unique `(company_id, lower(name)) where active`; RLS `app_company_visible`).
- Giá trị: cột `emp_employee.custom_values jsonb` (`{fieldId: "giá trị"}`) — không cần bảng EAV, đọc cùng hồ sơ.
- `CustomFieldService`: list/add/update/hide; luật Q4. `CustomValueValidator`: với các trường đang dùng của công ty, kiểm
  bắt buộc, kiểu, lựa chọn; id lạ (công ty khác, không tồn tại) → lỗi; trường ẩn giữ giá trị cũ. Lỗi 422 có `errors[]` theo
  `customValues.<id>` → frontend hiện tại ô. Nhập Excel gọi `create` với `customValues` rỗng và bỏ kiểm bắt buộc.
- `EmployeeRequest.customValues` (tuỳ chọn), `EmployeeProfile.customValues`; audit ghi tên trường `CUSTOM_VALUES`.
- API: `GET/POST /api/v1/employees/custom-fields?companyId=`, `PUT/DELETE /api/v1/employees/custom-fields/{id}`.

**Quá trình công tác (US-04, FR-05, FR-06)**
- Bảng `emp_assignment` (employee_id, company_id, kind PRIMARY/CONCURRENT, unit_id, job_title, manager_id, start_date,
  end_date, audit, version; RLS). Migration tạo 1 dòng PRIMARY cho mỗi hồ sơ hiện có (start = hire_date).
- `emp_employee.unit_id/job_title/manager_id` = vị trí chính hiện tại (giữ nguyên cho module khác). Tạo hồ sơ → dòng PRIMARY đầu.
  Sửa hồ sơ đổi đơn vị/chức danh/quản lý → 422 `EMPLOYEE_TRANSFER_REQUIRED` (nhập Excel chỉ tạo mới nên không ảnh hưởng).
- `AssignmentService.transfer(employeeId, date, unit, title, manager)`: khoá hàng nhân viên; date > start dòng chính đang/đã
  áp dụng gần nhất và ≥ ngày vào làm; không có điều chuyển chờ; đơn vị thuộc cùng công ty và trong phạm vi người làm. Dòng chính cũ
  `end_date = date − 1`; date ≤ hôm nay → cập nhật `emp_employee` ngay; tương lai → chờ.
- `cancel(assignmentId)`: chỉ điều chuyển chờ; mở lại dòng trước (`end_date = null`).
- `@Scheduled` 00:05 `applyDueTransfers(today)`: toàn tập đoàn (như quét hợp đồng), áp dụng dòng chờ tới ngày; chạy lại an toàn.
- Kiêm nhiệm: `addConcurrent` (đơn vị cùng công ty — AC5, chức danh, từ ngày, đến ngày tuỳ chọn), `endConcurrent`; không đổi
  vị trí chính (Q3).
- API: `GET /employees/{id}/assignments`, `POST /employees/{id}/transfers`, `POST /employees/{id}/concurrent-posts`,
  `PUT /assignments/{id}` (kết thúc kiêm nhiệm), `DELETE /assignments/{id}` (huỷ điều chuyển chờ), `GET /employees/me/assignments`.
- Audit `ASSIGNMENT` CREATE/UPDATE. Dữ liệu mẫu: trường "Size áo" + 1 điều chuyển và 1 kiêm nhiệm cho công ty mẫu.

**Frontend**
- Trang "Trường tuỳ chỉnh" (`/employees/custom-fields`, menu Nhân sự, `EMPLOYEES:UPDATE`): bảng + modal thêm/sửa.
- Form hồ sơ: mục "Thông tin khác" sinh ô theo kiểu; ô đơn vị/chức danh/quản lý chỉ đọc khi sửa (nút "Điều chuyển").
- Hồ sơ nhân viên: tab "Quá trình công tác" (bảng theo wireframe US-04, nhãn Chính/Kiêm nhiệm/Chờ hiệu lực, nút Điều
  chuyển, Kiêm nhiệm, huỷ, kết thúc). "Hồ sơ của tôi": tab chỉ xem + trường tuỳ chỉnh chỉ xem.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Giá trị trường tuỳ chỉnh ở bảng EAV `emp_custom_value` — thua: luôn đọc cùng hồ sơ, ≤ 30 giá trị, không cần truy vấn
  theo giá trị; jsonb gọn hơn và lưu cùng optimistic lock của hồ sơ.
- Bỏ `unit_id` trên `emp_employee`, tính đơn vị hiện tại từ `emp_assignment` — thua: sửa mọi module đang đọc
  `unit_id` (identity, workflow, attendance, document) và chậm hơn; giữ cột làm bản sao vị trí chính hiện tại.
- Áp dụng điều chuyển tương lai lúc đọc (không job) — thua: module khác đọc thẳng `unit_id`, sẽ thấy đơn vị cũ.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- DB: 2 migration (`emp_custom_field`, `emp_assignment` + backfill, cột `emp_employee.custom_values`).
- Backend employee: entity/repository/service/controller mới; `EmployeeService` (create/update), `EmployeeRequest`,
  `EmployeeProfile`, mapper, `EmployeeErrorCode`, import runner (bỏ kiểm bắt buộc), dev seed. Organization facade: kiểm đơn vị
  thuộc công ty (đã có `guard.checkUnit`).
- `docs/api/openapi.yaml` + `schema.d.ts`; `docs/modules/employee.md`; `docs/architecture/data-model.md`; RTM; QA.
- Frontend employee: form, trang hồ sơ, hồ sơ của tôi, trang mới, menu, i18n.
- Người phụ thuộc: identity/workflow/attendance/document đọc `unit_id` — nay đổi theo ngày hiệu lực thay vì lúc sửa form.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Backfill dòng công tác cho dữ liệu đang có: migration đơn giản (1 dòng/hồ sơ), test migration bằng Testcontainers.
- Form sửa hồ sơ không còn đổi đơn vị: test cũ của TASK-017 sửa đơn vị qua PUT sẽ phải đổi sang điều chuyển.
- Job 00:05 không chạy (máy tắt) → lần chạy sau áp dụng mọi dòng tới hạn (`start_date ≤ hôm nay`), không mất.
- Rollback: revert PR; migration chỉ thêm bảng/cột.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. Trường tuỳ chỉnh backend: migration, định nghĩa + kiểm giá trị trên hồ sơ, OpenAPI, test TC-01…TC-05.
2. Quá trình công tác backend: migration + backfill, điều chuyển/kiêm nhiệm/huỷ, job, chặn sửa đơn vị, của tôi, TC-06…TC-10.
3. Frontend: trang trường tuỳ chỉnh, form hồ sơ động, tab quá trình công tác, hồ sơ của tôi, TC-11…TC-13.
4. Dữ liệu mẫu, tài liệu module, data model, RTM, review.

## 4. Test plan
<!-- Link docs/qa/TASK-018.md (create: .agent/scripts/kit-new testplan TASK-018) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-018.md — TC-01…TC-13 (backend integration `CustomFieldIntegrationTest`, `AssignmentIntegrationTest`; frontend
`customFields.test.tsx`, `assignments.test.tsx`).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Custom fields backend: `emp_custom_field` + `emp_employee.custom_values`, `CustomFieldService`, `CustomValues`, API, tests.
2. Work history backend: `emp_assignment` (+ backfill), `AssignmentService`, `PostRules`, `PostMover`, `TransferScheduler`,
   profile edit refuses post changes, `OrganizationFacade.unitNames`, API; TASK-026 manager tests moved to the transfer endpoint.
3. Frontend: custom fields page + menu, "Thông tin khác" in form and details, post fields locked on edit, "Quá trình công
   tác" tab (transfer, concurrent post, end, cancel) in the record and "Hồ sơ của tôi".
4. Dev seed ("Size áo", 1 transfer, 1 concurrent post per company), docs, QA statuses.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Behaviour.** HR defines up to 30 custom fields per company (TEXT, NUMBER, DATE, single SELECT; type locked, hide keeps
values) and fills them in the record form ("Thông tin khác"); required ones are checked on the next save, not on Excel
import. Unit, title and direct manager now change only through a transfer inside the company (past date applies at once,
future date by the 00:05 job, one pending at a time, cancellable); concurrent posts are recorded only. Employees see their
own work history and custom values in "Hồ sơ của tôi".

**Deviation from plan.** `custom_values` / `options` are JSON in `text` columns, not `jsonb` (Jackson 3 has no Hibernate JSON
mapper here; values are never queried). Cancelling a pending row is audited as `UPDATE CANCELLED` because `audit_log` has no
DELETE action. The `Assignment` schema name was taken (role assignment) → API schema `WorkAssignment`. Q2 reads
"≥ ngày bắt đầu dòng chính hiện tại"; the code requires strictly **after** it (the same day would give the old post zero days
and break the one-main-post-per-day rule).

**Review fixes (code-reviewer).** "Today" and the 00:05 job use Vietnam time (`WorkDay`); the first main post cannot be
cancelled and never counts as a pending transfer (future hire date); stale edits answer 409 before the transfer rule; the
target-unit check ignores "self" scope; ending/cancelling a row also needs reach to the row's unit; the previous row's
end/start changes are audited; a hire-date change cannot leave a concurrent post before it; a unit named in any history row
cannot be deleted (409 `UNIT_HAS_EMPLOYEES` instead of an FK error); terminated employees get no new post.

**Verified.** Backend: all `*IntegrationTest` (incl. `CustomFieldIntegrationTest`, `AssignmentIntegrationTest`,
`EmployeeIntegrationTest`, `DevSeedIntegrationTest`) and unit tests green; frontend `vitest run` 159/159; `kit-run
format_check lint typecheck arch api` OK.

**Docs.** `docs/modules/employee.md`, `docs/architecture/data-model.md`, `docs/api/openapi.yaml` (+ `schema.d.ts`),
`docs/ba/RTM.md` (FR-04, FR-05, FR-06 done), `docs/qa/TASK-018.md`.

**Follow-ups.** Transfers between companies stay out of scope (Q1).

## Risks / rollback notes
- Rollback: revert the PR; migrations only add tables/columns (`emp_custom_field`, `emp_assignment`, `custom_values`), so the
  old code runs on the new schema. Data entered in the new tables would stay unused.
- Profile edits that change unit/title/manager are now refused (422 `EMPLOYEE_TRANSFER_REQUIRED`): any other client that
  relied on it must use `POST /employees/{id}/transfers`.

## Progress log
- 2026-12-14 14:10 — checkpoint cp-6: Rename shared employee fixtures to spec so depcruise treats them as test code
- 2026-12-14 14:05 — checkpoint cp-5: Shared employee test fixtures to cut duplicated code
- 2026-12-14 13:47 — finished, PR to develop
- 2026-12-14 13:43 — checkpoint cp-4: Review recorded, acceptance criteria proven
- 2026-12-14 13:38 — Review: BLOCKER 0 · MAJOR 2 fixed · MINOR 7 fixed — by code-reviewer [code 0337cfe80c42]
- 2026-12-14 13:37 — checkpoint cp-3: Review fixes: VN date, first post, scope checks, audit, unit delete; docs
- 2026-12-14 13:26 — checkpoint cp-2: Custom fields, transfers and concurrent posts: backend, API, UI, seed
- 2026-12-13 23:13 — checkpoint cp-1: Plan and test plan approved
- 2026-12-13 23:13 — Plan approved by Tùng Nguyễn
- 2026-12-13 23:01 — started in worktree ../HRM-TASK-018 on feature/TASK-018-truong-tuy-chinh-cho-ho-so-dieu-chuyen-v (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
