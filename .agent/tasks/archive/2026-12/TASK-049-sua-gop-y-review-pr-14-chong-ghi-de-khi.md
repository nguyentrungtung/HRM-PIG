---
id: TASK-049
title: Sửa góp ý review PR #14 + chống ghi đè khi sửa bằng form cũ (version)
status: done
type: bugfix
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: bugfix/TASK-049-sua-gop-y-review-pr-14-chong-ghi-de-khi
worktree:
issue:
created: 2026-12-10
plan_approved: Tùng Nguyễn  2026-12-10 13:29
started: 2026-12-10
done: 2026-12-10
---
# TASK-049 — Sửa góp ý review PR #14 + chống ghi đè khi sửa bằng form cũ (version)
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
Source: góp ý CodeRabbit trên PR #14 (TASK-013, đã merge 2026-12-10); người dùng yêu cầu "tiếp tục" sau khi merge (2026-12-10).
Sửa các lỗi review chỉ ra mà TASK-013 để lại. Đã đọc code (develop @ 440331c):
- `UnitService.update` / `CompanyService.update` nạp bản mới nhất rồi ghi đè: `UnitRequest`/`CompanyRequest` không mang `version`,
  nên form cũ ghi đè thay đổi của người khác mà vẫn 200. `@Version` chỉ bắt hai giao dịch chồng nhau. TASK-013 §2 đã hứa 409.
- `compose.yaml`: `APP_DB_PASSWORD: ${APP_DB_PASSWORD:-app-db-local-only}` — staging/prod quên đặt biến thì dùng mật khẩu dev
  (overlay prod không ghi đè). `APP_DB_USER` cấu hình được nhưng migration chỉ tạo role `hrm_app`.
- `frontend/.../api/errors.ts` đọc `error.properties` — lỗi mạng (`TypeError`) làm vỡ lúc render. `CompaniesPage`/`OrgTreePage`
  hiển thị "trống" khi truy vấn lỗi (react.md yêu cầu trạng thái lỗi). Hộp "Thêm" dùng `selected` lúc gửi: cha bị xoá giữa chừng
  → tạo ở cấp cao nhất. Header `AppLayout` cao cố định `h-14`, không wrap → tràn ở 360px.
- `GroupService.run`: kiểm tra-rồi-chèn; hai instance khởi động cùng lúc trên DB trống → một instance lỗi unique.
- `AuthIntegrationTest` tự tạo admin trong `@BeforeEach` → `seedsAdminOnceWithArgon2Hash` không còn kiểm được `AdminSeeder`.
- `docs/qa/TASK-013.md`: lệnh chạy `kit-run test` (= `mvn test`, bỏ qua `*IntegrationTest`); TC-09 ghi path theo mã thay vì id và
  test không kiểm path nhánh con; TC-10 nhắc hàm `rebase` không tồn tại. `docs/ba/RTM.md` FR-02 ghi done dù bộ đếm nhân viên chờ TASK-017.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — không đổi: chỉ quản trị hệ thống (TASK-013 Q3)
- [x] Data & validation — `PUT /companies/{id}` và `PUT /units/{id}` bắt buộc có `version` (số nguyên ≥ 0) → thiếu: 400; tạo mới bỏ qua `version`
- [x] Edge cases — form cũ (version khác bản hiện tại) → 409, không ghi gì; hai giao dịch chồng nhau → vẫn 409 nhờ `@Version`; cha bị xoá khi hộp thêm đang mở → 422; hai instance khởi động cùng lúc → đều khởi động, chỉ một tập đoàn
- [x] Errors — version cũ → 409 `COMMON_CONFLICT` (như lỗi khoá lạc quan hiện có), giao diện: "Dữ liệu đã được người khác thay đổi. Vui lòng tải lại." và tải lại dữ liệu; lỗi mạng → thông báo chung, không vỡ trang; truy vấn danh sách lỗi → thông báo + nút "Thử lại"
- [x] Numbers — n/a: không đổi khối lượng
- [x] State — n/a: không có trạng thái mới
- [x] Integrations — biên dịch lại client từ OpenAPI (thêm `version` vào request)
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Version cũ trả mã lỗi gì? | dùng lại `COMMON_CONFLICT` (409) — cùng nghĩa "có người sửa đồng thời" với lỗi khoá lạc quan đã có; không thêm mã mới. Người dùng duyệt cùng plan | agent đề xuất / 2026-12-10 |
| Q2 | Thiếu `APP_DB_PASSWORD` ở staging/prod xử lý thế nào? | Không dùng mặc định trong `compose.yaml`; chỉ overlay dev có mặc định `app-db-local-only`. Thiếu ở staging/prod → mật khẩu rỗng → PostgreSQL xoá mật khẩu `hrm_app` → backend không kết nối được và dừng ngay (fail-closed), không lặng lẽ dùng mật khẩu dev | agent đề xuất / 2026-12-10 |
| Q3 | Skill `kit-plan` §3 còn hướng dẫn tạo OpenSpec change (trái ADR-0019)? | Không sửa ở task này: skill là playbook của kit; đề xuất riêng, người dùng quyết | agent / 2026-12-10 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given hai quản trị cùng mở đơn vị "Kế toán" (version 0), A đã lưu tên mới When B lưu form cũ (version 0) Then API trả 409 `COMMON_CONFLICT` và dữ liệu của A giữ nguyên (negative) — test: TC-01 staleUnitFormIsRejected, TC-08 sends the version and reports a conflict
- [x] AC2 — Given công ty đã được người khác sửa When gửi `PUT /companies/{id}` với version cũ Then 409 và không ghi; với version đúng Then 200 và version tăng — test: TC-02 staleCompanyFormIsRejected, TC-13 closes a stale company form and reports the conflict
- [x] AC3 — Given gọi `PUT /units/{id}` hoặc `PUT /companies/{id}` When thiếu `version` Then 400 `COMMON_VALIDATION_FAILED` (negative) — test: TC-03 updateWithoutVersionIsRejected
- [x] AC4 — Given profile staging/prod không đặt `APP_DB_PASSWORD` When dựng cấu hình compose Then backend nhận mật khẩu rỗng (không phải `app-db-local-only`); dev không đặt thì vẫn có mặc định local; `APP_DB_USER` không còn cấu hình được (luôn `hrm_app`) — test: TC-04 thủ công, xem §7
- [x] AC5 — Given lưu công ty/đơn vị When mạng lỗi (fetch ném `TypeError`) Then trang hiện thông báo lỗi chung, không vỡ (negative) — test: TC-05 shows a generic message on network failure
- [x] AC6 — Given `GET /companies` hoặc `GET …/units` lỗi When mở trang Công ty / Cơ cấu tổ chức Then hiện thông báo lỗi + nút "Thử lại" thay vì "chưa có …"; bấm Thử lại thì gọi lại — test: TC-06 shows load error with retry
- [x] AC7 — Given hộp "Thêm đơn vị dưới Hà Nội" đang mở When Hà Nội bị xoá rồi danh sách tải lại và tôi bấm Lưu Then request vẫn gửi `parentId` = Hà Nội (backend trả 422), không tạo đơn vị cấp cao nhất — test: TC-07 keeps the parent chosen when the dialog opened
- [x] AC8 — Given DB trống When hai instance cùng tạo tập đoàn khi khởi động Then cả hai chạy xong không lỗi và chỉ có một tập đoàn — test: TC-09 groupCreationIsIdempotentUnderConcurrency, TC-14 GroupServiceTest
- [x] AC9 — Given chưa có tài khoản nào When `AdminSeeder` chạy hai lần Then tạo đúng một tài khoản quản trị hệ thống, mật khẩu băm Argon2id (test không phụ thuộc fixture của test đăng nhập) — test: TC-10 AdminSeederTest::seedsOneSystemAdminOnce
- [x] AC10 — Given quản trị hệ thống trên màn hình rộng 360px When xem header Then header xuống dòng, không cuộn ngang, nút Đăng xuất nhìn thấy được — test: TC-12 thủ công (người dùng kiểm DevTools 360px, 2026-12-10: ổn)

## Out of scope
- Mật khẩu mặc định `POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-app-local-only}` trong `compose.yaml` (cùng loại lỗi, có từ trước TASK-013) → đề xuất task riêng vì đổi cả dịch vụ postgres.
- Sửa skill `kit-plan` (Q3). Kiểm `version` cho thao tác chuyển nhánh (đã khoá dòng công ty, TASK-013).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**Backend**
- `CompanyRequest`, `UnitRequest`: thêm `Long version` (bỏ qua khi tạo). Service `update`: thiếu → `BusinessException(VALIDATION_FAILED)`
  (400); khác `entity.getVersion()` → `BusinessException(CONFLICT, "Modified by someone else")` (409) trước khi đổi gì. `@Version` giữ nguyên.
- `GroupService.run`: `GroupRepository.insertIfAbsent(id, code, name, now)` native `insert … on conflict do nothing` (theo
  `uq_org_group_code`) thay cho kiểm-rồi-chèn.
- `application.yml`: `spring.datasource.username: hrm_app` (cố định); bỏ `APP_DB_USER`.
- `AdminSeederTest` (unit, repository giả trong bộ nhớ) thay `seedsAdminOnceWithArgon2Hash` trong test tích hợp.
- `OrganizationApiIntegrationTest`: kiểm `unit_path` của nhánh con sau khi chuyển (đọc bằng user chủ DB).

**Runtime**: `compose.yaml` `APP_DB_PASSWORD: ${APP_DB_PASSWORD:-}` (không mặc định), bỏ `APP_DB_USER`; `compose/compose.dev.yaml`
thêm `environment: APP_DB_PASSWORD: ${APP_DB_PASSWORD:-app-db-local-only}`. Cập nhật `.env*.example`, README.

**Frontend**
- `errors.ts`: nhận `Error`; không phải `ApiError` → thông báo chung. `COMMON_CONFLICT` → "Dữ liệu đã được người khác thay đổi…";
  khi 409 thì làm mới danh sách.
- Form sửa công ty/đơn vị gửi `version` (Form.Item ẩn). Hộp thêm nhận `parentId` cố định lúc mở.
- `QueryError` (component trong feature): thông báo + nút Thử lại (`refetch`); dùng cho danh sách công ty và cây đơn vị.
- `AppLayout`: header `flex-wrap`, `min-h-14` thay `h-14`, email được xuống dòng.

**API**: OpenAPI thêm `version` vào `CompanyRequest`/`UnitRequest` (bắt buộc với PUT — ghi trong mô tả), 409 cho hai PUT; sinh lại client.
**Docs**: sửa `docs/qa/TASK-013.md` (lệnh `kit-run coverage`/`mvn verify`, TC-09, TC-10), `docs/ba/RTM.md` FR-02 (chờ TASK-017).

### Alternatives considered
- Header `If-Match` + ETag thay vì `version` trong body: chuẩn HTTP hơn nhưng phải thêm xử lý header cả hai phía và CORS/CSRF;
  `version` trong body đơn giản, đã có trong response. Chọn body.
- Bắt `:?` (bắt buộc) trong `compose.yaml`: báo lỗi sớm hơn nhưng làm hỏng `kit-run up` dev hiện tại của người dùng (chưa có biến);
  chọn mặc định chỉ ở overlay dev + fail-closed ở staging/prod.
- Khoá advisory PostgreSQL khi tạo tập đoàn: đúng nhưng nhiều code hơn `on conflict do nothing`.

### Touches
- Backend: `organization` (dto, CompanyService, UnitService, GroupService, GroupRepository), `identity` test, `application.yml`.
- Frontend: `features/organization` (errors, dialogs, pages, QueryError), `shared/ui/AppLayout`, i18n, schema sinh lại.
- `docs/api/openapi.yaml`, `compose.yaml`, `compose/compose.dev.yaml`, `.env.example`, `compose/.env.*.example`, README, QA/RTM.

### Risks
- Client cũ (không gửi `version`) bị 400 — chỉ có frontend của chính hệ thống, cập nhật cùng PR.
- Môi trường staging/prod hiện chưa có `APP_DB_PASSWORD` sẽ không khởi động được — đúng ý đồ; README ghi rõ.
- Rollback: `kit-task rollback`; không có migration mới.

### Slices
1. Backend version + group insert + seeder test + path assertion (test đỏ → xanh), OpenAPI. Checkpoint.
2. Runtime compose/env + docs. Checkpoint.
3. Frontend lỗi/Thử lại/version/hộp thêm/header + test. Checkpoint, verify, review, finish.

## 4. Test plan
<!-- Link docs/qa/TASK-049.md (create: .agent/scripts/kit-new testplan TASK-049) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-049.md — TC-01…TC-14.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1–3 = Slice 1–3.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Thay đổi**
- Chống ghi đè: `PUT /companies/{id}`, `PUT /units/{id}` bắt buộc `version`; thiếu → 400, khác bản hiện tại → 409 `COMMON_CONFLICT`
  (`StaleEdits.check`, gọi đầu `CompanyService.update` / `UnitService.update`). Form sửa gửi `version` (Form.Item ẩn); 409 → thông báo
  "Dữ liệu đã được người khác thay đổi…": hộp sửa đóng lại (form cũ không bao giờ lưu được), thông báo hiện trên trang và danh sách được tải lại (`onSettled`).
- `GroupService.run` → `GroupRepository.insertIfAbsent` (`insert … on conflict do nothing`): hai instance khởi động cùng lúc không lỗi.
- User DB ứng dụng cố định `hrm_app`; `compose.yaml` không còn mật khẩu mặc định, chỉ overlay dev có `app-db-local-only`.
- Frontend: lỗi mạng → thông báo chung; danh sách lỗi → `QueryError` + "Thử lại"; hộp thêm giữ cha đã chọn lúc mở (cha bị xoá → 422
  với thông báo "Đơn vị cha không hợp lệ…", câu chữ sửa cho đúng cả trường hợp tạo); header `AppLayout` xuống dòng ở màn hẹp.
- Test: `AdminSeederTest` (unit) thay test seeder trong `AuthIntegrationTest`; IT path nhánh con, form cũ, thiếu version, tạo tập đoàn đồng thời.

**Kiểm chứng**
- `cd backend && mvn -B verify`: 27 unit + 25 IT xanh. `cd frontend && npx vitest run`: 26 test xanh.
  `kit-run format_check lint typecheck arch`: OK.
- TC-04 (thủ công): `docker compose --env-file /dev/null -f compose.yaml -f compose/compose.<env>.yaml config` → prod/staging
  `APP_DB_PASSWORD: ""`, không có `APP_DB_USER`; dev `app-db-local-only`.
- TC-12 / AC10 (header 360px): thủ công — người dùng kiểm bằng DevTools 360px ngày 2026-12-10: không cuộn ngang, nút Đăng xuất hiện.

**Docs**: `docs/api/openapi.yaml` (+ client sinh lại), README (APP_DB_PASSWORD), `docs/qa/TASK-013.md` (lệnh chạy, TC-09, TC-10),
`docs/ba/RTM.md` FR-02, `.env*.example`.

**Follow-up (đề xuất, người dùng quyết)**: gom sinh UUIDv7 ngoài entity (`GroupRepository.insertIfAbsent` dùng `UuidVersion7Strategy` nội bộ Hibernate) vào một helper `shared/` (review MINOR); mật khẩu mặc định `POSTGRES_PASSWORD` trong `compose.yaml`; skill `kit-plan` còn nhắc OpenSpec (ADR-0019).

## Risks / rollback notes
- Staging/prod chưa đặt `APP_DB_PASSWORD` sẽ không kết nối DB (fail-closed, cố ý). Dev: đặt `APP_DB_PASSWORD` trong `compose/.env.dev`
  hoặc dùng mặc định; sau khi đổi mật khẩu cần đăng nhập lại.
- Rollback: `kit-task rollback`; không có migration mới.

## Progress log
- 2026-12-10 13:44 — Review: BLOCKER 0 · MAJOR 1 fixed (save error not delayed by list refresh) · MINOR 1 skipped (field injection in IT: ArchUnit rule covers main code) — CodeRabbit PR #15 [code 3bd0b30b06c4]
- 2026-12-10 13:43 — checkpoint cp-5: CodeRabbit: lỗi lưu hiện ngay, tải lại danh sách chạy nền
- 2026-12-10 13:33 — finished, PR to develop
- 2026-12-10 13:29 — checkpoint cp-4: AC10 kiểm thủ công: header 360px
- 2026-12-10 13:29 — Plan approved by Tùng Nguyễn 
- 2026-12-10 13:28 — Review: BLOCKER 0 · MAJOR 0 · MINOR 3: 2 fixed (stale form closes on 409; AC8 test real concurrency + GroupServiceTest), 1 follow-up (UUIDv7 helper) · NIT 1 (AC10 manual) — by code-reviewer [code 575473400f5b]
- 2026-12-10 13:27 — checkpoint cp-3: review: form cũ đóng khi 409, test AC8 đồng thời thật
- 2026-12-10 13:21 — checkpoint cp-2: docs: QA, RTM, README, kết quả TASK-049
- 2026-12-10 13:20 — checkpoint cp-1: frontend: lỗi mạng, Thử lại, version, giữ cha + test
- 2026-12-10 11:31 — started on bugfix/TASK-049-sua-gop-y-review-pr-14-chong-ghi-de-khi (base: develop @ 440331c)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-10 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
