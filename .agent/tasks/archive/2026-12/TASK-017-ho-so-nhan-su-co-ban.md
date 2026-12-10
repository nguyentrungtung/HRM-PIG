---
id: TASK-017
title: Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-015]
assignee:
branch: feature/TASK-017-ho-so-nhan-su-co-ban-ma-hoa-truong-nhay
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-10 18:30
started: 2026-12-10
done: 2026-12-10
---
# TASK-017 — Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình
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
Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập). Giai đoạn: M1 (docs/plan/ROADMAP.md). Ghi chú: AES-256-GCM + HMAC (ADR-0013), AuditFacade (BR-20).

Source: US-02 (Tạo và cập nhật hồ sơ nhân sự, `docs/ba/stories/US-02-tao-va-cap-nhat-ho-so-nhan-su.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-020 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Nhân viên xem hồ sơ của mình.
TASK-020 — Source: US-05 (Nhân viên xem hồ sơ của mình, `docs/ba/stories/US-05-nhan-vien-xem-ho-so-cua-minh.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Đã đọc (develop @ 722c6b4):
- Chưa có module `employee`, `audit`, chưa có mã hoá trường (`shared/crypto` trống). `modules.md`: employee phụ thuộc shared, audit,
  organization, identity, document; audit chỉ phụ thuộc shared; organization/identity được phép dùng audit.
- ADR-0013: trường nhạy cảm AES-256-GCM (IV 96 bit, `key_version`), cột kiểm trùng HMAC-SHA256 khoá riêng; tên biến khoá
  `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY` đã có trong `.env.example`. BR-03 trường nhạy cảm: CCCD, STK, MST, số BHXH, lương.
- BR-04: mã NV = tiền tố công ty (`org_company.employee_code_prefix`) + số tăng dần; CCCD duy nhất toàn tập đoàn với hồ sơ đang
  làm việc. BR-07 trường bắt buộc/tuỳ chọn. BR-20: mọi lần xem trường nhạy cảm và mọi lần sửa hồ sơ ghi nhật ký, giữ ≥ 2 năm,
  không sửa/xoá qua giao diện. BR-21: nhân viên chỉ xem hồ sơ mình.
- TASK-015: `DataScope` (wholeGroup, theo công ty: wholeCompany / unitIds gồm con / self), quyền theo từng công ty
  (`AccountAccess.authoritiesIn(companyId)`), vai trò mẫu Quản trị/HR có `EMPLOYEES:*` + nhạy cảm, Quản lý phạm vi UNIT, Nhân viên
  phạm vi SELF. Tài khoản email duy nhất toàn hệ thống.


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — xem danh sách/hồ sơ: `EMPLOYEES:VIEW` trong công ty của hồ sơ **và** hồ sơ nằm trong phạm vi dữ liệu
  (cả tập đoàn · cả công ty · đơn vị gồm con · bản thân); tạo/sửa: `EMPLOYEES:CREATE`/`UPDATE` + cùng điều kiện phạm vi (Q2).
  "Hồ sơ của tôi" (`/employees/me`) không cần quyền: tài khoản đã liên kết nhân viên. Ngoài phạm vi → 403 (AC6); quản trị hệ thống luôn được
- [x] Data & validation — bắt buộc (BR-07): họ tên ≤ 150, ngày sinh < ngày vào làm, giới tính (MALE/FEMALE/OTHER), CCCD 12 số,
  SĐT 10 số bắt đầu 0, email ≤ 254, ngày vào làm, công ty, đơn vị thuộc công ty đó, chức danh ≤ 100; tuỳ chọn: địa chỉ ≤ 500,
  MST 10–13 số, số BHXH 10 số, STK ≤ 30 số + tên ngân hàng ≤ 100, liên hệ khẩn cấp (tên, quan hệ, SĐT), người phụ thuộc (≤ 20: họ
  tên, quan hệ, ngày sinh, MST), học vấn (≤ 10: trình độ, trường, chuyên ngành, năm tốt nghiệp) (Q4). Nhạy cảm = CCCD, MST, số BHXH,
  STK, MST người phụ thuộc → AES-256-GCM; CCCD thêm HMAC để kiểm trùng. Mã NV = tiền tố + 5 chữ số (PIG00001, Q1), không sửa được
- [x] Edge cases — hai người tạo cùng lúc trong một công ty → bộ đếm mã khoá theo dòng, không trùng; CCCD trùng với hồ sơ đang làm
  việc (toàn tập đoàn) → 409; sửa bằng form cũ → 409 (version); đổi công ty của hồ sơ không cho (điều chuyển = TASK-018); email
  trùng tài khoản → liên kết; tài khoản tạo sau hồ sơ → liên kết khi tạo; một tài khoản chỉ liên kết một hồ sơ
- [x] Errors — 409 `EMPLOYEE_NATIONAL_ID_EXISTS`, 409 `EMPLOYEE_EMAIL_EXISTS`, 422 `EMPLOYEE_INVALID_UNIT`, 400 kiểm dữ liệu theo trường,
  403 ngoài quyền/phạm vi, 404 không có; `/employees/me` khi tài khoản chưa liên kết → 404 `EMPLOYEE_PROFILE_NOT_LINKED` (giao diện:
  "Tài khoản chưa gắn hồ sơ, liên hệ HR")
- [x] Numbers — ~100 người (tối đa vài nghìn); danh sách phân trang server `page`/`pageSize` ≤ 100, sắp theo mã; lọc đơn vị (gồm
  con), trạng thái, tìm tên/mã; nhật ký giữ ≥ 2 năm (không có việc xoá)
- [x] State — hồ sơ: ACTIVE (đang làm việc); nghỉ việc (TERMINATED) có trong enum để kiểm trùng CCCD nhưng chưa có thao tác (TASK-023)
- [x] Integrations — identity: tra tài khoản theo email (`IdentityFacade`), sự kiện `AccountCreated` → employee liên kết; quyền/phạm
  vi lấy từ `CurrentAccess` (identity, công khai). audit: `AuditFacade.record(...)` ghi trong cùng transaction
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Mã NV có đệm số không? | Đệm 5 chữ số: PIG00001 | Tùng Nguyễn, 2026-12-10 |
| Q2 | Ai tạo/sửa hồ sơ? | Quyền Nhân sự Tạo/Sửa trong công ty + chỉ hồ sơ trong phạm vi dữ liệu của mình | Tùng Nguyễn, 2026-12-10 |
| Q3 | Hiển thị trường nhạy cảm? | Có quyền "Xem dữ liệu nhạy cảm" thì hiện luôn khi mở hồ sơ; mỗi lần mở ghi nhật ký các trường nhạy cảm đã hiện | Tùng Nguyễn, 2026-12-10 |
| Q4 | Trường tuỳ chọn nào? | Tất cả BR-07 (trừ file giấy tờ: module document, TASK-038) | Tùng Nguyễn, 2026-12-10 |

CONFIRMED: chức danh là chữ tự do (chưa có danh mục chức danh). (Tùng Nguyễn, 2026-12-10)
CONFIRMED: email hồ sơ duy nhất trong tập đoàn (không phân biệt hoa thường) — để liên kết tài khoản ↔ nhân viên không mơ hồ. (Tùng Nguyễn, 2026-12-10)
CONFIRMED: nhân viên xem trường nhạy cảm của chính mình (US-05) cũng ghi nhật ký (BR-20 "mọi lần xem"). (Tùng Nguyễn, 2026-12-10)
CONFIRMED: đọc danh sách công ty và cây đơn vị (`GET /companies`, `/companies/{id}`, `/companies/{id}/units`) cho mọi người đã đăng nhập,
  chỉ trong các công ty của họ (tenant + RLS) — form hồ sơ cần chọn công ty/đơn vị; sửa vẫn chỉ quản trị hệ thống. Trước đây (TASK-013) chỉ quản trị được đọc. (Tùng Nguyễn, 2026-12-10)
CONFIRMED: quyền luôn tính theo từng công ty, kể cả vai trò phạm vi GROUP — phạm vi GROUP chỉ mở rộng phạm vi dữ liệu (cả công ty) ở
  những công ty mà người đó có quyền; không mang quyền sang công ty khác (`CallerAccess.can`, `EmployeeGuard.visible`). Đúng với
  quy tắc TASK-015 "không dùng tập quyền gộp của mọi công ty". (Tùng Nguyễn, 2026-12-10)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi là HR công ty A When tôi lưu hồ sơ mới đủ trường bắt buộc Then hệ thống sinh mã nhân viên theo tiền tố công ty A và hiển thị hồ sơ
- [x] AC2 — Given đã có nhân viên đang làm việc với CCCD 001090000001 When tôi tạo hồ sơ khác cùng CCCD Then hệ thống báo trùng CCCD và không lưu (negative)
- [x] AC3 — Given tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở hồ sơ nhân viên đơn vị mình Then CCCD và số tài khoản hiển thị dạng che (negative)
- [x] AC4 — Given tôi là HR có quyền xem dữ liệu nhạy cảm When tôi mở hồ sơ một nhân viên Then CCCD hiện đầy đủ và nhật ký ghi tôi, thời điểm, hồ sơ và trường CCCD (Q3: hiện luôn thay vì bấm hiện)
- [x] AC5 — Given tôi là nhân viên đã đăng nhập When tôi mở "Hồ sơ của tôi" Then tôi thấy hồ sơ của mình ở chế độ chỉ xem
- [x] AC6 — Given tôi là nhân viên When tôi mở đường dẫn hồ sơ của người khác Then hệ thống trả "Không có quyền" (negative)
- [x] AC7 — Given người dùng U có vai trò phạm vi "đơn vị: Kinh doanh" When U mở danh sách nhân sự Then chỉ thấy nhân viên của Kinh doanh và đơn vị con (chuyển từ TASK-015 AC2, quyết định Q2 ngày 2026-12-10)
- [x] AC8 — Given hồ sơ nhân viên X có email trùng email một tài khoản When lưu hồ sơ hoặc tạo tài khoản Then tài khoản được liên kết với nhân viên X (chuyển từ TASK-015, Q2)
- [x] AC9 — Given một hồ sơ đã có When HR sửa SĐT và STK Then nhật ký ghi người sửa, thời điểm, hồ sơ và tên hai trường đã đổi (không ghi giá trị) (BR-20)
- [x] AC10 — Given CCCD, STK… đã lưu When đọc thẳng bảng trong cơ sở dữ liệu Then chỉ thấy bản mã hoá, không thấy giá trị gốc (ADR-0013)

## Out of scope
- Trường tuỳ chỉnh, điều chuyển/kiêm nhiệm, đổi công ty của hồ sơ → TASK-018. Nhập Excel, hợp đồng → TASK-021. File giấy tờ → TASK-038.
- Nghỉ việc + tự khoá tài khoản → TASK-023. Màn hình tra cứu nhật ký → TASK-025. Bảng tái định danh (ADR-0015), lương → sau.
- Xoay khoá mã hoá (chỉ lưu `key_version` = 1 sẵn sàng cho việc này).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **shared/crypto** (ADR-0013): `FieldCipher` — AES-256-GCM, IV 12 byte ngẫu nhiên mỗi lần, khối lưu = `key_version(1 byte) ‖ IV ‖
   ciphertext+tag` trong cột `bytea`; `BlindIndex` — HMAC-SHA256 (hex) khoá riêng. Khoá đọc từ `APP_FIELD_ENC_KEY` /
   `APP_FIELD_HMAC_KEY` (base64, 32 byte); thiếu hoặc sai độ dài → ứng dụng dừng khi khởi động. Dev compose có khoá mặc định chỉ dev
   (như `APP_DB_PASSWORD`); test sinh khoá ngẫu nhiên lúc chạy. `@Convert` JPA `EncryptedStringConverter` để entity đọc/ghi chuỗi rõ.
2. **audit** (module mới): bảng `audit_log` (group, company, actor id + email, action `VIEW_SENSITIVE`/`CREATE`/`UPDATE`, entity
   type + id, `fields text[]`, thời điểm), RLS theo công ty, `hrm_app` chỉ có `INSERT, SELECT` (revoke update/delete → append-only).
   `AuditFacade.record(AuditEntry)` ghi trong transaction của người gọi.
3. **identity** (bổ sung công khai): `CurrentAccess` (id tài khoản, quản trị?, `authoritiesIn(companyId)`, `DataScope`) đọc từ
   Authentication của request — employee kiểm quyền theo công ty như `RoleGuard`; `IdentityFacade.accountIdByEmail(email)`; sự kiện
   công khai `AccountCreated(accountId, email)` phát trong `AccountService.create`.
4. **employee** (module mới): bảng `emp_employee` (+ `emp_dependent`, `emp_education` con, `emp_code_counter(company_id, last_value)`),
   RLS; unique `(company_id, code)`, unique `national_id_hash` where `status = 'ACTIVE'`, unique `(group_id, lower(email))`, unique
   `account_id`. `EmployeeService`: tạo (mã = tiền tố + `last_value+1` đệm 5, `update … returning` khoá dòng), sửa (version, ghi
   tên trường đổi vào nhật ký), xem (che `********1234` trừ khi có `SENSITIVE:VIEW` trong công ty hồ sơ hoặc là chính mình → ghi
   `VIEW_SENSITIVE` các trường có giá trị), danh sách (lọc theo phạm vi: SQL `company_id in (…)` + `unit_id in (…)`/self, phân trang,
   không trả trường nhạy cảm), `me`. `EmployeeAccess` gom luật quyền + phạm vi. Liên kết tài khoản khi lưu (theo email) và khi nhận
   `AccountCreated` (`@ApplicationModuleListener`).
5. **API** (contract-first, `docs/api/openapi.yaml`, tag `employee`): `GET /employees` (`companyId`, `unitId`, `status`, `q`, `page`,
   `pageSize`), `POST /employees`, `GET /employees/{id}`, `PUT /employees/{id}`, `GET /employees/me`; `kit-run apigen`.
6. **Frontend** `features/employee`: trang Nhân sự (bảng phân trang server, lọc đơn vị/trạng thái/tìm, nút Thêm), trang hồ sơ
   `/nhan-su/:id` (tab Thông tin chung · Người phụ thuộc · Học vấn; xem → Sửa), form tạo/sửa, trang "Hồ sơ của tôi" chỉ xem
   ("Thông tin sai? Liên hệ HR"); menu "Nhân sự" theo `EMPLOYEES:VIEW`, "Hồ sơ của tôi" cho mọi người; i18n vi/en.

### Alternatives considered
- Mã hoá ở PostgreSQL (`pgcrypto`): khoá phải gửi vào câu SQL/kết nối → lộ trong log/`pg_stat_statements`; ADR-0013 chọn tầng ứng dụng.
- Người phụ thuộc/học vấn lưu `jsonb`: gọn nhưng MST người phụ thuộc cần mã hoá từng giá trị và kiểm dữ liệu khó hơn; bảng con chuẩn 3NF.
- Mã NV bằng `max(code)+1`: hai người tạo cùng lúc sinh trùng; sequence PostgreSQL theo công ty phải tạo động → chọn bảng đếm khoá dòng.
- Ghi nhật ký qua outbox/sự kiện bất đồng bộ: có thể mất bản ghi nếu lỗi; BR-20 yêu cầu 100% → ghi cùng transaction.

### Touches
- Mới: `backend/.../shared/crypto/*`, module `audit`, module `employee`, migration `V2026121018xx__audit_log.sql`,
  `V2026121019xx__employee.sql`, `docs/api/openapi.yaml` (employee), `frontend/src/features/employee/*`, routes, menu, i18n.
- Sửa: identity (`CurrentAccess`, `IdentityFacade`, `AccountCreated` trong `AccountService.create`), `package-info` allowedDependencies,
  `.env.example`/`compose.yaml`/`compose/compose.dev.yaml` (khoá mã hoá), README, `docs/architecture/data-model.md` (ERD employee, audit).

### Risks
- Mất khoá mã hoá = mất dữ liệu nhạy cảm: khoá chỉ trong env, runbook sao lưu khoá (ghi README); test kiểm khởi động thất bại khi thiếu khoá.
- Lọc phạm vi sai → lộ hồ sơ: IT cho từng loại phạm vi (công ty, đơn vị gồm con, bản thân, công ty khác) + RLS là lớp thứ hai.
- Nhật ký bị sửa: quyền DB chỉ INSERT/SELECT; IT kiểm `update audit_log` bị từ chối với `hrm_app`.
- Kích thước lớn (vượt 2000 dòng): người dùng cho giữ một task theo khái niệm module (2026-12-10).

### Slices
1. `shared/crypto` + `audit` (bảng, facade, append-only) + unit test mã hoá. Checkpoint.
2. employee backend: migration, entity, tạo/sửa/xem/danh sách theo phạm vi, che + nhật ký, liên kết tài khoản, OpenAPI + IT (AC1–AC10). Checkpoint.
3. Frontend: danh sách, hồ sơ, form, Hồ sơ của tôi, menu + test. Checkpoint.
4. Docs (data-model, README, RTM, QA), review, verify, finish.

## 4. Test plan
<!-- Link docs/qa/TASK-017.md (create: .agent/scripts/kit-new testplan TASK-017) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-017.md — TC-01…TC-16.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1–4 = Slice 1–4.
2. Slice 1 → cp-3 (mã hoá trường + audit). Slice 2 → cp-4 (employee backend, OpenAPI, apigen). Slice 3 → cp-5 (frontend).
3. Lệch so với plan (ghi lại để người duyệt thấy):
   - Danh sách dùng `page`/`size` (khớp `PageResponse` có sẵn) thay vì `pageSize`.
   - `POST`/`PUT /employees` trả `{id, code, version}` (không trả hồ sơ): mở hồ sơ là một lần "xem" có ghi nhật ký, tránh ghi
     nhật ký xem nhạy cảm mỗi lần lưu.
   - Thêm lỗi 422 `EMPLOYEE_COMPANY_CHANGE` (đổi công ty khi sửa = điều chuyển, TASK-018).
   - Mở quyền đọc công ty/đơn vị cho mọi người đã đăng nhập (xem ASSUMPTION §2) — form hồ sơ cần.
   - Giao diện không cho "Sửa" hồ sơ đang bị che (form sẽ gửi lại giá trị che).
   - Sửa hồ sơ cần thêm quyền xem trường nhạy cảm (403 nếu đang thấy dạng che): người chỉ thấy `****1234` không thể ghi đè
     STK/CCCD mù hay gửi lại giá trị che (review). Liên kết tài khoản đã có không đổi khi sửa email; tài khoản đã gắn hồ sơ khác → 409
     `EMPLOYEE_ACCOUNT_LINKED`.
   - Form dùng AntD Form như các form có sẵn (dự án chưa có react-hook-form/zod; không thêm phụ thuộc).

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
- Hành vi: HR tạo/sửa hồ sơ (mã = tiền tố + 5 số, khoá dòng bộ đếm), CCCD duy nhất toàn tập đoàn với hồ sơ đang làm việc (chỉ mục
  HMAC), trường nhạy cảm mã hoá AES-256-GCM và che `****1234` khi không có quyền; mở hồ sơ hiện đầy đủ → ghi `VIEW_SENSITIVE`; sửa →
  ghi `UPDATE` với tên trường đổi; danh sách lọc theo quyền từng công ty + phạm vi dữ liệu; "Hồ sơ của tôi"; liên kết tài khoản ↔ hồ
  sơ theo email (khi lưu hồ sơ và khi tạo tài khoản, sự kiện `AccountCreated` qua outbox).
- File: `shared/crypto/*`, module `audit`, module `employee`, identity (`CallerAccess`, `CurrentAccess`, `IdentityFacade`,
  `AccountCreated`), organization (`employeeCodePrefix`, quyền đọc), migration `V202612101900__audit_log.sql`,
  `V202612102000__employee.sql`, `frontend/src/features/employee/*`, router, menu, i18n.
- Kiểm chứng: `mvn -B -o verify` (33 unit + 60 IT), `FieldCipherTest`, `AuditLogIntegrationTest`, `EmployeeIntegrationTest` (17),
  `OrganizationApiIntegrationTest`; vitest 32 test (gồm `employee.test.tsx`); `kit-run format_check lint typecheck arch`; Spectral.
- Tài liệu sống: `docs/api/openapi.yaml` (tag employee, tham số Page/Size), `docs/architecture/data-model.md` (ERD employee + audit,
  từ điển dữ liệu), README (khoá mã hoá + sao lưu khoá, menu), `docs/ba/RTM.md` (FR-03, FR-06 done), `docs/qa/TASK-017.md`.
- Review (code-reviewer): đã sửa 2 BLOCKER (quyền vai trò GROUP sang công ty khác; chiếm liên kết tài khoản qua email khi sửa), 1 MAJOR
  (người thấy dạng che vẫn sửa được trường nhạy cảm), MINOR (che ≥ một nửa ký tự với giá trị ngắn; linker thử lại khi xung đột version;
  trang hồ sơ không tải lại khi focus để không ghi "xem" thừa).
- Review CodeRabbit (PR #17): "Hồ sơ của tôi" đọc toàn tập đoàn trong transaction riêng, lọc theo tài khoản đăng nhập (không phụ
  thuộc vai trò); hồ sơ lưu mà chưa liên kết → kiểm lại sau commit (`LinkPending`, chống lỡ liên kết khi tạo tài khoản cùng lúc);
  chuỗi rỗng ở trường tuỳ chọn = bỏ trống; test hash không còn ngẫu nhiên lỗi; FR-06 `partial` (hợp đồng → TASK-021, quá trình công
  tác → TASK-018). Bỏ qua: tiêm qua constructor trong test, khoá test cố định (khoá ngẫu nhiên mỗi JVM là chủ ý: không để khoá trong repo).
- Sửa thêm (người dùng báo khi chạy local): sau khi dựng lại frontend, tab đang mở bản cũ gặp "Đã có lỗi xảy ra" ở mọi trang (chunk
  lazy cũ không còn) → `RouteError` tự tải lại trang một lần khi lỗi là tải chunk (chặn lặp 10 giây); test `route-error.test.tsx`.
- Còn mở: màn hình tra cứu nhật ký → TASK-025; xoay khoá mã hoá (`FieldCipher` hiện chỉ đọc `key_version` hiện tại) → task sau.

### Docs impact (`.agent/rules/project/documentation.md`)
| Area | Cập nhật |
|---|---|
| Module doc | `docs/modules/employee.md`, `docs/modules/audit.md` (mới), index `docs/modules/README.md` |
| Data model | `docs/architecture/data-model.md` (ERD employee + audit, từ điển dữ liệu) |
| API | `docs/api/openapi.yaml` (tag employee) + `kit-run apigen` |
| Security | `THREAT-MODEL.md` (T-04, T-05, T-06, T-10 + 2 abuse case; thiếu IP trong `audit_log` → TASK-025), `PII-REGISTER.md` (STK ở `emp_employee`; người phụ thuộc, liên hệ khẩn cấp, học vấn) |
| Glossary | `docs/GLOSSARY.md`: mã nhân viên, quyền thao tác, che dữ liệu, nhật ký truy cập, liên kết tài khoản – hồ sơ |
| Architecture | n/a — module employee/audit đã có trong `modules.md` và SOLUTION từ TASK-004 |
| BA | `docs/ba/RTM.md` (FR-03, FR-06 done) |
| Lessons | `.agent/memory/LESSONS.md`: 2 BLOCKER + 1 MAJOR của review (và bài học các task trước, viết bù) |
| ADR | n/a — không có lựa chọn mới ngoài ADR-0013 |

## Risks / rollback notes
- Rollback: migration chỉ thêm bảng mới (`audit_log`, `emp_*`); revert PR là đủ khi chưa có dữ liệu thật. Đã có dữ liệu → giữ bảng.
- Khoá mã hoá: thiếu → backend dừng khi khởi động (có chủ đích); mất khoá → mất dữ liệu nhạy cảm (README hướng dẫn sao lưu).

## Progress log
- 2026-12-10 20:01 — checkpoint cp-7: daily: backfill 12-08 and 12-09, update 12-10
- 2026-12-10 19:55 — checkpoint cp-6: docs impact: security docs, docs map, §7 table
- 2026-12-10 19:29 — finished, PR to develop
- 2026-12-10 19:16 — Review: BLOCKER 2 fixed · MAJOR 1 fixed · MINOR 3 fixed, 1 deferred (key rotation) — by code-reviewer [code a50e5ebad8a4]
- 2026-12-10 19:04 — checkpoint cp-5: feat(employee): add employee list, record, form and my profile pages
- 2026-12-10 18:53 — checkpoint cp-4: feat(employee): add employee records API with masking and audit
- 2026-12-10 18:40 — checkpoint cp-3: feat(audit): add field encryption and append-only audit log
- 2026-12-10 18:39 — checkpoint cp-3: feat(shared,audit): add field cipher, blind index and append-only audit log
- 2026-12-10 18:30 — Plan approved by Tùng Nguyễn 
- 2026-12-10 17:37 — checkpoint cp-2: plan TASK-017
- 2026-12-10 17:31 — checkpoint cp-1: handoff: STATE and daily after TASK-015
- 2026-12-10 17:31 — started on feature/TASK-017-ho-so-nhan-su-co-ban-ma-hoa-truong-nhay (base: develop @ 722c6b4)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
