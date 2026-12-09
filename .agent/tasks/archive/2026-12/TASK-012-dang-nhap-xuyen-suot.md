---
id: TASK-012
title: Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh)
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-009, TASK-010, TASK-011, TASK-046]
assignee:
branch: feature/TASK-012-dang-nhap-xuyen-suot-walking-skeleton-ho
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 22:01
started: 2026-12-09
done: 2026-12-09
---
# TASK-012 — Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh)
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
Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh). Giai đoạn: P0 (docs/plan/ROADMAP.md). Ghi chú: Phiên Spring Session Redis, cookie HttpOnly, CSRF, Argon2id, khoá 15 phút (ADR-0004, ADR-0013, BR-39); tài khoản quản trị seed.

Source: US-10 (Đăng nhập, đăng xuất, quên mật khẩu, `docs/ba/stories/US-10-dang-nhap-dang-xuat-quen-mat-khau.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).
Hiện trạng (đọc 2026-12-09):
- Backend chưa có Spring Security, Spring Session, module `identity` (chỉ có `shared`); `/api/v1/health` mở công khai.
- `GlobalExceptionHandler` (TASK-046) chỉ ánh xạ `BusinessException`, lỗi validation và `Exception` → AccessDenied, Authentication,
  optimistic lock, vi phạm ràng buộc, `ConstraintViolationException` đang ra 500 (chuyển từ TASK-011 → AC5).
- Frontend có client openapi-fetch gửi `X-XSRF-TOKEN` từ cookie `XSRF-TOKEN` (TASK-011), chưa có trang đăng nhập/route bảo vệ.
- modules.md: module `identity` sở hữu `iam_account`; frontend `features/identity`. SOLUTION §7: luồng đăng nhập; ADR-0004 (phiên Redis,
  30 phút không hoạt động, khoá = xoá phiên), ADR-0013 (Argon2id m=19 MiB t=2 p=1, đổi session id khi đăng nhập, CSRF cookie-to-header).
- data-model (BA): TAI_KHOAN = email*, nhân viên, trạng thái* (chờ kích hoạt/hoạt động/khoá), số lần sai liên tiếp.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — mọi người dùng có tài khoản `active`; chưa đăng nhập → 401 cho API (trừ health, csrf, login), web chuyển `/dang-nhap`. Vai trò/quyền ở TASK-015
- [x] Data & validation — email (bắt buộc, ≤ 254, so khớp không phân biệt hoa thường, unique), mật khẩu (bắt buộc, ≤ 128 khi đăng nhập); mật khẩu seed theo BR-39 (10–128)
- [x] Edge cases — email không tồn tại: vẫn chạy băm giả để thời gian trả lời như nhau; đăng nhập đồng thời sai → khoá dòng tài khoản (`SELECT … FOR UPDATE`, SOLUTION §7b) để không mất lượt đếm (đổi từ "`@Version` + thử lại" khi làm: thử lại vẫn để lọt lượt)
- [x] Errors — 401 `IDENTITY_BAD_CREDENTIALS` "Email hoặc mật khẩu không đúng"; 401 `IDENTITY_ACCOUNT_LOCKED` "Tài khoản tạm khoá 15 phút"; 401 `COMMON_UNAUTHENTICATED`; 403 `COMMON_FORBIDDEN` (thiếu CSRF); tất cả là ProblemDetail
- [x] Numbers — 5 lần sai liên tiếp → khoá 15 phút; phiên hết hạn sau 30 phút không hoạt động (ADR-0004); băm Argon2id ~0,3–0,5 s
- [x] State — `iam_account.status`: `pending` → `active` (TASK-015) · `active` ↔ khoá tạm theo `locked_until` (tự mở, Q4) · `disabled` (TASK-015/023)
- [x] Integrations — web → nginx `/api` → backend → Postgres (tài khoản) + Redis (phiên). Redis chết → đăng nhập lỗi 500 chung (chưa có chế độ dự phòng)
- [x] Scope — xem Out of scope
- [x] Trang chủ "theo vai trò" — chưa có vai trò tới TASK-015 → mọi người vào cùng trang chủ `/`; TASK-015 điều hướng theo vai trò (Q5)

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Tài khoản quản trị đầu tiên tạo thế nào? | Từ biến môi trường: lần khởi động đầu, nếu chưa có tài khoản nào, tạo admin từ `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` | Tùng Nguyễn / 2026-12-09 |
| Q2 | "Quên mật khẩu" làm ở đâu? | Chuyển sang TASK-015 (cùng hạ tầng email + token một lần); TASK-012 hiện link nhưng chưa bật | Tùng Nguyễn / 2026-12-09 |
| Q3 | Playwright + axe (AC4) chạy ở đâu? | Chỉ chạy ở máy (`npm run e2e`), CI chưa chạy; ghi kết quả vào §7 | Tùng Nguyễn / 2026-12-09 |
| Q4 | Hết 15 phút khoá thì sao? | Tự mở, bộ đếm về 0; đăng nhập đúng cũng đặt lại bộ đếm | Tùng Nguyễn / 2026-12-09 |
| Q5 | AC1 "trang chủ theo vai trò" khi chưa có vai trò? | Đề xuất: cùng trang chủ `/`, điều hướng theo vai trò ở TASK-015 — người dùng duyệt cùng plan | agent đề xuất / 2026-12-09 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tài khoản đã kích hoạt When tôi nhập đúng email và mật khẩu Then tôi vào trang chủ theo vai trò
- [x] AC2 — Given tôi nhập sai mật khẩu When tôi bấm Đăng nhập Then hệ thống báo "Email hoặc mật khẩu không đúng" mà không cho biết email có tồn tại (negative)
- [x] AC4 — Given màn hình đăng nhập When chạy Playwright kèm quét axe Then không có vi phạm WCAG 2.1 AA (thay cho ESLint jsx-a11y, quyết định 2026-12-09 ở TASK-010)
- [x] AC3 — Given tôi đã nhập sai 5 lần liên tiếp When tôi thử lần thứ 6 trong 15 phút Then hệ thống báo tài khoản tạm khoá (negative)
- [x] AC5 — Given API có bảo mật When gọi thiếu phiên / không đủ quyền / sửa bản ghi đã đổi / vi phạm ràng buộc / tham số sai Then trả ProblemDetail 401 / 403 / 409 / 409 / 400 có `code` và `correlationId`, không lộ tên ràng buộc hay stack trace (negative; chuyển từ TASK-011 ngày 2026-12-09)
- [x] AC6 — Given tôi đã đăng nhập When tôi bấm Đăng xuất Then phiên bị huỷ và gọi API tiếp theo bị từ chối 401
- [x] AC7 — Given DB chưa có tài khoản và có `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD` When ứng dụng khởi động Then tạo đúng một tài khoản quản trị, mật khẩu băm Argon2id; lần khởi động sau không tạo thêm

## Out of scope
- Quên mật khẩu / đặt lại qua email → TASK-015 (Q2). Đổi mật khẩu, danh sách phiên, cảnh báo thiết bị lạ → TASK-023.
- Vai trò, quyền, phạm vi dữ liệu, điều hướng trang chủ theo vai trò → TASK-015. Gắn tài khoản với nhân viên → TASK-017.
- Kiểm mật khẩu phổ biến/đã lộ (BR-39) khi đặt mật khẩu → TASK-015/023 (đăng nhập không đặt mật khẩu; seed chỉ kiểm độ dài).
- Chạy Playwright trong CI (Q3). Giới hạn tần suất theo IP → để sau (khoá theo tài khoản đã chặn dò mật khẩu một tài khoản).

Chuyển từ TASK-011 (2026-12-09), làm cùng phần bảo mật web: nginx thêm `X-Content-Type-Options: nosniff` và CSP `frame-ancestors 'none'`;
backend đặt `server.forward-headers-strategy: framework` vì chạy sau nginx.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
**API (contract-first, `docs/api/openapi.yaml`)** — tag `identity`, tất cả lỗi là ProblemDetail:
- `GET /auth/csrf` → 204, đặt cookie `XSRF-TOKEN` (SPA gọi khi mở app) · `POST /auth/login` {email, password} → 204 + cookie `SESSION`
  (401 `IDENTITY_BAD_CREDENTIALS` | `IDENTITY_ACCOUNT_LOCKED`, 400 validation) · `POST /auth/logout` → 204 · `GET /auth/me` → 200
  `{id, email}` | 401. Bảo mật mặc định `sessionCookie`; `security: []` cho health, csrf, login. Sinh lại `schema.d.ts` (`kit-run apigen`).

**Backend — module `identity` (bố cục ADR-0010, modules.md)**
- Flyway `iam_account`: id uuid (v7), email varchar(254) + unique index `lower(email)`, password_hash, status (`pending|active|disabled`,
  check), failed_attempts int, locked_until timestamptz, cột audit + version (kế thừa `BaseEntity`).
- `internal/service/LoginService`: tìm theo email (không phân biệt hoa thường); không có → băm giả rồi lỗi chung (chống dò email theo
  thời gian); `locked_until > now` → `IDENTITY_ACCOUNT_LOCKED`; sai → tăng bộ đếm, lần thứ 5 đặt `locked_until = now + 15'`
  rồi trả lỗi; đúng → bộ đếm 0. Hết khoá: lần thử kế tiếp coi bộ đếm = 0 (Q4). Dùng `Clock` tiêm vào (backend.md).
- `internal/controller/AuthController`: login gọi `LoginService`, đổi session id (`request.changeSessionId()`, chống session fixation),
  lưu `SecurityContext` vào phiên; logout `session.invalidate()` + xoá context; me đọc principal.
- `internal/config/SecurityConfig`: `SecurityFilterChain` stateful; CSRF `CookieCsrfTokenRepository.withHttpOnlyFalse()` + handler SPA;
  permit `/api/v1/health`, `/api/v1/auth/csrf`, `/api/v1/auth/login`, `/actuator/health/**`; còn lại `authenticated()`;
  `AuthenticationEntryPoint` → 401 `COMMON_UNAUTHENTICATED`, `AccessDeniedHandler` → 403 `COMMON_FORBIDDEN` (ProblemDetail JSON, có
  correlationId); tắt formLogin/httpBasic. `PasswordEncoder` = `DelegatingPasswordEncoder` mặc định `{argon2}`
  (`Argon2PasswordEncoder(16, 32, 1, 19456, 2)` — ADR-0013).
- Spring Session Redis: namespace `hrm:session`, timeout 30m; cookie `SESSION` HttpOnly, SameSite=Lax, Secure theo `APP_COOKIE_SECURE`
  (mặc định true; dev local false vì chạy http). `server.forward-headers-strategy: framework` (sau nginx).
- `internal/service/AdminSeeder` (`ApplicationRunner`): nếu `iam_account` trống và có `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD`
  (10–128 ký tự, BR-39) → tạo 1 tài khoản `active`; thiếu biến → log WARN, không tạo. Không có mật khẩu mặc định trong code.
- `shared`: `CommonErrorCode.UNAUTHENTICATED` (401); `GlobalExceptionHandler` thêm AccessDenied → 403, Authentication → 401,
  `ObjectOptimisticLockingFailureException` → 409 `COMMON_CONFLICT`, `DataIntegrityViolationException` → 409 (detail chung, không tên
  ràng buộc), `ConstraintViolationException` → 400 + errors[]; helper public `ProblemDetails` dùng chung cho handler và security.

**Frontend — `features/identity`**
- `api/useAuth.ts`: `useMe` (401 → null), `useLogin`, `useLogout` (TanStack Query, xoá cache khi logout); gọi `/auth/csrf` trước mutation.
- `pages/LoginPage.tsx` (route `/dang-nhap`, AntD Form): email + mật khẩu bắt buộc, nút khoá khi gửi, banner lỗi theo `code`
  (i18n vi/en), link "Quên mật khẩu?" hiển thị nhưng vô hiệu (Q2). Thành công → `/`.
- `components/RequireAuth.tsx`: bọc các route nội bộ; chưa có phiên → `/dang-nhap`. `AppLayout`: email người dùng + nút Đăng xuất.
- `nginx.conf`: `X-Content-Type-Options: nosniff`, `Content-Security-Policy: frame-ancestors 'none'`, `Referrer-Policy`.
- Playwright + axe (AC4, Q3): `playwright.config.ts` dùng `vite preview`, API giả bằng `page.route`; `npm run e2e`; chỉ chạy ở máy.

**Phụ thuộc mới (lý do)**: `spring-boot-starter-security` (đăng nhập, CSRF — ADR-0004); `spring-session-data-redis` (phiên Redis —
ADR-0004); `org.bouncycastle:bcprov-jdk18on` (bắt buộc cho `Argon2PasswordEncoder` — ADR-0013); `spring-security-test` (test).
Frontend dev: `@playwright/test`, `@axe-core/playwright` (AC4, thay jsx-a11y — TASK-010).

### Alternatives considered
- Spring Security `formLogin` + `UsernamePasswordAuthenticationFilter` tuỳ biến JSON: ít code controller nhưng khó trả ProblemDetail
  theo `code` và khó chèn khoá tạm/băm giả — chọn controller + `LoginService` rõ ràng, test được bằng unit test với `Clock`.
- Đếm lần sai trong Redis (TTL 15') thay vì cột DB: tự hết hạn nhưng mất khi Redis xoá và tách khỏi trạng thái tài khoản mà BA đã mô
  hình (TAI_KHOAN.số lần sai) — chọn cột DB.
- Seed admin bằng Flyway với hash cố định: lộ hash/mật khẩu trong repo public — loại (Q1).

### Touches
- Backend: `pom.xml`, `application.yml`, `identity/**` (mới), `shared/CommonErrorCode`, `shared/internal/web/GlobalExceptionHandler`
  (+ `ProblemDetails`), Flyway `V202612092200__identity_account.sql`. Mọi endpoint hiện có sau task này cần phiên, trừ health/csrf/login.
- Frontend: `features/identity/**`, `app/router.tsx`, `shared/ui/AppLayout.tsx`, i18n, `shared/api/schema.d.ts`, `nginx.conf`,
  `package.json` (+ script `e2e`), `playwright.config.ts`, `e2e/`.
- Runtime/docs: `compose.yaml` + env example (`ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD`, `APP_COOKIE_SECURE`), `docs/api/openapi.yaml`,
  SOLUTION §7 (đường dẫn `/api/v1/auth/login`), README (đăng nhập lần đầu), THREAT-MODEL (phiên/CSRF), PII-REGISTER (email tài khoản).

### Risks
- Bật Spring Security chặn mọi endpoint → test/route cũ có thể vỡ; phát hiện bằng `ApplicationIntegrationTest` + TC-11, đã permit health.
- Cookie `Secure` trên http dev → trình duyệt bỏ cookie, đăng nhập "im lặng" thất bại; xử lý bằng `APP_COOKIE_SECURE=false` cho dev.
- Argon2 ~0,3–0,5 s/lần làm test integration chậm → test dùng tham số Argon2 thấp qua cấu hình profile test.
- Kích thước: ước tính ~1.100–1.300 dòng code+test (vượt ngân sách 1.000 một chút). Nếu hook dừng, tôi báo và đề xuất tách AC5
  (ánh xạ exception) thành task riêng. Rollback: `kit-task rollback` về `kit/TASK-012/base`.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. OpenAPI + migration + `LoginService` (khoá tạm) + AdminSeeder + test unit → AC3 (logic), AC7. Checkpoint.
2. SecurityConfig + Spring Session + AuthController + ánh xạ exception (shared) + integration test → AC1, AC2, AC5, AC6 (API). Checkpoint.
3. Frontend: client sinh lại, LoginPage, RequireAuth, logout, nginx header + Vitest → AC1–AC3, AC6 (UI). Checkpoint.
4. Playwright + axe (AC4), compose/env, docs; verify, review, finish.

## 4. Test plan
<!-- Link docs/qa/TASK-012.md (create: .agent/scripts/kit-new testplan TASK-012) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-012.md — TC-01…TC-16.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1–4 = Slice 1–4; mỗi bước: viết test (đỏ) → code (xanh) → `kit-run check` → checkpoint.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Thay đổi**
- Backend module `identity` (mới): `iam_account` (Flyway), `LoginService` (lỗi chung, băm giả cho email lạ, khoá 15 phút sau 5 lần
  sai, khoá dòng khi đăng nhập), `AdminSeeder` (admin đầu tiên từ `ADMIN_EMAIL`/`ADMIN_INITIAL_PASSWORD`), `AuthController`
  (`/auth/csrf|login|logout|me`), `SecurityConfig` (từ chối mặc định, CSRF cookie-to-header, 401/403 dạng ProblemDetail).
  Spring Session Redis (30 phút, cookie HttpOnly/SameSite=Lax/Secure theo `APP_COOKIE_SECURE`), `forward-headers-strategy`.
- `shared`: `CurrentUser`, `ProblemDetails`, `CommonErrorCode.UNAUTHENTICATED`, `PasswordHashingConfig` (Argon2id ADR-0013),
  `ClockConfig`, auditor JPA lấy id người đăng nhập; `GlobalExceptionHandler` ánh xạ AccessDenied 403, Authentication 401,
  optimistic lock 409, vi phạm ràng buộc 409 (không lộ tên), ConstraintViolation 400 (AC5).
- Frontend `features/identity`: `LoginPage` (`/dang-nhap`), `RequireAuth`, `AccountMenu` (email + Đăng xuất), hook TanStack Query;
  client API lấy `fetch` lúc gọi (để MSW/polyfill áp dụng); nginx thêm `nosniff`, `frame-ancestors 'none'`, `Referrer-Policy`.
- Playwright + axe (`npm run e2e`, chỉ chạy ở máy — Q3). Phụ thuộc mới: spring-boot-starter-security, session-data-redis,
  bcprov-jdk18on 1.87, security-test; `@playwright/test`, `@axe-core/playwright` (dev).

**Kiểm chứng**
- Backend: `LoginServiceTest` 3/3 (biên 4/5 lần, 14:59/15:00), `AuthIntegrationTest` 8/8 (Postgres + Redis thật, gồm 8 lần sai
  song song), `GlobalExceptionHandlerTest` 5/5; toàn bộ test cũ xanh. Frontend Vitest 17/17. Playwright + axe 1/1: 0 vi phạm
  WCAG 2.1 AA (trang trống và có banner lỗi). `kit-run format_check lint typecheck arch api ops` xanh; `npm audit --omit=dev` 0.
- Thủ công trên `kit-run up` (dev, admin tạm qua biến shell): qua nginx `:8081` csrf 204 → me 401 ProblemDetail → login 204
  (`SESSION` HttpOnly, SameSite=Lax) → me 200; header nosniff + CSP có mặt.

**Docs**: `docs/api/openapi.yaml` (tag identity, scheme `csrfHeader`), SOLUTION §7 (đường dẫn v1) + §7b (khoá dòng khi đăng nhập),
THREAT-MODEL (T-01 một phần, T-02, T-03 đã làm), RTM (US-10), README (đăng nhập lần đầu, e2e), `.env*.example`.

**Ngân sách**: người dùng nâng `size_loc_m` lên 2000 (2026-12-09) khi task chạm 1.104 dòng.
**Tiếp theo**: quên mật khẩu → TASK-015; rate limit IP, chặn mật khẩu lộ → TASK-015/023; Playwright trong CI khi người dùng muốn.

## Risks / rollback notes

## Progress log
- 2026-12-09 22:36 — finished, PR to develop
- 2026-12-09 22:35 — Review: BLOCKER 0 · MAJOR 2 fixed (lost lockout counts under parallel logins → row lock; generated default user password logged → auto-config excluded) · MINOR 2 → TASK-015/023 (IP rate limit, full CSP) — self review [code b2e4110673d2]
- 2026-12-09 22:30 — Review: BLOCKER 0 · MAJOR 1 fixed (lost lockout counts under parallel logins → row lock) · MINOR 2 → TASK-015/023 (IP rate limit, full CSP) — self review [code 84cfbbdc05c4]
- 2026-12-09 22:30 — checkpoint cp-3: playwright axe check, row lock on login, docs
- 2026-12-09 22:20 — checkpoint cp-2: login page, route guard, logout, nginx headers
- 2026-12-09 22:19 — checkpoint cp-2: login page, route guard, logout, nginx headers
- 2026-12-09 22:11 — checkpoint cp-1: backend login API with session, CSRF and lockout
- 2026-12-09 22:10 — checkpoint cp-1: backend login API: session, CSRF, lockout, admin seed, problem errors
- 2026-12-09 22:10 — checkpoint cp-1: backend login API: session, CSRF, lockout, admin seed, problem errors
- 2026-12-09 22:01 — Plan approved by Tùng Nguyễn 
- 2026-12-09 21:54 — started on feature/TASK-012-dang-nhap-xuyen-suot-walking-skeleton-ho (base: develop @ 30c5a69)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
