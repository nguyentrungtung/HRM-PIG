---
id: TASK-021
title: Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-017]
assignee:
branch: feature/TASK-021-nhap-ho-so-nhan-su-tu-excel-hop-dong-lao
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-13 21:24
started: 2026-12-13
done: 2026-12-14
---
# TASK-021 — Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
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
Nhập hồ sơ nhân sự từ Excel. Giai đoạn: M1 (docs/plan/ROADMAP.md). Ghi chú: Cần danh sách cột dữ liệu hiện có (đầu vào người dùng) — nếu chưa có, dùng file mẫu do hệ thống định nghĩa.

Source: US-06 (Nhập hồ sơ nhân sự từ Excel, `docs/ba/stories/US-06-nhap-ho-so-nhan-su-tu-excel.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-022 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Hợp đồng lao động và cảnh báo hết hạn.
Đã đọc (2026-12-13): `EmployeeService.create` (mã NV `EmployeeKeys.nextCode`, blind index CCCD, `AccountLinker`, `EmployeeAuditor`); ràng buộc `uq_emp_employee_*` trong `V202612102000__employee.sql`; `EmployeeRequest` (luật BR-07); `AttendanceImportService` + Apache POI 5.4.1 (TASK-034, đồng bộ, JDBC batch); `DocumentExpiryService` (quét hằng ngày toàn tập đoàn, email HR, sự kiện `DocumentExpiring`, `expiry_notified_at`); `CurrentAccess` và `TenantResolver` đều đọc `SecurityContextHolder` → job nền phải mang theo SecurityContext. Module `employee` đã được phép phụ thuộc `document`. Chưa có bảng hợp đồng, chưa có module thông báo trong ứng dụng.

TASK-022 — Source: US-07 (Quản lý hợp đồng và cảnh báo hết hạn, `docs/ba/stories/US-07-quan-ly-hop-dong-va-canh-bao-het-han.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — HR công ty. Nhập: `EMPLOYEES:CREATE` ở công ty đã chọn + mỗi dòng nằm trong phạm vi dữ liệu (đơn vị) của người nhập (`EmployeeGuard.check`). Hợp đồng: xem cần `EMPLOYEES:VIEW` + với tới hồ sơ; thêm/sửa/chấm dứt cần `EMPLOYEES:UPDATE`. Thiếu quyền → 403; job/hợp đồng ngoài phạm vi → 404.
- [x] Data & validation — Nhập: theo BR-07 + `EmployeeRequest` (cùng regex CCCD/SĐT/MST/BHXH/STK); đơn vị theo mã đơn vị của công ty; quản lý theo mã NV đang làm việc của công ty; mã NV sinh tự động (BR-04). Hợp đồng: số HĐ (≤ 50, duy nhất trong công ty), loại PROBATION / FIXED_TERM / INDEFINITE, ngày bắt đầu, ngày kết thúc (bắt buộc và > bắt đầu với PROBATION, FIXED_TERM; không có với INDEFINITE), file scan (id giấy tờ của chính nhân viên, tuỳ chọn), ghi chú; chấm dứt = ngày chấm dứt (≥ bắt đầu, ≤ kết thúc) + lý do.
- [x] Edge cases — File rỗng / > 5.000 dòng / không phải .xlsx / > 10 MB → 422 ngay. Trùng CCCD, email, mã chấm công trong cùng file hoặc với DB → lỗi theo dòng/cột. Có bất kỳ lỗi → không ghi dòng nào (BR-08). Hai lượt nhập song song cùng email → ràng buộc DB bắt, job FAILED kèm lỗi. Hợp đồng chồng ngày tính cả HĐ không thời hạn (vô hạn) và HĐ đã chấm dứt (tới ngày chấm dứt). Job đang chạy khi máy chủ khởi động lại → đánh dấu FAILED "bị gián đoạn".
- [x] Errors — Sai cột → 422 `EMP_IMPORT_COLUMNS` + `missingColumns`; file hỏng → 422 `EMP_IMPORT_FILE`; dòng lỗi → job FAILED với `errors[{row, column, message}]` (tải được .xlsx báo cáo lỗi); HĐ chồng ngày → 409 `EMP_CONTRACT_OVERLAP`; số HĐ trùng → 409 `EMP_CONTRACT_NUMBER_EXISTS`; thiếu ngày kết thúc → 400 lỗi trường `endDate`; scan không phải của NV → 422 `EMP_CONTRACT_SCAN`.
- [x] Numbers — ≤ 5.000 dòng, ≤ 10 MB, xong ≤ 2 phút (NFR-06); tiến độ cập nhật mỗi 100 dòng, giao diện hỏi mỗi 1 giây. Cảnh báo HĐ từ 30 ngày trước ngày kết thúc (BR-06), quét hằng ngày 08:00 (cấu hình được), mỗi HĐ nhắc một lần. Danh sách HĐ sắp hết hạn lọc 30/60/90 ngày. Job giữ 30 ngày.
- [x] State — Job: QUEUED → RUNNING → SUCCEEDED | FAILED. Hợp đồng (tính từ ngày, không lưu): ACTIVE → EXPIRING (≤ 30 ngày tới ngày kết thúc) → EXPIRED; TERMINATED khi có ngày chấm dứt. HĐ đã chấm dứt không sửa được.
- [x] Integrations — Email HR công ty qua `JavaMailSender` (như TASK-038, `IdentityFacade.companyDocumentHrEmails`) + sự kiện công khai `ContractExpiring` để TASK-030 hiện trong ứng dụng. File scan dùng module `document` (giấy tờ NV, TASK-038) — chỉ kiểm qua facade mới `DocumentFacade.belongsTo`. SMTP lỗi → ghi log, không chặn.
- [x] Scope — KHÔNG: người phụ thuộc/học vấn/trường tuỳ chỉnh trong file nhập (TASK-018); nhập hợp đồng/quỹ phép đầu kỳ (TASK-036); thông báo trong ứng dụng (TASK-030); tự khoá tài khoản khi hết HĐ (TASK-023); cập nhật hồ sơ đã có bằng file.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Thông báo HĐ sắp hết hạn khi chưa có module thông báo? | CONFIRMED: Email HR công ty + sự kiện `ContractExpiring` (TASK-030 hiện trong ứng dụng); trang HĐ sắp hết hạn lọc 30/60/90 ngày | Tùng Nguyễn, 2026-12-13 |
| 2 | File scan hợp đồng? | CONFIRMED: dùng lại giấy tờ nhân viên (TASK-038), hợp đồng lưu id giấy tờ | Tùng Nguyễn, 2026-12-13 |
| 3 | File mẫu nhập hồ sơ? | CONFIRMED: mẫu hệ thống 1 sheet; chọn công ty trên màn hình; đơn vị theo mã, quản lý theo mã NV; không có người phụ thuộc/học vấn; mã NV tự sinh | Tùng Nguyễn, 2026-12-13 |
| 4 | Chạy nền? | CONFIRMED: job nền + thăm dò tiến độ, 202 + id lượt nhập, all-or-nothing một transaction, tải được báo cáo lỗi | Tùng Nguyễn, 2026-12-13 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given file mẫu có 1.200 dòng đều hợp lệ When tôi tải lên Then hệ thống tạo 1.200 hồ sơ và báo "Đã nhập 1.200 dòng"
- [x] AC2 — Given file có dòng 15 thiếu CCCD và dòng 40 trùng email When tôi tải lên Then không hồ sơ nào được tạo và báo cáo lỗi liệt kê dòng 15 cột CCCD, dòng 40 cột Email (negative)
- [x] AC3 — Given file sai cột so với mẫu When tôi tải lên Then hệ thống từ chối ngay và chỉ ra cột thiếu (negative)
- [x] AC4 — Given nhân viên X có hợp đồng xác định thời hạn hết hạn ngày 30/06 When tới ngày 31/05 Then hợp đồng có nhãn "Sắp hết hạn" và HR công ty nhận thông báo
- [x] AC5 — Given X có hợp đồng hiệu lực tới 30/06 When tôi thêm hợp đồng bắt đầu 15/06 Then hệ thống từ chối vì chồng ngày (negative)
- [x] AC6 — Given tôi chọn loại "xác định thời hạn" When tôi lưu mà không nhập ngày kết thúc Then báo lỗi tại trường ngày kết thúc (negative)

## Out of scope
Người phụ thuộc/học vấn/trường tuỳ chỉnh trong file nhập (TASK-018) · nhập HĐ/quỹ phép đầu kỳ (TASK-036) · thông báo trong ứng dụng (TASK-030) · khoá tài khoản khi nghỉ việc (TASK-023).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**A. Nhập hồ sơ (US-06, BR-08, NFR-06)** — gói `employee/internal/service/importing`:
1. `GET /api/v1/employees/import-template` trả .xlsx mẫu (1 sheet "Hồ sơ", hàng tiêu đề tiếng Việt cố định + 1 sheet "Hướng dẫn"). Cột bắt buộc: Họ tên, Ngày sinh, Giới tính, CCCD, Số điện thoại, Email, Ngày vào làm, Mã đơn vị, Chức danh; tuỳ chọn: Mã chấm công, Mã NV quản lý, Địa chỉ, Mã số thuế, Số BHXH, Số tài khoản, Ngân hàng, Người liên hệ khẩn cấp, Quan hệ, SĐT khẩn cấp.
2. `POST /api/v1/employees/imports?companyId=` (multipart): kiểm `EMPLOYEES:CREATE` ở công ty, kiểm .xlsx/≤ 10 MB, đọc bằng Apache POI (đã có, TASK-034) — `EmployeeSheetParser` so hàng tiêu đề: thiếu cột → 422 ngay (AC3); ≤ 5.000 dòng. Tạo bản ghi `emp_import_job` (QUEUED) rồi trả **202** + `{id}`. Dòng đã đọc được giao cho `EmployeeImportRunner` (`@Async`), kèm `SecurityContext` của người tải lên (quyền + RLS đều đọc từ đó).
3. Runner, pha 1 — kiểm toàn bộ: dựng `EmployeeRequest` từ từng dòng, chạy Bean Validation (cùng luật form), ánh xạ đơn vị/quản lý theo mã, phạm vi dữ liệu theo đơn vị, trùng trong file (CCCD/email/mã chấm công) và trùng với DB (blind index CCCD, email, mã chấm công). Lỗi gom thành `{row, column, message}`. Tiến độ ghi bằng transaction riêng mỗi 100 dòng.
4. Pha 2 — chỉ khi không có lỗi: một transaction tạo tất cả qua đường chung với form (`EmployeeService.create` được tách phần lõi `createChecked` dùng lại: mã NV, mã hoá, liên kết tài khoản, nhật ký). Ràng buộc DB vỡ (lượt nhập song song) → rollback, job FAILED với lỗi tương ứng. Xong → SUCCEEDED, `created = N`.
5. `GET /api/v1/employees/imports/{id}` (chỉ người tạo hoặc người có quyền xem công ty): trạng thái, tổng, đã xử lý, đã tạo, lỗi; `GET …/{id}/errors.xlsx` tải báo cáo lỗi. Khởi động lại: job RUNNING/QUEUED → FAILED "bị gián đoạn".

**B. Hợp đồng lao động (US-07, BR-06, BR-19)** — gói `employee/internal/…/contract`:
1. Bảng `emp_contract` (company_id, group_id, employee_id, number, type, start_date, end_date, scan_document_id, note, terminated_on, termination_reason, expiry_notified_at, audit + version) có RLS như `emp_employee`; unique (company_id, lower(number)); check end_date > start_date.
2. `ContractRules` (thuần, unit test): bắt buộc ngày kết thúc theo loại; chồng ngày = khoảng [start, end hoặc terminated_on hoặc ∞] giao nhau với HĐ khác của NV; trạng thái ACTIVE/EXPIRING/EXPIRED/TERMINATED tính theo hôm nay (30 ngày).
3. API: `GET/POST /api/v1/employees/{id}/contracts`, `PUT /api/v1/contracts/{id}` (có version), `POST /api/v1/contracts/{id}/termination`, `GET /api/v1/contracts/expiring?companyId=&days=30|60|90`. Kiểm chồng ngày dưới khoá hàng của nhân viên (`select … for update`) để hai yêu cầu song song không cùng lọt. File scan: `DocumentFacade.belongsTo(documentId, employeeId)`.
4. `ContractExpiryJob` (`@Scheduled`, cron `app.employee.contract-expiry-cron`, mặc định 08:00) — chạy toàn tập đoàn như `DocumentExpiryService`: HĐ có ngày kết thúc trong 30 ngày, chưa chấm dứt, chưa nhắc → phát `ContractExpiring` (sự kiện công khai của module employee), đặt `expiry_notified_at`, gửi email HR công ty sau commit. Sửa ngày kết thúc → xoá `expiry_notified_at`.
5. Nhật ký truy cập (audit) cho tạo/sửa/chấm dứt HĐ và lượt nhập.

**C. Frontend** — `features/employee`: trang `/employees/imports` (tải mẫu, chọn công ty + file, thanh tiến độ hỏi mỗi giây, kết quả "Đã nhập N dòng" hoặc bảng lỗi + tải báo cáo); tab "Hợp đồng" trong chi tiết hồ sơ (bảng Số/Loại/Từ/Đến/Trạng thái, form thêm/sửa/chấm dứt, chọn giấy tờ scan); trang `/contracts/expiring` lọc 30/60/90. Đường dẫn trong `shared/paths.ts`, route + crumb + mục menu; toast qua `useNotify`.

**D. Hợp đồng & tài liệu** — OpenAPI trước (`kit-api`, `kit-run apigen`); `openspec/specs/employee.md`; dữ liệu mẫu: thêm HĐ vào `EmployeeDevSeed` (một HĐ sắp hết hạn để thấy cảnh báo).

### Alternatives considered
- Nhập đồng bộ trong một request: đơn giản hơn nhưng không có tiến độ, trái NFR-06 → loại (người dùng chọn job nền).
- Hàng đợi bền (lưu file vào MinIO + job bảng outbox): sống sót khi khởi động lại nhưng thêm nhiều mã; file nhập chỉ dùng vài lần khi triển khai → chọn `@Async` + đánh dấu FAILED khi gián đoạn, HR tải lại.
- Chèn bằng JDBC batch như TASK-034: nhanh hơn nhưng bỏ qua mã hoá, blind index, liên kết tài khoản, nhật ký của entity → dùng lại `EmployeeService` (JPA, `saveAndFlush` theo lô). 5.000 dòng × vài ms vẫn < 2 phút.
- Module `contract` riêng: hợp đồng gắn chặt hồ sơ, quyền `EMPLOYEES` và RLS của hồ sơ → để trong module `employee` (không thêm `Feature`).
- Lưu trạng thái HĐ vào cột: phải có job cập nhật hằng ngày → tính khi đọc.

### Touches
- Backend `employee`: `EmployeeService` (tách lõi tạo), `importing/*`, `contract/*`, controller mới, `EmployeeErrorCode`, sự kiện công khai `ContractExpiring`, `EmployeeDevSeed`. `document`: `DocumentFacade.belongsTo` (+ impl). Migration `V202612131000__employee_import_and_contract.sql` (`emp_import_job`, `emp_contract`). `application.yml`: cron + giới hạn multipart 10 MB (nếu chưa đủ).
- `docs/api/openapi.yaml` + client sinh (`kit-run apigen`); `openspec/specs/employee.md`; `docs/qa/TASK-021.md`.
- Frontend: `features/employee` (trang nhập, tab hợp đồng, trang HĐ sắp hết hạn), `shared/paths.ts`, `app/navigation.ts`, router, i18n.
- Người dùng sau: TASK-036 (nhập HĐ đầu kỳ dùng `emp_contract` + `ContractRules`), TASK-030 (nghe `ContractExpiring`), TASK-025 (báo cáo).

### Risks
- Job nền mất khi khởi động lại → đánh dấu FAILED lúc khởi động, HR tải lại (all-or-nothing nên không có dữ liệu dở).
- Transaction 5.000 dòng giữ khoá lâu / bộ nhớ persistence context → flush + clear mỗi 200 dòng; test hiệu năng 5.000 dòng trong integration test (≤ 2 phút).
- `@Async` mất `SecurityContext` → truyền rõ ràng và đặt/xoá trong `try/finally`; test quyền chạy qua job thật.
- POI đọc file độc (zip bomb) → giới hạn 10 MB + `ZipSecureFile` mặc định của POI + chỉ đọc sheet đầu, ≤ 5.001 hàng.
- Email HR lặp → `expiry_notified_at` + test quét hai lần.
- Rollback: migration chỉ thêm bảng; revert PR gỡ được.

### Slices
1. Migration + `ContractRules` + API hợp đồng (CRUD, chấm dứt, chồng ngày, scan) + OpenAPI + tests TC-05, 06, 10, 11, 12.
2. Quét HĐ sắp hết hạn: job, sự kiện, email, danh sách 30/60/90 + TC-04.
3. Nhập hồ sơ backend: mẫu, parser, job nền, kiểm toàn bộ, tạo all-or-nothing, báo cáo lỗi + TC-01, 02, 03, 07, 08, 09.
4. Frontend: trang nhập, tab hợp đồng, trang HĐ sắp hết hạn + TC-13, 14; seed dữ liệu.
5. Living docs (openspec employee, RTM), review, verify.

## 4. Test plan
`docs/qa/TASK-021.md` — 14 ca (TC-01…TC-14), viết và thấy đỏ trước khi viết mã.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Migration `emp_contract` + RLS; `ContractService` (thêm/sửa/chấm dứt, khoá hàng hồ sơ, luật chồng ngày, kiểm bản scan qua
   `DocumentFacade.belongsTo`), `ContractExpiryService` (quét hằng ngày, sự kiện `ContractExpiring`, e-mail HR). → cp-2
2. Migration `emp_import_job`; `EmployeeSheetParser`, `EmployeeRowMapper`, `EmployeeImportRunner` (`@Async`, kiểm toàn bộ rồi
   tạo trong một transaction), mẫu và báo cáo lỗi `.xlsx`. → cp-3
3. Frontend: trang nhập Excel (tiến độ, bảng lỗi), tab Hợp đồng ở hồ sơ, trang hợp đồng sắp hết hạn, menu. → cp-4
4. Hợp đồng của tôi (FR-06) ở "Hồ sơ của tôi", dữ liệu mẫu hợp đồng, tài liệu module, RTM, QA. → cp-5

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
- Hành vi: HR nhập hồ sơ từ file Excel theo mẫu hệ thống (job nền, tất cả hoặc không, báo cáo lỗi theo dòng/cột); quản lý
  hợp đồng lao động (thử việc / xác định thời hạn / không xác định), không cho chồng ngày, chấm dứt sớm; nhãn
  "Sắp hết hạn" (≤ 30 ngày), quét 08:00 hằng ngày → sự kiện `ContractExpiring` + e-mail HR công ty; nhân viên xem hợp đồng của mình.
- API: `/employees/import-template`, `/employees/imports[/{id}[/errors]]`, `/employees/{id}/contracts`, `/contracts/{id}`,
  `/contracts/{id}/termination`, `/contracts/expiring`, `/employees/me/contracts`.
- Kiểm chứng: `kit-run format_check lint typecheck arch` xanh; backend `mvn verify` 165/165 (ContractIntegrationTest 8,
  EmployeeImportIntegrationTest 6, EmployeeSheetParserTest 6, ContractRulesTest 2); frontend 156/156.
- Docs: `docs/api/openapi.yaml` (+ `schema.d.ts`), `docs/modules/employee.md`, `docs/qa/TASK-021.md`, `docs/ba/RTM.md`
  (FR-07…FR-10 done, FR-06 phần hợp đồng).
- Follow-up: thông báo trong ứng dụng cho `ContractExpiring` → TASK-030; quá trình công tác (FR-06) → TASK-018.

## Risks / rollback notes
- Rollback: revert PR; hai migration chỉ thêm bảng mới (`emp_contract`, `emp_import_job`), không đổi bảng cũ.
- Review (code-reviewer) còn để lại, chấp nhận ở quy mô M1 (một instance, ≤ 5.000 dòng):
  - `failInterrupted` khi khởi động đánh FAILED cả lượt của instance khác — chỉ sai khi chạy nhiều instance (rolling deploy);
    đã chặn ghi đè kết quả (`EmployeeImportJob.isFinished`). Cần heartbeat/owner khi lên nhiều instance (TASK-044).
  - Mỗi dòng nhập phát một `LinkPending` (liên kết tài khoản) → tối đa 5.000 tác vụ async sau commit.
  - `ContractExpiryService.listExpiring` gọi `findById` theo từng nhân viên (N+1) — nhỏ ở cửa sổ 30–90 ngày.
  - Chưa có test: dòng ngoài phạm vi dữ liệu, khởi động lại → FAILED, hai lần thêm HĐ chồng ngày đồng thời.

## Progress log
- 2026-12-13 22:30 — finished, PR to develop
- 2026-12-13 22:26 — checkpoint cp-7: Review recorded; QA plan references fixed
- 2026-12-13 22:15 — Review: BLOCKER 1 fixed (test shadow copies) · MAJOR 2 fixed (flush before clear; streamed xlsx + zip-bomb limits) · MINOR 6 fixed, 4 accepted → §Risks — by code-reviewer [code fc2c3959bf2c]
- 2026-12-13 22:14 — checkpoint cp-6: Review fixes: drop test shadow copies, stream xlsx with zip-bomb limits, flush before clear, purge old imports
- 2026-12-13 22:02 — checkpoint cp-5: Slice 5: own contracts (FR-06), demo contracts seed, module docs, RTM, QA
- 2026-12-13 21:48 — checkpoint cp-4: Slice 4: frontend import page, contracts tab, expiring contracts page
- 2026-12-13 21:42 — checkpoint cp-3: Slice 3: Excel import of employee records in the background (template, header check, all-or-nothing, error report)
- 2026-12-13 21:32 — checkpoint cp-2: Slice 1-2: labour contracts API, overlap rule, expiry scan with HR e-mail, OpenAPI
- 2026-12-13 21:24 — checkpoint cp-1: Plan and test plan approved
- 2026-12-13 21:24 — Plan approved by Tùng Nguyễn
- 2026-12-13 21:18 — started on feature/TASK-021-nhap-ho-so-nhan-su-tu-excel-hop-dong-lao (base: develop @ 7a35172)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
