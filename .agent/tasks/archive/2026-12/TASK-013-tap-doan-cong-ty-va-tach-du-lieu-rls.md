---
id: TASK-013
title: Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-012]
assignee:
branch: feature/TASK-013-tap-doan-cong-ty-va-tach-du-lieu-theo-co
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 23:03
started: 2026-12-09
done: 2026-12-10
---
# TASK-013 — Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức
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
Tập đoàn, công ty và tách dữ liệu theo công ty (RLS). Giai đoạn: M1 (docs/plan/ROADMAP.md). Ghi chú: Nền tảng ADR-0003; phần dữ liệu tập đoàn/công ty của US-01.

Source: docs/plan/ROADMAP.md (TASK-008, 2026-12-09); docs/architecture/SOLUTION.md, ADR liên quan.

Gộp TASK-014 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Cây đơn vị tổ chức.
TASK-014 — Source: US-01 (Dựng cây cơ cấu tổ chức, `docs/ba/stories/US-01-dung-cay-co-cau-to-chuc.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).
Hiện trạng (đọc 2026-12-09, sau TASK-012):
- Chỉ có module `shared`, `identity` (`iam_account`, đăng nhập phiên Redis). Chưa có bảng tổ chức, chưa có ngữ cảnh công ty, chưa RLS.
- Ứng dụng và Flyway cùng kết nối bằng user chủ DB (`POSTGRES_USER`) → RLS sẽ bị bỏ qua nếu giữ nguyên (chủ bảng không chịu RLS).
- ADR-0003: mọi bảng nghiệp vụ có `group_id`, `company_id`; lọc ở ứng dụng (Hibernate filter) + RLS lớp hai; phạm vi đơn vị qua `unit_path`.
- BA: CONG_TY = tên*, mã*, tiền tố mã NV*, ngày nghỉ tuần*, N giờ nhắc duyệt; DON_VI = tên* (≤ 200), mã* (duy nhất trong công ty),
  loại* (chi nhánh/phòng ban), đơn vị cha, trưởng đơn vị (+ IP/toạ độ chấm công cho chi nhánh). modules.md: `organization` sở hữu
  `org_group`, `org_company`, `org_unit`; `identity` được phụ thuộc `organization`.


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — chỉ tài khoản "quản trị hệ thống" (cờ `system_admin`, admin seed có sẵn) quản lý công ty/cây và thấy toàn tập đoàn; tài khoản khác → 403 và không thấy công ty nào (Q3). Vai trò + phạm vi → TASK-015
- [x] Data & validation — công ty: mã (≤ 20, duy nhất trong tập đoàn), tên (≤ 200), tiền tố mã NV (1–10 chữ/số in hoa, duy nhất trong tập đoàn), ngày nghỉ tuần (≥ 1 ngày), giờ nhắc duyệt (1–168). Đơn vị: tên (≤ 200), mã (≤ 20, duy nhất trong công ty, không phân biệt hoa thường), loại BRANCH/DEPARTMENT, cha cùng công ty
- [x] Edge cases — xoá đơn vị còn đơn vị con → từ chối; chuyển đơn vị vào chính nó/nhánh con của nó → từ chối; hai người sửa cùng đơn vị → 409 (`@Version`); trùng mã do tạo đồng thời → ràng buộc unique → 409
- [x] Errors — 409 `ORG_UNIT_CODE_EXISTS` "Mã đơn vị đã tồn tại"; 409 `ORG_UNIT_HAS_EMPLOYEES` (kèm số nhân viên); 409 `ORG_UNIT_HAS_CHILDREN`; 422 `ORG_UNIT_INVALID_PARENT`; 409 `ORG_COMPANY_CODE_EXISTS` / `ORG_COMPANY_PREFIX_EXISTS`; 404 khi không thấy (kể cả công ty khác — không lộ tồn tại); 403 không phải quản trị
- [x] Numbers — ≤ 20 công ty, ≤ 500 đơn vị/công ty: trả cây phẳng (danh sách có `parentId`), không phân trang; chuyển nhánh cập nhật `unit_path` một câu SQL
- [x] State — công ty `ACTIVE` (ngừng hoạt động để sau); đơn vị không có trạng thái, xoá cứng khi trống (chưa có dữ liệu tham chiếu)
- [x] Integrations — `organization` khai báo SPI `UnitMembershipCounter` (đếm nhân viên trong đơn vị) — `employee` cài ở TASK-017; chưa có cài đặt → 0. `identity` dùng `OrganizationFacade` lấy id tập đoàn cho ngữ cảnh
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Một bản cài phục vụ bao nhiêu tập đoàn? | Nhiều pháp nhân nhưng của một chủ = một tập đoàn gồm nhiều công ty con. Tenant = công ty (RLS tách dữ liệu giữa công ty); tập đoàn tạo sẵn khi cài; giữ `group_id` để sau này mở rộng nhiều tập đoàn | Tùng Nguyễn / 2026-12-09 |
| Q2 | Ứng dụng kết nối DB bằng user nào (RLS)? | Tách user: Flyway dùng user chủ DB, ứng dụng dùng `hrm_app` (không phải chủ bảng) → RLS luôn áp dụng | Tùng Nguyễn / 2026-12-09 |
| Q3 | Ai quản lý tổ chức trước TASK-015? | Chỉ quản trị hệ thống (cờ trên tài khoản, admin seed có), thấy toàn tập đoàn; người khác 403 | Tùng Nguyễn / 2026-12-09 |
| Q4 | Thao tác trên cây đơn vị? | Thêm, sửa, xoá, di chuyển (US-01) | Tùng Nguyễn / 2026-12-09 |
| Q5 | "Cài đặt mặc định" của công ty mới (AC3)? | Đề xuất: ngày nghỉ tuần = Thứ Bảy + Chủ Nhật, nhắc duyệt sau 24 giờ; sửa được ngay — người dùng duyệt cùng plan | agent đề xuất / 2026-12-09 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given 2 công ty A, B có dữ liệu When người dùng công ty A truy vấn Then không thấy bản ghi công ty B (test chống lọt dữ liệu, SEC-08) — test: TC-01 `TenantIsolationIntegrationTest::firstCompanyContextSeesOnlyItsUnits`
- [x] AC2 — Given truy vấn chạy bằng user DB của ứng dụng When bỏ qua bộ lọc ứng dụng Then RLS PostgreSQL vẫn chặn dữ liệu công ty khác (negative) — test: TC-02, TC-03 `rlsBlocksOtherCompanyEvenWithoutAppFilter`, `noTenantContextSeesNothing`, `applicationIsNotTheTableOwner`
- [x] AC3 — Given quản trị tập đoàn When tạo công ty mới với tiền tố mã nhân viên Then công ty xuất hiện trong danh sách và có cài đặt mặc định — test: TC-04, TC-05, TC-14
- [x] AC4 — Given tôi có quyền quản lý tổ chức When tôi thêm phòng ban "Kế toán" dưới chi nhánh "Hà Nội" với mã chưa dùng Then cây hiển thị "Kế toán" là con của "Hà Nội" — test: TC-06, TC-12
- [x] AC5 — Given công ty đã có đơn vị mã "KT" When tôi tạo đơn vị khác mã "KT" trong cùng công ty Then hệ thống báo "Mã đơn vị đã tồn tại" và không lưu (negative) — test: TC-07, TC-12
- [x] AC6 — Given phòng "Kế toán" còn 3 nhân viên When tôi xoá phòng Then hệ thống từ chối và báo còn 3 nhân viên (negative) — test: TC-08, TC-13
- [x] AC7 — Given chi nhánh "Hà Nội" có phòng "Kế toán" When tôi chuyển "Hà Nội" sang dưới chi nhánh "Miền Bắc" Then cả nhánh đi theo ("Kế toán" vẫn là con của "Hà Nội"); chuyển một đơn vị vào chính nhánh con của nó bị từ chối (negative) — test: TC-09, TC-10, TC-15
- [x] AC8 — Given tài khoản không phải quản trị hệ thống When gọi API tổ chức Then nhận 403 và không thấy công ty nào (negative) — test: TC-11

## Out of scope
- Trưởng đơn vị (cần nhân viên — TASK-017), IP/toạ độ chấm công của chi nhánh (task chấm công), ngừng hoạt động/xoá công ty.
- Vai trò, phạm vi công ty/đơn vị theo vai trò (TASK-015) — task này chỉ có cờ quản trị hệ thống. Sơ đồ tổ chức, danh bạ (US-28, US-29).
- Kéo-thả trên cây (di chuyển bằng chọn "đơn vị cha mới"); nhiều tập đoàn (giữ cột, chưa có màn hình).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**DB & RLS (ADR-0003, Q1, Q2)**
- Flyway `V202612100900__organization.sql`: `org_group` (id, code, name); `org_company` (group_id, code, name, employee_code_prefix,
  weekly_days_off `smallint[]` (ISO 1–7), approval_reminder_hours, status); `org_unit` (group_id, company_id, parent_id, code, name, type,
  `unit_path` text `/<id>/<id>/`); unique `(group_id, lower(code))` công ty, `(group_id, upper(prefix))`, `(company_id, lower(code))` đơn
  vị; index `(company_id, unit_path text_pattern_ops)`. Cột audit + version. `iam_account.system_admin boolean` (Q3).
- Role `hrm_app` (NOLOGIN trong migration; `GRANT SELECT, INSERT, UPDATE, DELETE` mọi bảng + default privileges). Callback Flyway
  `afterMigrate.sql` đặt `LOGIN PASSWORD '${app_db_password}'` từ biến `APP_DB_PASSWORD` (mỗi lần migrate đồng bộ mật khẩu).
  Ứng dụng: `spring.datasource.username=hrm_app`; Flyway: `spring.flyway.user/password` = user chủ DB.
- RLS bật trên `org_company` (`id = any(app.company_ids) or app.all_companies`) và `org_unit` (`company_id` tương tự); kiểm
  `group_id = app.group_id`. `org_group`, `iam_account` không RLS (cấp tập đoàn, đăng nhập trước khi có ngữ cảnh).

**Ngữ cảnh công ty (`shared`)**
- `TenantContext` record (groupId, companyIds, allCompanies) + SPI `TenantResolver`; `identity` cài: quản trị hệ thống →
  allCompanies của tập đoàn; người khác → rỗng (TASK-015 thay bằng phạm vi vai trò). Không đăng nhập → rỗng (không thấy gì).
- `TenantAwareDataSource` (bọc DataSource): mỗi lần lấy connection chạy `set_config('app.group_id'|'app.company_ids'|
  'app.all_companies', …, false)` theo ngữ cảnh hiện tại — luôn ghi đè nên connection trong pool không mang ngữ cảnh cũ.
- Lớp 1 (ứng dụng): `CompanyScopedEntity` (@MappedSuperclass: group_id, company_id) + Hibernate `@Filter companyFilter`; aspect bật
  filter trước mọi repository (`..repository..`). Lớp 2: RLS. `companyId` lấy từ đường dẫn + kiểm trong ngữ cảnh, không từ body.

**Module `organization`**
- `CompanyService` (tạo với mặc định Q5, sửa, liệt kê), `UnitService` (thêm, sửa, xoá, chuyển). Chuyển: cấm cha là chính nó/nhánh
  con (`unit_path` cha bắt đầu bằng path của nó) → `ORG_UNIT_INVALID_PARENT`; cập nhật path cả nhánh bằng một `UPDATE … SET unit_path =
  :new || substring(…)` trong cùng transaction. Xoá: còn con → `ORG_UNIT_HAS_CHILDREN`; tổng `UnitMembershipCounter` > 0 →
  `ORG_UNIT_HAS_EMPLOYEES` (detail có số). Logic cây là class thuần `service/tree/UnitPaths` có unit test.
- `OrganizationFacade` (public): `groupId()`, `companyExists(id)` cho module khác; SPI `UnitMembershipCounter` (public).
- API `/api/v1`: `GET/POST /companies`, `GET/PUT /companies/{id}`, `GET/POST /companies/{id}/units`, `PUT/DELETE /units/{id}`,
  `POST /units/{id}/move` {parentId|null}. `@PreAuthorize(OrganizationPermissions.MANAGE)` = quyền `SYSTEM_ADMIN` (bật method security).
- `GroupSeeder`: tạo tập đoàn khi chưa có (`APP_GROUP_NAME`, mặc định "Tập đoàn"); `AdminSeeder` đặt `system_admin = true`.

**Frontend `features/organization`**
- `/to-chuc/cong-ty`: bảng công ty + form tạo/sửa (mã, tên, tiền tố, ngày nghỉ tuần, giờ nhắc). `/to-chuc`: chọn công ty → AntD `Tree`
  + khung chi tiết: thêm con, sửa, xoá (xác nhận), "Chuyển đến…" (chọn cha mới). Lỗi hiện theo `code` (i18n). Menu đầu trang: Trang
  chủ · Tổ chức · Công ty (qua prop của `AppLayout`).

**Phụ thuộc mới**: không.

### Alternatives considered
- Hibernate multi-tenancy `@TenantId`: một tenant/phiên, không hợp người thấy nhiều công ty — chọn `@Filter` + RLS.
- `SET LOCAL` mỗi transaction (hook TransactionSynchronization): phức tạp với JPA, dễ sót câu ngoài transaction — chọn đặt ngữ cảnh khi
  lấy connection (luôn ghi đè), cùng hiệu quả.
- Một user DB + `FORCE ROW LEVEL SECURITY`: ít cấu hình nhưng user chủ vẫn tắt được RLS — người dùng chọn tách user (Q2).
- Closure table cho cây: truy vấn mạnh hơn nhưng thêm bảng — `unit_path` (materialized path) đã chốt ở ADR-0003, đủ cho ≤ 500 đơn vị.

### Touches
- Backend: `organization/**` (mới), `shared` (tenant, data source, filter aspect, CompanyScopedEntity), `identity` (system_admin,
  TenantResolver, authorities, method security), Flyway (2 migration + callback), `application.yml` (2 user DB, flyway placeholders).
- Frontend: `features/organization/**`, router, AppLayout (menu), i18n, client sinh lại.
- Runtime/docs: compose + `.env*.example` (`APP_DB_USER`, `APP_DB_PASSWORD`, `APP_GROUP_NAME`), openapi.yaml, data-model.md (ERD
  org + dictionary), SOLUTION/THREAT-MODEL (SEC-08), README (2 user DB).

### Risks
- DB dev/CI hiện có: role `hrm_app` chưa có mật khẩu → ứng dụng không kết nối được nếu thiếu `APP_DB_PASSWORD`; compose có mặc định
  dev, CI dùng Testcontainers. Phát hiện bằng `ApplicationIntegrationTest`.
- Quên đặt ngữ cảnh → truy vấn trả rỗng (an toàn, không lộ) — test AC1/AC2 bắt; mọi test integration chạy bằng `hrm_app`.
- Phiên Redis cũ chứa principal cũ (thêm quyền) → phải đăng nhập lại sau khi triển khai (dev: không sao).
- Kích thước: ước tính 1.800–2.200 dòng (gần ngân sách 2.000). Vượt thì báo người dùng.
- Rollback: `kit-task rollback` về `kit/TASK-013/base`; migration mới chỉ thêm bảng/cột.

### Slices
1. Migration + role `hrm_app` + TenantContext/DataSource/RLS + test chống lọt (AC1, AC2). Checkpoint.
2. Công ty + cây đơn vị (service, API, quyền, SPI) + test (AC3–AC8 phía API). Checkpoint.
3. Frontend công ty + cây + menu + test. Checkpoint.
4. Docs, compose/env, verify, review, finish.

## 4. Test plan
<!-- Link docs/qa/TASK-013.md (create: .agent/scripts/kit-new testplan TASK-013) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-013.md — TC-01…TC-14.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1–4 = Slice 1–4; mỗi bước: test đỏ → code xanh → `kit-run check` → checkpoint.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Thay đổi**
- DB (`V202612100900__organization.sql`): `org_group`, `org_company`, `org_unit` (trigger tính `unit_path`), hàm
  `app_uuid_list` / `app_company_visible`, RLS trên `org_company` + `org_unit`, role `hrm_app` + quyền, `iam_account.system_admin`
  (tài khoản đầu tiên = quản trị hệ thống). Callback `db/callback/afterMigrate.sql` đặt mật khẩu `hrm_app` từ `APP_DB_PASSWORD`.
- `shared/tenant`: `TenantContext`, `CurrentTenant` (+ `callAs`), SPI `TenantResolver`, `TenantAwareDataSource` (đặt `app.*` mỗi lần
  lấy kết nối), Hibernate filter tự bật `tenantGroup`/`tenantCompany` (cả tải theo id) qua `GroupScopedEntity`/`CompanyScopedEntity`.
  `BusinessException` mang thêm thuộc tính (`employeeCount`).
- `organization` (module mới): `OrganizationFacade`, SPI `UnitMembershipCounter`, `OrganizationPermissions`; dịch vụ công ty + cây
  đơn vị (thêm/sửa/chuyển nhánh/xoá, khoá dòng công ty khi đổi cây); API `/companies`, `/companies/{id}/units`, `/units/{id}`,
  `/units/{id}/move`; tập đoàn tạo khi khởi động (`APP_GROUP_NAME`).
- `identity`: principal mang `groupId` + `systemAdmin`, quyền `ROLE_SYSTEM_ADMIN`, `SessionTenantResolver`, method security,
  `/auth/me` trả `systemAdmin`. Ứng dụng kết nối bằng `hrm_app`, Flyway bằng user chủ.
- Frontend `features/organization`: trang Công ty (`/to-chuc/cong-ty`), Cơ cấu tổ chức (`/to-chuc`: cây, thêm/sửa/chuyển/xoá),
  menu chính (chỉ quản trị hệ thống), i18n vi/en; `ensureCsrf` + `ApiError` chuyển vào `shared/api`.

**Kiểm chứng**
- Backend `mvn verify`: 25 unit + 22 integration (PostgreSQL thật, ứng dụng chạy bằng `hrm_app` như production), JaCoCo đạt.
  Test chống lọt: lọc ứng dụng, RLS khi bỏ lọc (JDBC trực tiếp bằng `hrm_app`), không ngữ cảnh → 0 dòng, `hrm_app` không phải
  superuser / không BYPASSRLS. Test đồng thời hai lần chuyển chéo.
- Frontend: 21 test Vitest (MSW). `kit-run check` (format, lint, typecheck, arch) xanh.
- Thủ công: `kit-run up` trên DB dev cũ → migration chạy, backend kết nối bằng `hrm_app`, admin cũ được gắn `system_admin`.

**Tài liệu**: `docs/api/openapi.yaml` (tag organization), `docs/architecture/data-model.md` (ERD + dictionary organization),
`docs/architecture/SOLUTION.md` §7b (khoá cây đơn vị), `docs/security/THREAT-MODEL.md` T-04, `docs/ba/RTM.md` US-01, README
(2 user DB, menu), `.env.example` + `compose/.env.*.example` + `compose.yaml` (`APP_DB_USER`, `APP_DB_PASSWORD`, `APP_GROUP_NAME`).

**Việc sau**: trưởng đơn vị + đếm nhân viên thật (`UnitMembershipCounter`) → TASK-017; vai trò/phạm vi công ty cho người dùng
thường → TASK-015; IP/toạ độ chi nhánh → task chấm công.

## Risks / rollback notes
- Phiên Redis cũ (trước TASK-013) không có `groupId`/quyền → người dùng phải đăng nhập lại để thấy menu tổ chức.
- Môi trường đã có phải đặt `APP_DB_PASSWORD` (không chứa `'`); thiếu → ứng dụng không kết nối được DB (lỗi lộ ngay khi khởi động).
- Rollback: `kit-task rollback`; migration chỉ thêm bảng/cột/role (không xoá dữ liệu).

## Progress log
- 2026-12-09 23:54 — finished, PR to develop
- 2026-12-09 23:52 — Review: BLOCKER 0 · MAJOR 1 fixed (concurrent cross moves could build a cycle: company row lock + test) · MINOR 1 (unique race gives generic 409 COMMON_CONFLICT) — re-reviewed after checkstyle rename in test [code 3222aaa33f35]
- 2026-12-10 — Vượt ngân sách size M (3.821 dòng; code ~2.570, còn lại test/docs/kiểu API sinh tự động): người dùng (Tùng Nguyễn) đồng ý chốt task ở kích thước này, không thêm phạm vi
- 2026-12-09 23:39 — Review: BLOCKER 0 · MAJOR 1 fixed (concurrent cross moves could build a cycle: company row lock + test) · MINOR 1 (unique race gives generic 409 COMMON_CONFLICT) — self-review against code-review checklist [code e8ec4c31c64c]
- 2026-12-09 23:38 — checkpoint cp-5: lock company row during unit tree changes
- 2026-12-09 23:35 — checkpoint cp-4: runtime config and docs for organization
- 2026-12-09 23:34 — checkpoint cp-3: organization screens for companies and unit tree
- 2026-12-09 23:33 — checkpoint cp-2: organization screens for companies and unit tree
- 2026-12-09 23:16 — checkpoint cp-1: organization module with RLS tenant isolation and API
- 2026-12-09 23:03 — Plan approved by Tùng Nguyễn 
- 2026-12-09 22:46 — started on feature/TASK-013-tap-doan-cong-ty-va-tach-du-lieu-theo-co (base: develop @ a47b519)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
