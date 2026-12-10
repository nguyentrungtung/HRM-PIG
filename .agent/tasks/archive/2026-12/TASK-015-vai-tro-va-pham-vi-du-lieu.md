---
id: TASK-015
title: Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job)
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-013]
assignee:
branch: feature/TASK-015-vai-tro-quyen-va-pham-vi-du-lieu-tai-kho
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-10 15:34
started: 2026-12-10
done: 2026-12-10
---
# TASK-015 — Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job)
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
Vai trò, quyền và phạm vi dữ liệu. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-08 (Tạo vai trò và gán quyền, `docs/ba/stories/US-08-tao-vai-tro-va-gan-quyen.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-016 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job).
TASK-016 — Source: US-09 (Tạo tài khoản và gán vai trò, `docs/ba/stories/US-09-tao-tai-khoan-va-gan-vai-tro.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Đã đọc (develop @ aad8bd9):
- `identity`: `Account` (`iam_account`: email duy nhất không phân biệt hoa thường, `status` PENDING/ACTIVE/DISABLED, khoá tạm 15 phút,
  `system_admin`). `LoginService` chỉ cho ACTIVE đăng nhập. Phiên Spring Session trên Redis giữ `AuthenticatedAccount(id, email,
  groupId, systemAdmin)` — quyền tính một lần lúc đăng nhập; không có gì kiểm lại trạng thái tài khoản ở các request sau (AC5 chưa có).
- `SessionTenantResolver`: quản trị hệ thống → cả tập đoàn; người khác → **không thấy công ty nào** (chờ task này).
- `OrganizationPermissions.MANAGE = hasRole('SYSTEM_ADMIN')`; `OrganizationFacade` chỉ có `groupId()`; chưa có sự kiện nào
  (`publishEvent` không có), chưa có `spring-boot-starter-mail` / bảng outbox. Compose đã có Mailpit (dev/staging).
- BR-02: vai trò = quyền (xem/tạo/sửa/xoá/duyệt × nhóm chức năng) + một phạm vi (bản thân · đơn vị gồm con · công ty · tập đoàn);
  nhiều vai trò → hợp quyền; 4 vai trò mẫu. BR-03: cờ "Xem dữ liệu nhạy cảm", mặc định chỉ Quản trị và HR. BR-04: email duy nhất.
  ADR-0013: token mời = 32 byte ngẫu nhiên, DB lưu SHA-256, hết hạn 72 giờ, dùng một lần. ADR-0005: việc nền qua outbox.
- Chưa có bảng nhân viên (TASK-017) → "danh sách nhân sự" của AC2 gốc và liên kết tài khoản ↔ nhân viên chuyển sang TASK-017 (Q2).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — quản trị hệ thống luôn được; người có quyền nhóm "Người dùng & phân quyền" (USERS) quản lý vai trò/tài khoản trong công ty mình thấy (Q3). Không leo thang: người không phải quản trị hệ thống không cấp được quyền mình không có và không đặt phạm vi "tập đoàn". Không có quyền → 403
- [x] Data & validation — vai trò: tên 1–100 ký tự, duy nhất trong công ty (không phân biệt hoa thường), phạm vi bắt buộc, quyền ⊂ danh mục cố định (nhóm chức năng × hành động), cờ nhạy cảm; tài khoản: email ≤ 254, hợp lệ, duy nhất toàn hệ thống (BR-04), ≥ 1 vai trò; gán vai trò phạm vi "đơn vị" bắt buộc chọn đơn vị thuộc công ty của vai trò; mật khẩu kích hoạt 10–128 ký tự (như mật khẩu admin đầu tiên)
- [x] Edge cases — xoá vai trò đang gán → 409 + danh sách email (AC3); sửa vai trò bằng form cũ → 409 (version như TASK-049); token kích hoạt hết hạn/đã dùng/sai → 400 `IDENTITY_TOKEN_INVALID` (cùng một lỗi, không lộ lý do); gửi lại lời mời huỷ token cũ; email gửi lỗi → outbox thử lại, không gửi trùng; công ty tạo trước task này → bổ sung 4 vai trò mẫu khi khởi động
- [x] Errors — 409 `IDENTITY_ROLE_NAME_EXISTS`, 409 `IDENTITY_ROLE_IN_USE` (+ `accounts`), 409 `IDENTITY_EMAIL_EXISTS`, 400 `IDENTITY_TOKEN_INVALID`, 403 `IDENTITY_PRIVILEGE_ESCALATION`, 422 `IDENTITY_INVALID_ASSIGNMENT`; tài khoản bị khoá gửi request → phiên bị huỷ, 401 (giao diện về trang đăng nhập)
- [x] Numbers — ~100 người, vài chục vai trò; danh sách không phân trang (dưới 500 dòng, như TASK-013); quyền + phạm vi tính lại mỗi request từ cache (xoá cache khi đổi vai trò/gán/khoá) → khoá có hiệu lực ngay request kế tiếp
- [x] State — tài khoản: PENDING (đã mời) → ACTIVE (kích hoạt) ⇄ DISABLED (khoá/mở khoá); mở khoá tài khoản chưa kích hoạt trả về PENDING; token: còn hạn → đã dùng / hết hạn / bị thay
- [x] Integrations — SMTP: Mailpit (dev/staging), Gmail SMTP (prod) qua biến môi trường; gửi bằng listener của Spring Modulith sau commit, sự kiện lưu trong bảng `event_publication` (outbox, ADR-0005), thử lại khi khởi động lại và định kỳ; SMTP chết → tài khoản vẫn tạo, email gửi sau
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Vai trò theo công ty hay chung tập đoàn? | Theo từng công ty; tạo công ty → sinh 4 vai trò mẫu (Quản trị, HR, Quản lý, Nhân viên); tên duy nhất trong công ty | Người dùng, 2026-12-10 |
| Q2 | AC2/AC4 cần bảng nhân viên (TASK-017 chưa làm)? | TASK-015 làm trước; AC2 kiểm bằng phạm vi dữ liệu tính ra (tập đơn vị Kinh doanh + con); lọc danh sách nhân sự theo phạm vi và liên kết tài khoản ↔ nhân viên chuyển thành AC của TASK-017; email kích hoạt gửi tới email tài khoản | Người dùng, 2026-12-10 |
| Q3 | Ai quản lý vai trò/tài khoản? | Quản trị hệ thống + vai trò có quyền nhóm "Người dùng & phân quyền" (giao được cho HR) | Người dùng, 2026-12-10 |
| Q4 | Gửi email kích hoạt thế nào? | Outbox Spring Modulith (`spring-modulith-starter-jpa`, bảng `event_publication`) + `spring-boot-starter-mail`; dev Mailpit, prod Gmail SMTP qua biến môi trường | Người dùng, 2026-12-10 |
| Q5 | "Bỏ quyền duyệt đơn công tác" (AC1) chi tiết tới loại đơn? | Không: BR-02 cấp quyền theo nhóm chức năng, không theo bản ghi → bỏ quyền "Duyệt" của nhóm "Đơn từ" | agent theo BR-02, 2026-12-10 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given có vai trò mẫu "Quản lý" When tôi nhân bản thành "Trưởng ca", bỏ quyền duyệt đơn công tác, phạm vi "đơn vị" và lưu Then vai trò "Trưởng ca" xuất hiện với đúng quyền đó — (AccessIntegrationTest::copiedRoleKeepsExactlyTheChosenPermissions, ::duplicateRoleNameIsRejected; access.test.tsx::manages roles and accounts)
- [x] AC2 — Given người dùng U có vai trò phạm vi "đơn vị: Kinh doanh" (Kinh doanh có đơn vị con "KD Miền Bắc") When U gửi một request Then phạm vi dữ liệu của U gồm đúng công ty đó và các đơn vị Kinh doanh + KD Miền Bắc, không gồm đơn vị khác hay công ty khác (lọc danh sách nhân sự theo phạm vi: TASK-017, Q2) — (AccessIntegrationTest::unitScopeCoversTheUnitAndItsChildrenOnly; DataScopesTest)
- [x] AC3 — Given vai trò "Trưởng ca" đang gán cho 4 người When tôi xoá vai trò Then hệ thống từ chối và liệt kê 4 người (negative) — (AccessIntegrationTest::roleInUseCannotBeDeleted; access.test.tsx::manages roles and accounts)
- [x] AC4 — Given email x@congty.vn chưa có tài khoản When tôi tạo tài khoản với email đó và gán vai trò "Nhân viên" Then tài khoản ở trạng thái chờ kích hoạt, một email có link kích hoạt được gửi tới x@congty.vn, và mở link + đặt mật khẩu thì đăng nhập được (link chỉ dùng một lần) — (AccountIntegrationTest::invitedAccountActivatesOnceAndLogsIn, ::expiredOrShortActivationIsRejected, ::failedEmailStaysInTheOutboxAndIsSentAgain; access.test.tsx)
- [x] AC5 — Given tôi khoá tài khoản của X When X đang đăng nhập gửi yêu cầu tiếp theo Then X bị đăng xuất (negative) — (AccountIntegrationTest::lockedAccountIsLoggedOutOnNextRequest; access.test.tsx::goes back to the login page …)
- [x] AC6 — Given email đã dùng cho tài khoản khác When tôi tạo tài khoản với email đó Then hệ thống báo trùng email (negative) — (AccountIntegrationTest::duplicateEmailIsRejected)
- [x] AC7 — Given HR có quyền "Người dùng & phân quyền" nhưng không có quyền "Lương" When HR tạo vai trò có quyền "Lương" hoặc phạm vi "tập đoàn" Then hệ thống từ chối 403 (không leo thang quyền, negative) — (AccessIntegrationTest::nonAdminCannotGrantMoreThanTheyHave)
- [x] AC8 — Given người dùng không phải quản trị và không có quyền "Người dùng & phân quyền" When gọi API vai trò hoặc tài khoản Then 403 (negative) — (AccessIntegrationTest::usersWithoutUserAdminPermissionAreForbidden)
- [x] AC9 — Given công ty tạo trước task này (chưa có vai trò) hoặc công ty vừa tạo When ứng dụng khởi động / công ty được tạo Then công ty có đủ 4 vai trò mẫu với quyền mặc định (Quản trị và HR có quyền xem dữ liệu nhạy cảm) — (AccessIntegrationTest::everyCompanyGetsTheFourTemplateRoles)

## Out of scope
- Danh sách nhân sự lọc theo phạm vi, liên kết tài khoản ↔ nhân viên, phạm vi "bản thân" áp lên dữ liệu nhân viên → TASK-017 (Q2).
- Đổi mật khẩu, quên mật khẩu, quản lý phiên, khoá tự động khi nghỉ việc → TASK-023. Dùng quyền mới để khoá các API nghiệp vụ khác
  (tổ chức vẫn chỉ quản trị hệ thống như TASK-013) → mỗi task nghiệp vụ tự áp quyền của nhóm mình.
- Token API JWT (ADR-0013, giai đoạn 2). Mẫu email đa ngôn ngữ (chỉ tiếng Việt).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**Dữ liệu (migration `V202612101500__iam_roles.sql`, module `identity`)**
- `iam_role` (id, group_id, company_id, name, scope `SELF|UNIT|COMPANY|GROUP`, view_sensitive, template_code null, audit, version;
  unique `(company_id, lower(name))`) · `iam_role_permission` (role_id, feature, action; PK cả ba) ·
  `iam_role_assignment` (id, account_id, role_id, company_id, unit_id null; unit_id bắt buộc khi phạm vi UNIT) ·
  `iam_one_time_token` (id, account_id, purpose `INVITE`, token_hash, expires_at, used_at). RLS công ty (`app_company_visible`) cho
  role/assignment như `org_unit`; grants cho `hrm_app`. Bảng `event_publication` của Spring Modulith (DDL theo schema của bản 2.2).
- Danh mục quyền là enum trong code: nhóm `ORGANIZATION, EMPLOYEES, REQUESTS, ATTENDANCE, TIMESHEETS, PAYROLL, DOCUMENTS,
  ANNOUNCEMENTS, REPORTS, USERS` × hành động `VIEW, CREATE, UPDATE, DELETE, APPROVE`; authority dạng `EMPLOYEES:VIEW`,
  cờ `SENSITIVE:VIEW`. 4 mẫu: Quản trị (mọi quyền, nhạy cảm, phạm vi công ty), HR (nhân sự/chấm công/bảng công/lương/giấy tờ/
  thông báo/báo cáo đủ quyền, đơn xem+duyệt, tổ chức xem, nhạy cảm, công ty), Quản lý (xem nhân sự/chấm công/bảng công/báo cáo,
  đơn xem+duyệt, đơn vị), Nhân viên (đơn xem+tạo, chấm công xem+tạo, giấy tờ/thông báo xem, bản thân).

**Quyền và phạm vi mỗi request (AC2, AC5)**
- `AccessService.load(accountId)` (cache `iam-access`, xoá toàn bộ khi đổi vai trò/gán/khoá): trạng thái tài khoản, quản trị hệ thống,
  hợp các authority, và `DataScope` = theo từng công ty: cả công ty · tập đơn vị (đơn vị gốc + con, qua
  `OrganizationFacade.unitSubtree(unitId)` mới) · bản thân; phạm vi GROUP → mọi công ty.
- `AccountAccessFilter` (sau SecurityContext): tài khoản không còn ACTIVE → huỷ phiên + 401 (AC5); ngược lại đặt Authentication của
  request với authority mới (không ghi vào phiên). `SessionTenantResolver` dùng `DataScope` → `TenantContext.companies(...)`.
  `DataScope` (shared/tenant) để TASK-017 lọc nhân viên.

**API (contract-first, `docs/api/openapi.yaml`)**
- Vai trò: `GET/POST /companies/{companyId}/roles`, `PUT/DELETE /roles/{id}` (PUT cần `version`; DELETE đang gán → 409 + `accounts`).
  Nhân bản = giao diện điền sẵn form tạo từ vai trò nguồn (không cần endpoint).
- Tài khoản: `GET/POST /accounts`, `PUT /accounts/{id}/assignments`, `POST /accounts/{id}/lock|unlock|invitation`.
  Công khai: `POST /auth/activate {token, password}`. `GET /auth/me` thêm `permissions`.
- Quyền: `hasRole('SYSTEM_ADMIN') or hasAuthority('USERS:…')`; kiểm leo thang trong service (AC7).

**Email (Q4)**: `AccountInvited(accountId, email, token)` phát trong giao dịch tạo/gửi lại → `@ApplicationModuleListener`
`InvitationMailer` gửi `SimpleMailMessage` (tiếng Việt, link `${APP_PUBLIC_URL}/kich-hoat?token=…`); outbox thử lại khi khởi động
(`republish-outstanding-events-on-restart`). Token thô chỉ có trong sự kiện (cần để gửi) — bản ghi sự kiện bị xoá sau khi hoàn tất
(`completion-mode: delete`) để DB không giữ token dùng được.

**Vai trò mẫu (AC9)**: `CompanyService.create` phát `CompanyCreated` (sự kiện module organization) → identity tạo 4 mẫu trong cùng
giao dịch (`@EventListener` đồng bộ); `ApplicationRunner` bổ sung cho công ty cũ chưa có vai trò.

**Frontend** (`features/access`): trang "Vai trò" (chọn công ty, bảng vai trò, form ma trận nhóm × hành động + phạm vi + nhạy cảm,
Nhân bản, Xoá báo người đang dùng), trang "Người dùng" (bảng email/vai trò/trạng thái, tạo + gán nhiều vai trò kèm công ty/đơn vị,
Khoá/Mở khoá/Gửi lại lời mời), trang công khai `/kich-hoat`. Menu hiện theo `permissions`. Client 401 → về trang đăng nhập.

**Runtime/docs**: `.env*.example` thêm `MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD, MAIL_FROM, APP_PUBLIC_URL`; dev trỏ Mailpit.
README, `docs/ba/RTM.md` (FR-11, FR-12 một phần), `docs/GLOSSARY.md` (phạm vi dữ liệu). TASK-017 nhận thêm AC lọc theo phạm vi +
liên kết tài khoản ↔ nhân viên.

**Dependencies mới (lý do)**: `spring-boot-starter-mail` (gửi SMTP, không có sẵn); `spring-modulith-starter-jpa` (bảng outbox
`event_publication` của ADR-0005 — đã có Modulith core, chỉ thêm phần lưu sự kiện).

### Alternatives considered
- Tính quyền một lần lúc đăng nhập (lưu trong phiên) + xoá phiên khi khoá bằng index theo principal của Spring Session: ít truy vấn hơn
  nhưng đổi vai trò phải đăng nhập lại, và cần bật repository có index. Chọn tính lại mỗi request từ cache: khoá và đổi quyền có hiệu
  lực ngay, ~100 người nên chi phí nhỏ.
- Gửi email trực tiếp sau commit (không outbox): ít code nhưng mất email khi app chết giữa chừng — người dùng chọn outbox (Q4).
- Vai trò chung tập đoàn: đơn giản hơn nhưng trái US-08 (Q1).
- Ma trận quyền theo loại đơn/bản ghi: BR-02 loại trừ (Q5).

### Touches
- Backend `identity` (entity/repository/service/controller/dto/filter/mail, `SecurityConfig`, `SessionTenantResolver`, `LoginService`/
  `MeResponse`), `organization` (`OrganizationFacade.unitSubtree`, sự kiện `CompanyCreated`), `shared/tenant` (`DataScope`),
  `shared/cache` (`iam-access`), migration mới, `application.yml` (mail, modulith events), `pom.xml` (2 deps).
- Frontend: `features/access` (mới), `features/identity` (me.permissions, 401), `app/MainNav`, routes, i18n, client sinh lại.
- `docs/api/openapi.yaml`, `.env.example` + `compose/.env.*.example`, `compose/compose.dev.yaml` (backend → Mailpit), README, RTM,
  GLOSSARY, `.agent/tasks/TASK-017-*.md` (AC thêm).

### Risks
- Mỗi request thêm một lần đọc cache (miss → ~3 truy vấn): đo bằng test hiện có; cache Redis tắt được (ADR-0011).
- Người không phải quản trị trước đây không thấy công ty nào; sau task này thấy theo vai trò — đúng ý đồ, kiểm bằng test rò rỉ chéo
  công ty (RLS) cho bảng vai trò/gán.
- Sự kiện outbox giữ token thô tới khi gửi xong → xoá bản ghi khi hoàn tất; token hết hạn 72 giờ.
- Kích thước: ước ~1.900–2.300 dòng (backend ~1.100 + test ~450, frontend ~650, OpenAPI ~300) — có thể vượt ngân sách 2.000;
  nếu vượt sẽ dừng và hỏi (hoặc tách phần tài khoản/email thành task riêng ngay từ đầu nếu người dùng muốn).
- Rollback: `kit-task rollback`; migration chỉ thêm bảng/cột.

### Slices
1. Migration + vai trò (CRUD, mẫu, kiểm leo thang) + API + test IT (AC1, AC3, AC7, AC8, AC9). Checkpoint.
2. Quyền & phạm vi mỗi request (`AccessService`, filter, `DataScope`, tenant resolver, `/auth/me`) + test (AC2, AC5). Checkpoint.
3. Tài khoản + token kích hoạt + outbox email + `/auth/activate` + test (AC4, AC6). Checkpoint.
4. Frontend 3 trang + menu + test; docs, env. Checkpoint, verify, review, finish.

## 4. Test plan
<!-- Link docs/qa/TASK-015.md (create: .agent/scripts/kit-new testplan TASK-015) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-015.md — TC-01…TC-18.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1–4 = Slice 1–4.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Hành vi:** vai trò theo công ty (4 vai trò mẫu tự tạo cho công ty mới và bổ sung khi khởi động), CRUD vai trò có kiểm version,
chống leo thang quyền, xoá vai trò đang gán → 409 kèm email người giữ. Quyền + phạm vi dữ liệu tính lại mỗi request (cache Redis
`role-permissions`, xoá khi đổi vai trò/gán/khoá) → khoá tài khoản có hiệu lực ở request kế tiếp; `/auth/me` trả `permissions` + `scope`;
`SessionTenantResolver` dùng phạm vi (người không phải quản trị thấy đúng các công ty được gán). Tài khoản: tạo (PENDING) + gán vai trò
(vai trò UNIT bắt buộc đơn vị của công ty đó), đổi vai trò, khoá/mở khoá, gửi lại lời mời; token kích hoạt 32 byte, lưu SHA-256, 72 giờ,
một lần; email qua outbox Spring Modulith (`event_publication`), gửi lại khi khởi động và mỗi 5 phút. Giao diện: trang Vai trò (ma trận
quyền, phạm vi, nhạy cảm, Nhân bản), Tài khoản, `/kich-hoat`; menu theo quyền; 401 ở bất kỳ API nào → về trang đăng nhập.
**Kiểm chứng:** `cd backend && mvn -B -o verify` (41 IT + unit, xanh), `cd frontend && npx vitest run` (30, xanh),
`kit-run format_check lint typecheck arch` OK, Spectral OK. Docs: `docs/api/openapi.yaml` (access, accounts, activate, me), README
(vai trò/tài khoản, biến SMTP), `.env.example` (`SMTP_AUTH`, `SMTP_STARTTLS`, `APP_PUBLIC_URL`), `compose.yaml` (SMTP → Mailpit mặc định),
`docs/ba/RTM.md` (FR-11, FR-12), `docs/qa/TASK-015.md` (TC-01…TC-18). Phần chuyển đi: TASK-017 AC7/AC8 (lọc nhân sự theo phạm vi,
liên kết tài khoản ↔ nhân viên); quên mật khẩu → TASK-023.
**Sau review (code-reviewer):** quyền quản lý người dùng và chống leo thang giờ tính **theo từng công ty** (quyền + phạm vi của
người gọi trong công ty đó; vai trò UNIT chỉ gán tại đơn vị người gọi với tới; không sửa vai trò/tài khoản của chính mình; khoá/mở
khoá/đổi vai trò/gửi lại lời mời chỉ khi mọi vai trò của tài khoản đích, ở mọi công ty, nằm trong quyền người gọi); sự kiện mời chỉ
mang `accountId`, token sinh trong listener (outbox không giữ token), thử lại tối đa 24 lần; trạng thái tài khoản đọc không qua cache
mỗi request; đổi cây đơn vị xoá cache quyền; không đổi phạm vi của vai trò đang gán; token bị bỏ khỏi URL trang kích hoạt.
**Còn lại (ghi nhận):** đổi quyền của vai trò có thể chậm tới 15 phút nếu một request đọc cache đúng lúc commit (khoá tài khoản thì
không bị ảnh hưởng); người không phải quản trị chưa thêm được tài khoản đã có (của công ty khác) vào công ty mình → cần quyết định ở
task sau (TASK-023).
**Kích thước:** vượt ngân sách M (2000) — người dùng yêu cầu giữ trong một task vì cùng một khái niệm của module identity (2026-12-10).

## Risks / rollback notes

## Progress log
- 2026-12-10 17:15 — finished, PR to develop
- 2026-12-10 17:13 — checkpoint cp-8: test plan references resolve
- 2026-12-10 17:06 — Review: BLOCKER 1 fixed · MAJOR 3 fixed · MINOR 4: 3 fixed, 1 → TASK-023 — by code-reviewer [code 686966517e70]
- 2026-12-10 17:06 — checkpoint cp-7: review fixes: per-company rights, no token in outbox
- 2026-12-10 16:53 — checkpoint cp-6: outbox retry via FailedEventPublications
- 2026-12-10 16:52 — checkpoint cp-5: docs, outbox retry every 5 min
- 2026-12-10 16:49 — checkpoint cp-4: slice 4: roles, accounts, activation pages; 401 to login
- 2026-12-10 16:40 — checkpoint cp-3: slice 3: accounts, activation e-mail via outbox, lock
- 2026-12-10 16:40 — checkpoint cp-3: slice 3: accounts, activation e-mail via outbox, lock
- 2026-12-10 16:40 — checkpoint cp-3: slice 3: accounts, activation e-mail via outbox, lock
- 2026-12-10 16:28 — checkpoint cp-2: quyền và phạm vi mỗi request, /auth/me, chống leo thang + test
- 2026-12-10 16:28 — checkpoint cp-2: quyền + phạm vi dữ liệu mỗi request, /auth/me, chống leo thang + test
- 2026-12-10 15:45 — checkpoint cp-1: vai trò: bảng, mẫu, CRUD, chống leo thang, API + IT
- 2026-12-10 15:34 — Plan approved by Tùng Nguyễn 
- 2026-12-10 14:58 — started on feature/TASK-015-vai-tro-quyen-va-pham-vi-du-lieu-tai-kho (base: develop @ aad8bd9)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
- 2026-12-10: plan approved. Làm theo §3 Slices 1→4; mỗi slice checkpoint. Mẫu code: organization (CompanyService/UnitService,
  StaleEdits, controller, IT `OrganizationApiIntegrationTest` + `IntegrationTestSupport`/`ApiClient`), RLS như `org_unit` trong
  `V202612100900__organization.sql`. Backend build: `mvn -B -o verify` (không có mvnw). Lệnh shell có chuỗi giống tên file khoá/biến
  môi trường bị hook chặn → sửa bằng Write/Edit. Commit subject ≤ 100 ký tự.
