---
id: TASK-050
title: Seed dữ liệu mẫu cho môi trường dev
status: done
type: chore
priority: P2
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-017]
assignee:
branch: chore/TASK-050-seed-du-lieu-mau-cho-moi-truong-dev
worktree:
issue:
created: 2026-12-10
plan_approved: Tùng Nguyễn  2026-12-10 21:27
started: 2026-12-10
done: 2026-12-11
---
# TASK-050 — Seed dữ liệu mẫu cho môi trường dev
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
Môi trường dev chỉ có một tài khoản quản trị hệ thống và **không có công ty nào** (đo ngày 2026-12-10: `iam_account` 1 dòng,
`org_company` 0 dòng), nên mỗi lần dựng lại DB, dev/QA phải tự tạo công ty, đơn vị, vai trò, tài khoản và hồ sơ bằng tay trước khi
thử được tính năng. Cần một bộ seed dữ liệu mẫu, giống seeder/factory của Laravel, bật bằng cờ và chỉ dùng ở dev.
Source: yêu cầu của người dùng (Tùng Nguyễn, 2026-12-10, trong phiên chat), sau khi phải đặt lại mật khẩu admin dev bằng tay.

Đã đọc (branch TASK-017 @ ca56d4c):
- `AdminSeeder` (identity, `ApplicationRunner`): tạo quản trị hệ thống từ `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` khi chưa có tài
  khoản nào. Ngoài nó **chưa có cơ chế seed nào**.
- `CompanyService.create` lấy tập đoàn từ `CurrentTenant` và phát `CompanyCreated` → `RoleTemplateService.onCompanyCreated` tạo 4 vai
  trò mẫu (`RoleTemplate`: ADMIN "Quản trị" COMPANY, HR COMPANY, MANAGER "Quản lý" UNIT, EMPLOYEE "Nhân viên" SELF).
- `UnitService.create(companyId, UnitRequest)`: kiểm cha cùng công ty, mã duy nhất trong công ty, phát `UnitTreeChanged`.
- `AccountService.create` tạo tài khoản PENDING và gửi email kích hoạt; `RoleAssigner.assign` kiểm `RoleGuard` (quản trị hệ thống
  qua hết), vai trò UNIT bắt buộc có đơn vị của cùng công ty.
- `EmployeeService.create` (TASK-017, chưa merge): kiểm `EmployeeGuard`, sinh mã NV theo tiền tố công ty, mã hoá CCCD/MST/BHXH/STK
  (ADR-0013), ghi nhật ký (BR-20), liên kết tài khoản trùng email (`AccountLinker`).
- `CurrentTenant.runAs(TenantContext.wholeGroup(groupId), …)` là cách chuẩn để chạy việc hệ thống (javadoc ghi rõ "seeding, jobs").
- `.agent/rules/project/modules.md`: shared ← audit ← organization ← identity ← employee (DAG); module không đọc/ghi bảng của module
  khác, gọi chéo chỉ qua facade/sự kiện.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — không có người gọi: seeder chạy lúc khởi động, dưới danh nghĩa tài khoản quản trị hệ thống (do
  `AdminSeeder` tạo) và ngữ cảnh cả tập đoàn, đi qua đúng các service nên mọi kiểm quyền vẫn chạy. Chưa có quản trị hệ thống →
  không seed, ghi cảnh báo (Q1).
- [x] Data & validation — khối lượng "vừa" (Q2): 2 công ty, ~8 đơn vị 2–3 cấp, ~40 nhân viên có người phụ thuộc/học vấn, 4 tài khoản
  mỗi công ty (một cho mỗi vai trò mẫu). Dữ liệu đi qua service nên tuân BR-04/BR-07 (CCCD 12 số, SĐT 10 số bắt đầu 0…). Sinh tên
  tiếng Việt từ danh sách họ/đệm/tên viết sẵn, `Random` có seed cố định → mỗi lần chạy ra cùng bộ dữ liệu.
- [x] Edge cases — chạy lại: DB đã có công ty → bỏ qua toàn bộ (idempotent, Q4). Thiếu `APP_SEED_PASSWORD` hoặc độ dài ngoài 10–128
  → bỏ phần tài khoản, vẫn seed công ty/đơn vị/nhân viên, ghi cảnh báo (Q3). Lỗi giữa chừng → cả lần seed rollback (một transaction).
- [x] Errors — không có người dùng cuối; lỗi seed ghi log ERROR và **không** chặn ứng dụng khởi động (dev vẫn dùng được với DB trống).
- [x] Numbers — ~40 hồ sơ, mỗi hồ sơ một lần băm/mã hoá; mục tiêu seed < 15 giây khi khởi động dev (Argon2 chỉ băm 8 mật khẩu).
- [x] State — tài khoản mẫu ACTIVE (không đi qua email kích hoạt); hồ sơ nhân viên trạng thái đang làm việc.
- [x] Integrations — n/a: không gọi hệ thống ngoài; không gửi email (tài khoản tạo thẳng ACTIVE, không qua `Invitations`).
- [x] Scope — chỉ dev. Không có lệnh "fresh" xoá dữ liệu (xoá volume là việc của người); không seed dữ liệu module chưa có (đơn từ,
  chấm công, lương…) — mỗi module sau tự thêm bước seed của mình.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Seed bằng cách nào? | Seeder trong app: mỗi module có bước seed riêng trong `internal`, chạy theo thứ tự dưới quyền quản trị hệ thống, đi qua service (mã hoá, nhật ký, kiểm quyền giữ nguyên) | Tùng Nguyễn / 2026-12-10 |
| Q2 | Khối lượng dữ liệu? | Vừa: 2 công ty, ~8 đơn vị 2–3 cấp, ~40 nhân viên có người phụ thuộc/học vấn | Tùng Nguyễn / 2026-12-10 |
| Q3 | Mật khẩu tài khoản mẫu? | Biến `APP_SEED_PASSWORD` dùng chung cho mọi tài khoản mẫu (tên biến ghi vào `.env.example`); thiếu → bỏ phần tài khoản, cảnh báo | Tùng Nguyễn / 2026-12-10 |
| Q4 | Khi nào chạy? | Cờ `APP_SEED_DEMO=true`: lúc khởi động, cờ bật và DB chưa có công ty → seed; đã có → bỏ qua. Prod/staging không đặt cờ | Tùng Nguyễn / 2026-12-10 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given cờ seed bật, có quản trị hệ thống, DB chưa có công ty, mật khẩu seed hợp lệ When ứng dụng khởi động Then có 2 công ty
  (mỗi công ty có cây đơn vị 2–3 cấp và 4 vai trò mẫu), ~40 hồ sơ nhân viên có mã NV đúng tiền tố, và 8 tài khoản ACTIVE (Quản trị,
  HR, Quản lý gắn đơn vị, Nhân viên — mỗi công ty) đăng nhập được bằng `APP_SEED_PASSWORD`.
- [x] AC2 — Given đã seed như AC1 When đọc DB Then CCCD/STK/MST/BHXH của hồ sơ mẫu được mã hoá (không có bản rõ trong cột), mỗi
  lần tạo hồ sơ có một dòng nhật ký (BR-20), và hồ sơ trùng email với tài khoản mẫu được liên kết với tài khoản đó.
- [x] AC3 — Given DB đã có ít nhất một công ty When ứng dụng khởi động với `APP_SEED_DEMO=true` Then không tạo thêm dữ liệu nào
  (số công ty, đơn vị, tài khoản, hồ sơ giữ nguyên).
- [x] AC4 — Given `APP_SEED_DEMO` không đặt hoặc khác `true` When ứng dụng khởi động Then không bean seed nào chạy và DB giữ nguyên.
- [x] AC5 — Given `APP_SEED_DEMO=true` nhưng thiếu `APP_SEED_PASSWORD` (hoặc dài ngoài 10–128 ký tự) When ứng dụng khởi động Then
  công ty, đơn vị và hồ sơ vẫn được seed, không tạo tài khoản mẫu nào, log có cảnh báo nêu tên biến.
- [x] AC6 — Given `APP_SEED_DEMO=true` nhưng chưa có tài khoản quản trị hệ thống When ứng dụng khởi động Then không seed gì, log có
  cảnh báo, ứng dụng vẫn khởi động bình thường.
- [x] AC7 — Given một bước seed ném lỗi giữa chừng When ứng dụng khởi động Then mọi dữ liệu của lần seed đó bị rollback (DB không còn
  công ty nào), log ERROR, ứng dụng vẫn khởi động.

## Out of scope
- Lệnh "fresh" xoá và seed lại (như `migrate:fresh --seed`): xoá volume DB là việc của người (AGENTS.md §3).
- Seed cho module chưa có (đơn từ, chấm công, lương, tài liệu…): mỗi task của module đó thêm bước seed riêng theo cơ chế này.
- Seed ở staging/prod: không bao giờ; dữ liệu thật đi qua nhập Excel (TASK-021).
- Thư viện faker (Datafaker…): không thêm dependency, danh sách tên viết tay là đủ cho ~40 hồ sơ.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Giống seeder của Laravel, nhưng mỗi module tự seed dữ liệu của mình để giữ ranh giới Spring Modulith:
1. **`shared/devseed`** (API mở của shared): interface `DevSeedStep { int order(); void seed(DevSeedContext ctx); }` và
   `DevSeedContext`, một sổ tra cứu khoá → UUID mà các bước truyền cho nhau (vd. `company:PIG`, `unit:PIG/KD`). Không có dữ liệu
   nghiệp vụ trong shared.
2. **`DevSeedRunner`** (identity/internal/devseed, `ApplicationRunner`, `@ConditionalOnProperty(app.seed.demo=true)`, chạy sau
   `AdminSeeder` và `RoleTemplateService`):
   - tìm quản trị hệ thống; không có → cảnh báo, dừng (AC6);
   - `organization.companyIds()` khác rỗng → bỏ qua (AC3);
   - dựng `Authentication` của quản trị hệ thống giống phiên đăng nhập (dùng lại `AccessService.load`), đặt
     `TenantContext.wholeGroup`, mở **một** transaction rồi chạy mọi `DevSeedStep` theo `order()`;
   - lỗi → rollback, log ERROR, không ném ra ngoài (AC7); cuối cùng xoá SecurityContext.
   Runner đặt ở identity vì chỉ identity dựng được quyền của tài khoản; các bước được tiêm qua interface của shared nên không thêm
   mũi tên phụ thuộc nào.
3. **Bước organization** (order 10, `organization/internal/devseed/OrganizationDevSeed`): gọi `CompanyService.create` cho 2 công ty
   (PIG "Công ty Chăn nuôi PIG", tiền tố PIG; FEED "Công ty Thức ăn FEED", tiền tố FED). Sự kiện `CompanyCreated` tự tạo 4 vai trò mẫu.
   Sau đó gọi `UnitService.create` cho ~4 đơn vị mỗi công ty, 2–3 cấp (Chi nhánh → Phòng → Tổ), rồi ghi id vào context.
4. **Bước identity** (order 20, `identity/internal/devseed/IdentityDevSeed`): đọc `APP_SEED_PASSWORD`; thiếu hoặc sai độ dài →
   cảnh báo, bỏ qua (AC5). Nếu hợp lệ: mỗi công ty tạo 4 tài khoản ACTIVE (`admin.pig@hrm.local`, `hr.pig@…`, `quanly.pig@…`,
   `nhanvien.pig@…`, tương tự `.feed`), mật khẩu băm bằng `PasswordEncoder`, không gửi email kích hoạt. Gán vai trò mẫu qua
   `RoleAssigner.assign`, vai trò Quản lý gắn một phòng.
5. **Bước employee** (order 30, `employee/internal/devseed/EmployeeDevSeed`): `DemoPeople` sinh ~40 người bằng `Random(42)` (họ/đệm/tên
   tiếng Việt, CCCD 12 số không trùng, SĐT 0xxxxxxxxx, ngày sinh trước ngày vào làm, 0–2 người phụ thuộc, 1–2 học vấn), chia vào các
   đơn vị. Bốn người đầu mỗi công ty dùng email của tài khoản mẫu, để `AccountLinker` liên kết (AC2). Tạo qua `EmployeeService.create`:
   mã hoá, mã NV, nhật ký giữ nguyên.
6. **Cấu hình**: `app.seed.demo: ${APP_SEED_DEMO:false}`, `app.seed.password: ${APP_SEED_PASSWORD:}` trong `application.yml`;
   `compose.yaml` truyền hai biến (mặc định `false` / rỗng); `compose/.env.dev.example` đặt `APP_SEED_DEMO=true` và
   `APP_SEED_PASSWORD=`; staging/prod example đặt `APP_SEED_DEMO=false`; `.env.example` ghi tên biến. Người tự đặt giá trị trong
   `compose/.env.dev`.

### Alternatives considered
- **Script ngoài gọi REST API**: không đụng code backend, nhưng tài khoản mới phải kích hoạt qua link trong Mailpit, chậm và rườm rà.
  Người dùng chọn seeder trong app (Q1).
- **Một seeder duy nhất ở module mới `devseed`**: phải mở rộng facade của organization/identity/employee (tạo công ty, tạo tài khoản
  ACTIVE…) chỉ để phục vụ dev, làm phình API công khai. Mỗi module tự seed thì không phải lộ gì thêm.
- **Ghi thẳng SQL/Flyway `R__seed`**: bỏ qua mã hoá AES-GCM/HMAC, nhật ký và kiểm tra nghiệp vụ, và có nguy cơ chạy ở prod. Loại.
- **Thư viện Datafaker**: thêm dependency cho ~40 tên; danh sách viết tay đủ dùng và ra cùng dữ liệu mỗi lần chạy.

### Touches
- Mới: `shared/devseed/{DevSeedStep,DevSeedContext}.java`, `identity/internal/devseed/{DevSeedRunner,IdentityDevSeed}.java`,
  `organization/internal/devseed/OrganizationDevSeed.java`, `employee/internal/devseed/{EmployeeDevSeed,DemoPeople}.java`.
- Sửa: `backend/src/main/resources/application.yml` (`app.seed`), `compose.yaml`, `compose/.env.{dev,staging,prod}.example`,
  `.env.example`, `README.md` (mục "Dữ liệu mẫu dev"), `.agent/context/ARCHITECTURE.md` (một dòng về cơ chế seed).
- Không có migration, không đổi API/OpenAPI, không thêm dependency. Bảng được ghi (qua service): `org_company`, `org_unit`,
  `iam_role` (sự kiện), `iam_account`, `iam_role_assignment`, `emp_employee` (+ bảng con), `audit_log`.

### Risks
- **Chạy nhầm ở prod**: cờ mặc định `false` ở `application.yml` lẫn `compose.yaml`; staging/prod example đặt `false`. Test AC4 khoá
  hành vi này.
- **Mật khẩu yếu/chung cho tài khoản mẫu**: chỉ ở dev, giá trị nằm trong `compose/.env.dev` (không commit), không có mặc định trong code.
- **Service đổi chữ ký sau này làm seed hỏng**: seed chạy trong test tích hợp (AC1) nên CI bắt được ngay; lỗi lúc chạy không chặn khởi
  động (AC7).
- **Phụ thuộc TASK-017**: bước employee cần `EmployeeService`. Bắt đầu task này sau khi TASK-017 merge vào develop.
- **Rollback**: chỉ thêm code; tắt cờ là hết tác dụng. Dữ liệu đã seed ở dev bỏ đi bằng cách xoá volume (người làm).

### Slices
1. `DevSeedStep`/`DevSeedContext` + `DevSeedRunner` (cờ, cổng "đã có công ty", quản trị hệ thống, transaction, xử lý lỗi) với một bước
   giả trong test → AC3, AC4, AC6, AC7 xanh. Checkpoint.
2. Bước organization (2 công ty, cây đơn vị) → phần công ty/đơn vị/vai trò của AC1 xanh. Checkpoint.
3. Bước identity (tài khoản ACTIVE + gán vai trò, đọc `APP_SEED_PASSWORD`) → phần tài khoản của AC1 và AC5 xanh. Checkpoint.
4. Bước employee + `DemoPeople` → hồ sơ của AC1 và AC2 xanh. Checkpoint.
5. Cấu hình compose/env example, README, ARCHITECTURE; `kit-run up` với cờ bật để kiểm tay trên dev. Checkpoint.

## 4. Test plan
Chi tiết ở `docs/qa/TASK-050.md`. Test tích hợp `backend/src/test/java/vn/hrmpig/devseed/DevSeedIntegrationTest.java` (Testcontainers
qua `IntegrationTestSupport`) bật/tắt cờ bằng property của từng lớp test, cộng test đơn vị `DemoPeopleTest` cho bộ sinh dữ liệu
(đúng định dạng BR-07, CCCD không trùng, cùng seed ra cùng kết quả). `ModularityTest` phải còn xanh.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Test trước (đỏ: chưa biên dịch được): `DemoPeopleTest`, `DevSeedRunnerTest`, `IdentityDevSeedTest`, `DevSeedIntegrationTest`,
   `DevSeedDisabledIntegrationTest`.
2. `shared/devseed` (`DevSeedStep`, `DevSeedContext`), `DevSeedRunner` + `DevSeedProperties`, `IdentityDevSeed`,
   `OrganizationDevSeed`, `EmployeeDevSeed` + `DemoPeople`; `AccountRepository.findFirstBySystemAdminTrueOrderByCreatedAtAsc`;
   `AdminSeeder` có `@Order` để chạy trước runner. Xanh → checkpoint cp-1.
3. Cấu hình: `application.yml` (`app.seed`), `compose.yaml`, `compose/compose.dev.yaml` (dev mặc định bật cờ), env example, README,
   ARCHITECTURE.

Lệch so với plan (đã ghi trong §7): lớp seed nằm ở `internal/service/devseed/` (organization, employee) và `internal/service/`
(identity) thay vì `internal/devseed/`, vì `ArchitectureTest` chỉ cho controller/service dùng lớp service, và `RoleAssigner` chỉ
nhìn thấy được trong package của nó. Test identity nằm cùng package với runner (gọi `seed(List)` package-private). AC5/AC6 kiểm ở mức
unit vì DB test dùng chung luôn có quản trị hệ thống và dữ liệu của lớp test khác.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Hành vi:** khi `app.seed.demo=true` (dev mặc định bật qua `compose/compose.dev.yaml`), có quản trị hệ thống và DB chưa có công ty,
backend tạo một lần: 2 công ty (PIG, FEED), mỗi công ty 4 đơn vị (PIG 3 cấp, FEED 2 cấp) + 4 vai trò mẫu, 20 hồ sơ nhân viên tiếng
Việt (mã `PIG00001…`, `FED00001…`, có người phụ thuộc/học vấn, trường nhạy cảm mã hoá, nhật ký CREATE), và — khi `APP_SEED_PASSWORD`
dài 10–128 ký tự — 8 tài khoản ACTIVE (`admin|hr|quanly|nhanvien.<pig|feed>@hrm.local`) đã gán vai trò và liên kết hồ sơ. Một
transaction; lỗi → rollback, log ERROR, ứng dụng vẫn lên. Seed mất ~1,5 giây.

**Files:** mới — `shared/devseed/{DevSeedStep,DevSeedContext,DevSeedOnly,DevSeedEnabled,DevSeedValidation,package-info}.java`,
`identity/internal/service/{DevSeedRunner,DevSeedProperties,IdentityDevSeed}.java`,
`organization/internal/service/devseed/OrganizationDevSeed.java`, `employee/internal/service/devseed/{EmployeeDevSeed,DemoPeople}.java`;
sửa — `AccountRepository`, `AdminSeeder` (`@Order`), `application.yml`, `compose.yaml`, `compose/compose.dev.yaml`,
`compose/.env.{dev,staging,prod}.example`, `.env.example`. Không migration, không đổi API, không thêm dependency.

**Sau review (code-reviewer, 0 BLOCKER/MAJOR, 6 MINOR đã sửa):** chặn thứ hai `@DevSeedOnly`/`DevSeedEnabled` (cờ + cookie
không Secure; staging/prod từ chối, log ERROR); chỉ dùng quản trị hệ thống ACTIVE; lỗi đọc công ty/quyền lúc khởi động không làm
sập ứng dụng; transaction seed `REQUIRES_NEW`, `seed()` package-private; quản lý mẫu làm việc trong đơn vị mình quản lý
(`DevSeedContext.putManagedUnit`, đặt bởi bước organization); request seed được kiểm `@Valid` qua `DevSeedValidation`.

**Verified:** `mvn -B verify` xanh — 49 test unit + 68 test tích hợp, coverage đạt; `kit-run format_check lint typecheck arch` OK;
`ModularityTest` + `ArchitectureTest` xanh. Test mới: `DemoPeopleTest` (2), `DevSeedRunnerTest` (6), `IdentityDevSeedTest` (5), `DevSeedEnabledTest` (3),
`DevSeedIntegrationTest` (5), `DevSeedDisabledIntegrationTest` (1) — xem `docs/qa/TASK-050.md`.

**Docs:** README mục "Dữ liệu mẫu dev (TASK-050)"; `.agent/context/ARCHITECTURE.md` (Cross-cutting); `.env.example`.

## Risks / rollback notes

## Progress log
- 2026-12-11 09:35 — checkpoint cp-5: env parity for APP_SEED_PASSWORD, merge develop
- 2026-12-11 09:31 — checkpoint cp-5: merge develop (TASK-051) and add APP_SEED_PASSWORD to staging/prod env examples
- 2026-12-11 09:05 — checkpoint cp-4: handoff notes, STATE and daily after TASK-050
- 2026-12-11 08:49 — finished, PR to develop
- 2026-12-10 22:49 — checkpoint cp-3: fix review findings for demo seed
- 2026-12-10 22:37 — checkpoint cp-2: seed config, env examples and docs
- 2026-12-10 22:33 — checkpoint cp-1: backend demo seed steps and runner
- 2026-12-10 22:33 — checkpoint cp-1: seed steps for organization, identity and employee with runner, tests green
- 2026-12-10 21:27 — Plan approved by Tùng Nguyễn 
- 2026-12-10 21:25 — started on chore/TASK-050-seed-du-lieu-mau-cho-moi-truong-dev (base: develop @ ddfab07)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-10 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
- Xong: code + test (49 unit, 68 IT), review 6 MINOR đã sửa, PR #19 vào develop. Bước kế: người merge PR #19 khi CI xanh,
  rồi `kit-task merged TASK-050`.
- Đã kiểm trên DB dev (2026-12-11): 2 công ty, 8 đơn vị, 40 nhân viên (8 liên kết tài khoản), 8 tài khoản mẫu ACTIVE.
- Gotcha: seed chỉ chạy khi DB chưa có công ty và cần `APP_SEED_DEMO=true` + `APP_COOKIE_SECURE=false` + `APP_SEED_PASSWORD`
  (10–128 ký tự). Muốn seed lại phải xoá volume Postgres (người làm).
- Không còn câu hỏi mở.
