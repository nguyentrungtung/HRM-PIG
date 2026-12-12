---
id: TASK-026
title: Cấu hình loại đơn + Luồng phê duyệt có điều kiện
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G2
change: 
depends_on: [TASK-017]
assignee:
branch: feature/TASK-026-cau-hinh-loai-don-luong-phe-duyet-co-die
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-11 21:16
started: 2026-12-11
done: 2026-12-11
---
# TASK-026 — Cấu hình loại đơn + Luồng phê duyệt có điều kiện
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
Cấu hình loại đơn. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-11 (Cấu hình loại đơn, `docs/ba/stories/US-11-cau-hinh-loai-don.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-027 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Luồng phê duyệt có điều kiện.
TASK-027 — Source: US-12 (Cấu hình luồng phê duyệt có điều kiện, `docs/ba/stories/US-12-cau-hinh-luong-phe-duyet-co-dieu-kien.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

**Bài toán.** HR công ty cần một danh mục loại đơn (bộ mẫu BR-09 + loại tự tạo với trường tự chọn) và, cho mỗi loại, một luồng
duyệt tuần tự có điều kiện (BR-10). Đây là task mở module `workflow` (chưa có code). Gửi/duyệt đơn thật là TASK-028; ở task này
luồng được kiểm bằng một hàm **xác định chuỗi người duyệt** (dùng lại nguyên vẹn ở TASK-028) và màn "xem trước luồng".

**Đã đọc / đo (2026-12-11):**
- Module `workflow` chưa có trong `backend/src/main/java/vn/hrmpig/` (hiện có: shared, audit, organization, identity, employee).
  Bảng dự kiến (`.agent/rules/project/modules.md`): `wf_request_type`, `wf_route_step`, `wf_request`, `wf_approval`, `wf_delegation`;
  `workflow` được phụ thuộc shared, audit, organization, identity, employee.
- **Chưa có "trưởng đơn vị"**: `org_unit` (V202612100900__organization.sql) không có cột trưởng đơn vị; TASK-013 hẹn chuyển sang
  TASK-017 nhưng TASK-017 không làm (RTM dòng G1/FR-01: "trưởng đơn vị → TASK-017"). **Chưa có "quản lý trực tiếp"**: `emp_employee`
  (V202612102000__employee.sql) không có cột quản lý. Cả hai đều cần cho AC4–AC7 → task này phải bổ sung.
- Module `employee` chưa có Facade công khai (gốc module chỉ có `EmployeeStatus`, `Gender`) → cần `EmployeeFacade` cho workflow.
- Quyền: `Feature.REQUESTS` đang mang nghĩa *gửi/xem/duyệt đơn* (mẫu Nhân viên có `REQUESTS:CREATE` = gửi đơn; mẫu HR chỉ có
  `REQUESTS:VIEW/APPROVE`) → chưa có quyền nào cho *cấu hình loại đơn*.
- Sự kiện `organization.CompanyCreated` đã có; `identity.RoleTemplateService` nghe nó để tạo 4 vai trò mẫu — cùng cách cho bộ loại đơn mẫu.
- Kiểm quyền theo công ty qua `identity.CallerAccess` (`can`/`reaches`), công ty đang làm việc trên header (ADR-0020, TASK-057).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — HR công ty (và Quản trị) cấu hình; quyền mới `REQUEST_TYPES` (VIEW/CREATE/UPDATE/DELETE) vì
  `REQUESTS:CREATE` đã mang nghĩa *gửi đơn*. Nhân viên (có `REQUESTS:CREATE`) chỉ đọc loại đơn ĐANG DÙNG của công ty. Thiếu quyền → 403.
- [x] Data & validation — loại đơn: tên* (≤ 100, duy nhất trong công ty, không phân biệt hoa thường), mô tả (≤ 500), trường (≤ 30:
  nhãn* ≤ 100, kiểu* chữ/số/ngày/khoảng ngày/danh sách chọn/file, bắt buộc, lựa chọn ≤ 50 mục cho danh sách chọn), bước duyệt (1…10).
- [x] Edge cases — loại đơn mẫu không xoá được; trường hệ thống của loại mẫu không xoá/đổi kiểu được; sửa đồng thời → 409 (version);
  người duyệt là người gửi → lên một cấp (Q2); không tìm được người duyệt → HR công ty (BR-10); trưởng đơn vị/quản lý đã nghỉ việc hoặc
  chưa có tài khoản = coi như không có.
- [x] Errors — RFC 9457: 403 ngoài quyền, 404 không thấy (RLS), 409 trùng tên / version cũ / xoá loại đơn mẫu, 422 dữ liệu sai
  (code riêng theo lỗi, hiển thị theo trường).
- [x] Numbers — giới hạn ở mục Data; danh sách loại đơn mỗi công ty nhỏ (< 100) → không phân trang.
- [x] State — loại đơn: `INACTIVE` (mới tạo, ngừng dùng) ⇄ `ACTIVE` (đang dùng). Loại mẫu tạo sẵn ở `ACTIVE`. Kích hoạt cần ≥ 1 bước.
- [x] Integrations — workflow hỏi employee (`EmployeeFacade`), organization (`OrganizationFacade`: trưởng đơn vị, đơn vị cha),
  identity (`IdentityFacade`: người có quyền duyệt cả công ty); nghe `CompanyCreated` để tạo bộ mẫu. Không gọi hệ thống ngoài.
- [x] Scope — KHÔNG gồm: gửi/duyệt/huỷ đơn, lưu đơn, tải file đính kèm (TASK-028, TASK-038); uỷ quyền, nhắc quá hạn (TASK-030);
  trừ phép (TASK-032). Xoá loại đơn tự tạo "đã có đơn" chỉ kiểm thật được khi có bảng đơn (TASK-028) — ở đây loại mẫu luôn chỉ ngừng dùng.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | "Quản lý trực tiếp" xác định thế nào? | CONFIRMED: hồ sơ nhân viên có trường riêng "Quản lý trực tiếp" (không bắt buộc); trống thì lấy trưởng đơn vị của nhân viên; không có nữa thì HR công ty. | Tùng Nguyễn, 2026-12-11 |
| Q2 | Người duyệt của bước lại chính là người gửi (AC6) thì giao cho ai? | CONFIRMED: lên một cấp trong cây đơn vị (trưởng đơn vị cha, rồi tiếp lên nếu vẫn là người gửi); hết cây → HR công ty. | Tùng Nguyễn, 2026-12-11 |
| Q3 | "HR công ty" cụ thể là ai? | CONFIRMED: mọi tài khoản có quyền `REQUESTS:APPROVE` với phạm vi Công ty/Tập đoàn trong công ty đó; một người duyệt là xong bước. | Tùng Nguyễn, 2026-12-11 |
| Q4 | Giá trị "số ngày" cho điều kiện lấy từ đâu? | CONFIRMED: người gửi tự nhập vào trường số (vd. "Số ngày nghỉ"); không tự tính từ khoảng ngày — người duyệt xem và duyệt cho hợp lý. | Tùng Nguyễn, 2026-12-11 |

- CONFIRMED: điều kiện của bước chỉ đặt trên trường **số** (=, ≠, >, ≥, <, ≤) và **danh sách chọn** (=, ≠); đơn bỏ trống trường của (Tùng Nguyễn, 2026-12-11)
  điều kiện → điều kiện không thoả → bỏ qua bước.
- CONFIRMED: loại đơn mẫu có "trường hệ thống" (vd. Khoảng ngày nghỉ, Số ngày nghỉ) mà module phép/chấm công sẽ đọc → HR không xoá, (Tùng Nguyễn, 2026-12-11)
  không đổi kiểu; HR vẫn đổi được tên loại đơn, thêm trường, sửa luồng. Luồng mặc định của mọi loại mẫu: 1 bước = quản lý trực tiếp.
- CONFIRMED: sửa trường/luồng chỉ áp dụng cho đơn gửi sau đó (TASK-028 chụp lại luồng lúc gửi). (Tùng Nguyễn, 2026-12-11)
- CONFIRMED: trưởng đơn vị là một nhân viên đang làm của cùng công ty (không bắt buộc thuộc chính đơn vị đó); quản lý trực tiếp là (Tùng Nguyễn, 2026-12-11)
  nhân viên đang làm cùng công ty, khác chính mình.

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
<!-- AC4–AC10 "gửi đơn" được kiểm qua hàm xác định chuỗi người duyệt và API xem trước luồng; TASK-028 gọi đúng hàm này khi gửi thật. -->
- [x] AC1 — Given công ty mới tạo When tôi mở Loại đơn Then thấy bộ mẫu: nghỉ phép năm, nghỉ không lương, nghỉ chế độ, đi muộn/về sớm, giải trình chấm công, làm thêm giờ, công tác
- [x] AC2 — Given tôi tạo loại đơn "Đề nghị cấp thiết bị" với trường "Mô tả" (chữ, bắt buộc) và "Đính kèm" (file) When tôi kích hoạt Then nhân viên công ty thấy loại đơn này khi tạo đơn
- [x] AC3 — Given loại đơn "Công tác" đã có đơn phát sinh When tôi xoá Then hệ thống chỉ cho ngừng dùng (negative)
- [x] AC4 — Given loại đơn "Nghỉ phép năm" có bước 1 = quản lý trực tiếp, bước 2 = trưởng đơn vị cấp trên với điều kiện số ngày > 3 When nhân viên gửi đơn 2 ngày Then đơn chỉ đi qua bước 1
- [x] AC5 — Given cùng luồng When nhân viên gửi đơn 5 ngày Then đơn đi bước 1 rồi bước 2
- [x] AC6 — Given nhân viên là chính trưởng đơn vị của bước 2 When gửi đơn 5 ngày Then bước 2 chuyển cho người duyệt của cấp kế, không giao cho chính người gửi (negative)
- [x] AC7 — Given nhân viên không có quản lý trực tiếp và đơn vị chưa có trưởng đơn vị When gửi đơn Then bước 1 giao cho HR công ty (negative)
- [x] AC8 — Given nhân viên không có quản lý trực tiếp nhưng đơn vị có trưởng đơn vị When gửi đơn Then bước 1 giao cho trưởng đơn vị (Q1)
- [x] AC9 — Given HR mở đơn vị "Phòng Kỹ thuật" When chọn trưởng đơn vị là nhân viên đang làm của công ty Then lưu được; chọn nhân viên công ty khác hoặc đã nghỉ việc Then báo lỗi 422 (negative)
- [x] AC10 — Given HR mở hồ sơ nhân viên When chọn quản lý trực tiếp Then lưu được; chọn chính nhân viên đó hoặc người công ty khác Then báo lỗi 422 (negative)
- [x] AC11 — Given tài khoản Nhân viên (không có quyền cấu hình loại đơn) When tạo, sửa hoặc xoá loại đơn Then nhận 403 và chỉ đọc được loại đơn đang dùng (negative)
- [x] AC12 — Given loại đơn mẫu "Nghỉ phép năm" When HR xoá hoặc đổi kiểu trường hệ thống "Số ngày nghỉ" Then báo lỗi 422; thêm trường mới thì lưu được (negative)
- [x] AC13 — Given HR đặt điều kiện trên trường chữ hoặc giá trị không phải số cho trường số When lưu Then báo lỗi 422 theo bước (negative)

## Out of scope
Gửi, duyệt, từ chối, huỷ đơn và màn tạo đơn của nhân viên (TASK-028); tải file đính kèm (TASK-038); uỷ quyền, nhắc đơn quá hạn
(TASK-030); trừ quỹ phép, tính ngày làm việc (TASK-032); duyệt song song, tự chuyển cấp khi quá hạn (BRIEF câu 3 — để sau).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**A. Trưởng đơn vị (organization).** Cột `org_unit.head_employee_id uuid null`. Organization không được phụ thuộc employee (DAG), nên
việc kiểm "là nhân viên đang làm của công ty" đi qua SPI `organization.UnitHeadValidator` do employee cài (giống `UnitMembershipCounter`).
`UnitRequest`/`UnitResponse` thêm `headEmployeeId`; `OrganizationFacade` thêm `unitHead(unitId)`, `parentUnitId(unitId)`.
UI: ô chọn "Trưởng đơn vị" (nhân viên đang làm của công ty) trong hộp thoại đơn vị.

**B. Quản lý trực tiếp (employee).** Cột `emp_employee.manager_id uuid null references emp_employee(id)`; kiểm: cùng công ty, đang
làm, khác chính mình (422 `INVALID_MANAGER`). `EmployeeRequest`/`EmployeeResponse` thêm `managerId` (+ `managerName` khi đọc).
Thêm `EmployeeFacade` công khai: `approvalProfile(employeeId)` → (accountId, companyId, unitId, managerId, đang làm) và
`employeeIdByAccount(companyId, accountId)`. UI: ô chọn "Quản lý trực tiếp" trên form hồ sơ.

**C. Quyền (identity).** `Feature.REQUEST_TYPES` ("Cấu hình loại đơn"); mẫu HR có đủ 4 hành động, mẫu Quản trị có sẵn (all()).
Migration thêm `REQUEST_TYPES:*` cho các vai trò mẫu ADMIN/HR đã có. `IdentityFacade.companyApprovers(companyId)` → tài khoản giữ
`REQUESTS:APPROVE` bằng vai trò phạm vi COMPANY/GROUP trong công ty đó (Q3). Frontend: thêm dòng trong ma trận quyền + i18n.

**D. Module `workflow` (mới).** Bảng `wf_request_type` (group_id, company_id, template_code null, name, description, status, audit,
version) + bảng con `wf_request_field` (id ổn định, position, label, type, required, options text[], system) và `wf_route_step`
(position, approver_kind `DIRECT_MANAGER|UNIT_HEAD|PARENT_UNIT_HEAD|COMPANY_HR|EMPLOYEE`, approver_employee_id, condition_field_id,
condition_operator `EQ|NE|GT|GE|LT|LE`, condition_value); RLS theo công ty như các bảng khác. Phân lớp controller → service →
repository dưới `internal/` (ADR-0010); `WorkflowGuard` kiểm `CallerAccess.can(company, REQUEST_TYPES, …)`.
- Bộ mẫu: enum `RequestTypeTemplate` (7 loại BR-09, mỗi loại có trường hệ thống, luồng 1 bước = quản lý trực tiếp);
  `RequestTypeTemplateService` nghe `CompanyCreated` (cùng transaction) + `ApplicationRunner` bổ sung cho công ty đã có — đúng cách
  `RoleTemplateService` đang làm.
- API (contract-first, `docs/api/openapi.yaml` → `kit-run apigen`): `GET/POST /companies/{companyId}/request-types`
  (`?status=ACTIVE` cho người có `REQUESTS:CREATE`), `GET/PUT/DELETE /request-types/{id}`, `POST /request-types/{id}/activate`,
  `POST /request-types/{id}/deactivate`, `POST /request-types/{id}/route-preview` (body: nhân viên + giá trị trường).
- **`ApproverResolver`** (thuần, không lưu gì; TASK-028 dùng lại): với từng bước theo thứ tự → điều kiện không thoả thì bỏ;
  tìm người duyệt: DIRECT_MANAGER = `managerId` hoặc trưởng đơn vị (Q1); UNIT_HEAD = trưởng đơn vị; PARENT_UNIT_HEAD = trưởng đơn vị
  cha; EMPLOYEE = người cụ thể; COMPANY_HR = nhóm `companyApprovers` trừ người gửi. Người tìm được là người gửi → lên trưởng đơn vị
  cấp trên kế tiếp (Q2). Không có / đã nghỉ / chưa có tài khoản → HR công ty (BR-10). Kết quả: danh sách bước + người duyệt + lý do
  (vd. "Bỏ qua: điều kiện không thoả", "Chuyển HR: chưa có trưởng đơn vị").

**E. Frontend `features/workflow`.** `paths.requestTypes` = `/request-types`, `paths.requestType(id)`; mục menu "Đơn từ › Loại đơn"
(`app/navigation.ts`, `handle.crumb`). Trang danh sách (tạo, kích hoạt/ngừng dùng, xoá, nhãn "Mẫu") và trang chi tiết có 3 tab:
*Thông tin & trường* · *Luồng phê duyệt* (bước, loại người duyệt, điều kiện) · *Xem trước luồng* (chọn nhân viên, nhập giá trị →
hiển thị người duyệt từng bước). Toast qua `useNotify`, xác nhận qua `useConfirm`, nút icon qua `IconButton`.

**F. Dữ liệu mẫu dev.** Mở rộng seed hiện có: đặt trưởng đơn vị và quản lý trực tiếp cho nhân viên mẫu, để xem trước luồng có kết quả thật.

### Alternatives considered
- **Lưu trường/bước dạng `jsonb` trong `wf_request_type`**: ít bảng hơn nhưng không có ràng buộc CHECK, khó tham chiếu ổn định từ
  điều kiện tới trường; bỏ. Chọn bảng con (cùng kiểu `emp_dependent`).
- **Trưởng đơn vị lưu ở module employee** (bảng `emp_unit_head`): hợp chiều phụ thuộc nhưng màn đơn vị (organization) phải ghi sang
  module khác và sơ đồ tổ chức (TASK-042) khó đọc; bỏ. Chọn cột ở `org_unit` + SPI kiểm.
- **Dùng lại `REQUESTS:UPDATE` cho cấu hình**: không phải thêm quyền nhưng trộn nghĩa "gửi/duyệt đơn" với "cấu hình", vai trò Quản
  lý lỡ có UPDATE sẽ sửa được luồng; bỏ.
- **Tự tính số ngày từ khoảng ngày**: người dùng chọn nhập tay (Q4).

### Touches
- Backend mới: `vn/hrmpig/workflow/**`; migration `V2026121121xx__workflow_request_types.sql`, `…__organization_unit_head.sql`,
  `…__employee_manager.sql`, `…__iam_request_types_permission.sql`.
- Sửa: `organization` (Unit, UnitRequest/Response, UnitService, OrganizationFacade, SPI mới), `employee` (Employee, DTO, service,
  `EmployeeFacade` mới, cài SPI), `identity` (Feature, RoleTemplate, IdentityFacade, AccessService/RoleRepository truy vấn người duyệt).
- `docs/api/openapi.yaml` + client sinh lại (`frontend/src/shared/api/schema.ts`).
- Frontend: `features/workflow/**` (mới), `features/organization/components/UnitDialog.tsx`, `features/employee/components/*`,
  `features/access` (ma trận quyền), `shared/paths.ts`, `app/navigation.ts`, router, i18n.
- Docs: `docs/modules/workflow.md` (mới), `employee.md`, `organization.md`, `identity.md`, `.agent/rules/project/modules.md`
  (bảng `wf_request_field`), `docs/architecture/data-model.md`, `docs/GLOSSARY.md`, `docs/ba/REQUIREMENTS.md` (BR-10 ghi Q1–Q4),
  `docs/ba/RTM.md`, ADR mới (đề xuất) cho cách xác định người duyệt.
- Ai phụ thuộc: TASK-028 (gửi/duyệt dùng `ApproverResolver`), TASK-032 (đọc trường hệ thống nghỉ phép), TASK-042 (trưởng đơn vị).

### Risks
- Migration thêm quyền cho vai trò đã có: chỉ chạm vai trò có `template_code` ADMIN/HR; test tích hợp kiểm HR thấy menu, Quản lý thì không.
- Hai cột mới không bắt buộc, dữ liệu cũ để trống → luồng rơi về HR công ty (đúng BR-10), không hỏng.
- Vòng tìm lên cây: dừng ở gốc (`unit_path` hữu hạn) → không lặp vô hạn; test đơn vị lồng 3 cấp.
- RLS: bảng `wf_*` bật RLS + policy như `emp_*`; `TenantIsolationIntegrationTest` mở rộng cho `wf_request_type`.
- Kích thước: ~4–5 nghìn dòng (gồm test, docs) trong ngân sách M = 6000; Stop hook đếm, checkpoint mỗi lát.
- Rollback: `kit-task rollback` về `kit/TASK-026/base`; sau merge dùng `kit-task revert` (migration mới chỉ thêm cột/bảng).

### Slices
1. Trưởng đơn vị: migration + organization + SPI do employee cài + UI hộp thoại đơn vị + test (AC9).
2. Quản lý trực tiếp + `EmployeeFacade`: migration + employee + UI form hồ sơ + test (AC10).
3. Quyền `REQUEST_TYPES` + `IdentityFacade.companyApprovers` + ma trận quyền FE + test.
4. Workflow: schema, entity, bộ mẫu theo `CompanyCreated`, API CRUD/kích hoạt/ngừng, guard + OpenAPI + test (AC1, AC2, AC3, AC11–AC13).
5. `ApproverResolver` + API xem trước luồng + test đơn vị và tích hợp (AC4–AC8).
6. Frontend `features/workflow`: danh sách, chi tiết 3 tab, menu/route + test Vitest.
7. Dữ liệu mẫu dev, tài liệu sống, ADR, `kit-run check` toàn bộ, review.

## 4. Test plan
<!-- Link docs/qa/TASK-026.md (create: .agent/scripts/kit-new testplan TASK-026) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
[docs/qa/TASK-026.md](../../docs/qa/TASK-026.md) — 39 ca (TC-01…TC-39) phủ AC1–AC13: tích hợp API trên Postgres thật (Testcontainers), unit cho `ApproverResolver`, component Vitest cho UI.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Trưởng đơn vị + quản lý trực tiếp, `EmployeeFacade`, SPI `UnitHeadDirectory`, ô chọn nhân viên (cp-1).
2. Module workflow: bảng, bộ mẫu theo công ty, quyền `REQUEST_TYPES`, API CRUD / dùng / ngừng (cp-2).
3. `ApproverResolver` + API xem trước luồng (cp-3).
4. Giao diện `features/workflow` + tên người được chỉ định trong bước (cp-4).
5. Dữ liệu mẫu dev (trưởng đơn vị, quản lý), tài liệu sống, ADR-0021 (đề xuất).

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Hành vi mới.**
- Đơn vị có *trưởng đơn vị*, hồ sơ có *quản lý trực tiếp*; cả hai phải là nhân viên đang làm của cùng công ty (422 nếu không).
- Module `workflow` mới: mỗi công ty có 7 loại đơn mẫu (BR-09, tạo khi có công ty mới và bù khi khởi động); HR tạo loại đơn
  riêng với trường tự chọn; luồng duyệt tuần tự ≤ 10 bước, mỗi bước có thể kèm điều kiện trên trường số / lựa chọn.
- `ApproverResolver` xác định người duyệt theo BR-10 + Q1–Q4; API `POST /request-types/{id}/route-preview` và tab "Xem trước luồng".
- Quyền mới `REQUEST_TYPES` (Quản trị: đủ; HR: VIEW/CREATE/UPDATE/DELETE; migration bổ sung cho vai trò đã có).
- Giao diện: menu "Đơn từ › Loại đơn" (`/request-types`, `/request-types/:id`), chọn trưởng đơn vị và quản lý trực tiếp.
- Dữ liệu mẫu dev: "quanly" là trưởng đơn vị mình và quản lý nhân viên cùng đơn vị; "admin" là trưởng đơn vị gốc.

**Kiểm chứng.** 39 ca trong `docs/qa/TASK-026.md` đều pass: `RequestTypeIntegrationTest` (18), `RoutePreviewIntegrationTest` (2),
`ApproverResolverTest` (13), `EmployeeIntegrationTest` (thêm 4), `DevSeedIntegrationTest::seededApproversResolveRoutes`,
`workflow.test.tsx` (3), `organization.test.tsx` / `employee.test.tsx` (chọn trưởng đơn vị, quản lý). `kit-run format_check lint
typecheck arch` sạch; `kit-run test` qua ở mỗi checkpoint (backend toàn bộ, frontend 135 test).

**Tài liệu.** `docs/modules/workflow.md` (mới), `employee.md`, `identity.md`, `organization.md`, `docs/modules/README.md`,
`docs/api/openapi.yaml` (+ `schema.d.ts`), `docs/architecture/data-model.md`, `.agent/rules/project/modules.md`, `docs/GLOSSARY.md`,
`docs/ba/REQUIREMENTS.md` (BR-10 + Q1–Q4), `docs/ba/RTM.md`, ADR-0021 (accepted).

**Theo sau.** TASK-028 gửi / duyệt đơn: gọi `ApproverResolver`, lưu luồng đã xác định vào đơn; AC3 "loại đơn đã có đơn chỉ
ngừng dùng" cho loại tự tạo cần bảng đơn (`wf_request`) — hiện chặn xoá loại mẫu, loại tự tạo xoá được vì chưa có đơn.

## Risks / rollback notes
- `org_unit.head_employee_id` và `wf_route_step.approver_employee_id` không có khoá ngoại (khác module): nhân viên nghỉ việc
  vẫn có thể còn được ghi, resolver coi là không dùng được và chuyển HR công ty.
- Rollback: migration chỉ thêm cột / bảng / quyền; revert PR là đủ (cột mới để trống không ảnh hưởng code cũ).

## Progress log
- 2026-12-11 22:29 — finished, PR to develop
- 2026-12-11 22:26 — checkpoint cp-10: Record incremental review after field reorder fix
- 2026-12-11 22:26 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 (sharded + incremental cp-6..HEAD) — by code-reviewer [code fcf2ffaca3e1]
- 2026-12-11 22:23 — checkpoint cp-9: Fix Checkstyle line length in RequestTypeRepository
- 2026-12-11 22:22 — checkpoint cp-8: Defer uq_wf_request_field_id and use PESSIMISTIC_WRITE on RequestType update
- 2026-12-11 22:21 — checkpoint cp-7: Add removesAndReordersFields integration test
- 2026-12-11 22:19 — checkpoint cp-6: ADR-0021 accepted, sharded code review recorded, QA test refs fixed
- 2026-12-11 22:19 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 (EmployeeSelect disabled, CreateDialog trim, RequestType N+1, UnitService head check, module migration docs) — by sharded code-reviewer [code 152f88c448a8]
- 2026-12-11 22:11 — checkpoint cp-5: Demo unit heads and managers, workflow module docs, ADR-0021 proposed
- 2026-12-11 22:04 — checkpoint cp-4: Workflow UI: request type list, field and route editors, route preview; approver names on steps
- 2026-12-11 21:51 — checkpoint cp-3: Approver resolver and route preview API with unit and integration tests (AC4-AC8)
- 2026-12-11 21:43 — checkpoint cp-2: Workflow module: request types, templates per company, REQUEST_TYPES permission, API (AC1-AC3, AC11-AC13)
- 2026-12-11 21:28 — checkpoint cp-1: Unit head and direct manager with validation, EmployeeFacade, UI pickers (AC9, AC10)
- 2026-12-11 21:16 — Plan approved by Tùng Nguyễn
- 2026-12-11 20:57 — started on feature/TASK-026-cau-hinh-loai-don-luong-phe-duyet-co-die (base: develop @ c6b2cc2)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
