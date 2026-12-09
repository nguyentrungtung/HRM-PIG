---
id: TASK-011
title: Runtime local (Docker Compose) và CI GitHub Actions + client API sinh từ OpenAPI
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-009, TASK-010, TASK-046]
assignee:
branch: feature/TASK-011-runtime-local-docker-compose-va-ci-githu
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 13:59
started: 2026-12-09
done: 2026-12-09
---
# TASK-011 — Runtime local (Docker Compose) và CI GitHub Actions + client API sinh từ OpenAPI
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
Runtime local (Docker Compose) và CI GitHub Actions. Giai đoạn: P0 (docs/plan/ROADMAP.md). Ghi chú: Dockerfile multi-stage non-root (kit-docker).

Source: docs/plan/ROADMAP.md (TASK-008, 2026-12-09); docs/architecture/SOLUTION.md, ADR liên quan.

Hiện trạng (đọc 2026-12-09):
- `compose.yaml` (kit) có backend, frontend, postgres, redis; `compose/compose.dev.yaml` build + publish cổng (postgres/redis publish ra mọi
  interface). Chưa có minio, clamav, mailpit; backend chưa nhận biến kết nối DB/Redis; frontend nginx chưa chuyển `/api` tới backend.
- `backend/Dockerfile` dùng `./mvnw` nhưng repo chưa có Maven wrapper → build image hỏng.
- `.github/workflows/ci.yml` (kit, guard/quality/security) có trên `develop` nhưng GitHub Actions **chưa chạy lần nào** (API: 0 workflow,
  0 run). Nhánh mặc định của repo là `master` (chỉ có commit khởi tạo); kit dùng `main` + `develop`.
- `kit-ops-lint` không kiểm cổng publish (chỉ hadolint/actionlint/compose config/env parity) → AC3 phải kiểm bằng cách khác.
- `cmd_apigen` trống; frontend chưa có client API.

Gộp TASK-047 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Client API sinh từ OpenAPI và trang trạng thái hệ thống (tách từ TASK-010).
TASK-047 — Source: TASK-010 §Out of scope (2026-12-09); docs/plan/ROADMAP.md; ADR-0009, ADR-0012.


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a cho người dùng cuối; CI chỉ `permissions: contents: read` (kit). Cài đặt GitHub (nhánh mặc định, bảo vệ nhánh) do người làm (Q1, Q2)
- [x] Data & validation — n/a; dữ liệu dev trong volume Docker, mật khẩu dev mặc định chỉ dùng local (giá trị thật không vào repo)
- [x] Edge cases — ClamAV tải chữ ký lần đầu lâu (vài phút) → healthcheck có `start_period`; backend chờ postgres/redis healthy
- [x] Errors — trang trạng thái: đang tải / lỗi (backend không trả lời → thông báo + nút thử lại) / thành công (4 trạng thái, ui-design-system §4)
- [x] Numbers — máy dev: cả stack ≤ ~4 GB RAM (ClamAV ~1–1.5 GB); `kit-run up --wait` tối đa theo healthcheck
- [x] State — n/a
- [x] Integrations — web (nginx) → `/api` → backend:8080 → postgres/redis; minio, clamav, mailpit chạy sẵn cho task sau (chưa nối code)
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Nhánh mặc định GitHub đang là `master` (rỗng), kit dùng `main` (go-live) + `develop`. Xử lý thế nào? | Đổi tên `master` → `main`, đặt `develop` làm nhánh mặc định (người dùng làm trong GitHub Settings) | Tùng Nguyễn / 2026-12-09 |
| Q2 | Sau lần CI đầu chạy xanh, bật bảo vệ nhánh `develop` bắt buộc 3 check guard/quality/security? | Có — bắt buộc guard/quality/security trên `develop` (người dùng bật sau lần CI xanh đầu) | Tùng Nguyễn / 2026-12-09 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given máy dev có Docker When chạy `.agent/scripts/kit-run up` Then postgres, redis, garage (thay MinIO — ADR-0018), clamav, mailpit, api, web đều healthy
- [x] AC2 — Given một PR vào `develop` When CI chạy Then các bước guard, quality, security chạy và chặn merge khi lỗi
- [x] AC3 — Given compose dev và prod When render cấu hình (`kit-compose --env dev|prod config`) Then postgres/redis/garage/clamav không publish cổng ở prod và ở dev chỉ bind `127.0.0.1` (SEC-16)
- [x] AC4 — Given `docs/api/openapi.yaml` When chạy `.agent/scripts/kit-run apigen` Then sinh kiểu TypeScript vào `frontend/src/shared/api` và trang mẫu gọi `/api/v1/health` hiển thị trạng thái

## Out of scope
- Traefik + HTTPS, deploy lên VPS, CD đẩy image GHCR (TASK-044). Mật khẩu Redis, user DB không phải superuser + RLS (TASK-013).
- Sửa `.github/workflows/ci.yml` (cổng CI của kit — chỉ đề xuất, không tự sửa). Nối code tới MinIO/ClamAV (TASK-038), SMTP (TASK-015).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
**Runtime (AC1, AC3)**
- `backend/Dockerfile`: build bằng image `maven:3.9-eclipse-temurin-21` thay cho `./mvnw` (không phải thêm ~300 dòng wrapper sinh tự động);
  runtime vẫn JRE non-root. Healthcheck gọi `/actuator/health/readiness`.
- `frontend/Dockerfile`: file nginx `frontend/nginx.conf` (SPA fallback + `location /api/ { proxy_pass http://backend:8080; }`).
- `compose.yaml`: thêm minio, clamav (`clamav/clamav`, healthcheck `clamdcheck.sh`, `start_period` dài), mailpit lấy từ
  `.agent/docker/catalog`; backend nhận `POSTGRES_HOST/DB/USER/PASSWORD`, `REDIS_URL`, `APP_CACHE_ENABLED`; DB mặc định `hrm` khớp
  `application.yml`. Mạng: dịch vụ dữ liệu chỉ ở mạng nội bộ.
- `compose/compose.dev.yaml`: mọi cổng bind `127.0.0.1` (postgres, redis, minio console, mailpit UI, backend, web).
- Tên biến mới thêm vào file mẫu biến môi trường (giá trị dev mặc định an toàn, không phải bí mật thật).
- AC3 kiểm bằng `deploy/check-ports.sh` (đọc `kit-compose config --format json`, lỗi nếu dịch vụ dữ liệu publish ở prod hoặc bind khác
  127.0.0.1 ở dev) — vì `kit-ops-lint` không kiểm cổng; đề xuất người dùng thêm vào kit sau.

**Client API (AC4)**
- `cmd_apigen`: `cd frontend && npx --no-install openapi-typescript ../docs/api/openapi.yaml -o src/shared/api/schema.d.ts`
  (openapi-typescript là devDependency, khoá phiên bản trong lockfile).
- `shared/api/client.ts`: `openapi-fetch` `createClient<paths>`, `credentials: 'include'`, middleware gắn `X-XSRF-TOKEN` từ cookie
  `XSRF-TOKEN` cho request không phải GET (ADR-0013); `QueryClientProvider` (TanStack Query) trong `app/providers.tsx`.
- `features/system/`: `api/useHealth.ts` (query key factory `systemKeys.health()`), `pages/SystemStatusPage.tsx` (Ant `Result`/`Skeleton`,
  4 trạng thái, i18n), `index.ts`; route `/he-thong`.
- Test: Vitest + Testing Library + MSW (frontend.md §6).

**CI (AC2)**
- Không sửa `ci.yml`. Chạy cục bộ trước các bước CI có thể chạy: `kit-run install format_check lint typecheck arch specs ops testcov build docs`,
  `kit-ci task-gates`, `kit-ci api`. Bằng chứng AC2 = lần chạy CI thật trên PR của task này (cần Q1 để Actions chạy).

Thư viện thêm (lý do): `openapi-fetch`, `@tanstack/react-query` (ADR-0009, client sinh từ hợp đồng + server state);
dev: `openapi-typescript` (sinh kiểu), `msw` (mock API trong test, frontend.md §6).

### Alternatives considered
- Thêm Maven wrapper (`mvn wrapper:wrapper`): đúng mẫu kit nhưng thêm ~300 dòng file sinh, không lợi gì khi build trong Docker. Loại.
- Kiểm cổng bằng `kit-ops-lint`: công cụ không có kiểm tra này, sửa script kit là ngoài quyền. Loại → script dự án.
- Client tay bằng `fetch` + kiểu tự viết: trái frontend.md §3 (không viết tay kiểu API). Loại.

### Touches
- `compose.yaml`, `compose/compose.dev.yaml`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `deploy/check-ports.sh`,
  file mẫu biến môi trường, `.agent/project.yaml` (`cmd_apigen`), `frontend/src/{shared/api,features/system,app}`, `frontend/package.json`.
- Docs: docs/platform/PLATFORM.md (chạy local), README, ui-design-system (không đổi). TASK-012 trở đi dùng client API này.

### Risks
- ClamAV nặng trên máy dev (RAM, tải chữ ký lâu) → `start_period` dài; nếu máy yếu có thể tắt bằng profile (ghi README).
- CI có thể đỏ ở bước chưa chạy được cục bộ (semgrep, trivy, oasdiff cần docker) → sửa theo log CI thật.
- Rollback: `kit-task rollback --to base`; chỉ đụng file runtime/CI và thư mục frontend mới.

### Slices
1. Dockerfile + compose (minio, clamav, mailpit, biến kết nối) + dev bind 127.0.0.1 + `deploy/check-ports.sh` → AC1, AC3. Checkpoint.
2. Client API sinh tự động + TanStack Query + trang trạng thái hệ thống (+ test MSW) → AC4. Checkpoint.
3. Chạy các bước CI cục bộ, sửa lỗi, docs; finish → CI thật trên PR → AC2.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-011.md (create: .agent/scripts/kit-new testplan TASK-011) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-011.md — TC-01…TC-09.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1 = Slice 1 · 2. Bước 2 = Slice 2 · 3. Bước 3 = Slice 3 (verify, review, finish, theo dõi CI).

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Thay đổi**
- Runtime: `backend/Dockerfile` (build bằng image Maven, không cần wrapper; chạy uid 10001), `frontend/Dockerfile` + `nginx.conf`
  (nginx không root, `/api/` → backend), `compose.yaml` thêm garage (thay MinIO — ADR-0018), clamav-debian, mailpit, biến kết nối
  DB/Redis cho backend, healthcheck mọi dịch vụ; `compose/compose.dev.yaml` bind `127.0.0.1`; `deploy/check-ports.sh` (SEC-16).
- Client API: `cmd_apigen` (openapi-typescript 7.13.0 qua npx), `frontend/src/shared/api/{schema.d.ts,client.ts}` (openapi-fetch,
  cookie + CSRF), TanStack Query, trang `/he-thong` (đang tải / lỗi + thử lại / thành công).
- CI: ghim `aquasecurity/trivy-action` theo SHA v0.36.0 (tag `0.28.0` không tồn tại → job security hỏng từ bước tải action;
  người dùng đồng ý sửa 2026-12-09). Trivy chạy được thì báo DS-0002 (HIGH) ở `frontend/Dockerfile` → thêm `USER 101`.

**Kiểm chứng**
- AC1: `kit-run up` → 7 dịch vụ healthy; `GET 127.0.0.1:8081/api/v1/health` → 200 (TC-01, TC-02 manual pass).
- AC3: `deploy/check-ports.sh` cho dev/staging/prod → OK (TC-07…TC-09).
- AC4: `kit-run apigen` + `kit-ci api` (Spectral, client khớp, oasdiff) xanh; Vitest 11/11 (client CSRF, trang trạng thái MSW).
- AC2: CI chạy thật trên PR #12 (run 48254245860: guard xanh, security lỗi tag trivy → đã sửa; run 48257418640: semgrep xanh, trivy DS-0002 → đã sửa). Bảo vệ nhánh `develop` và `main` bật
  bằng `gh api` (người dùng đồng ý 2026-12-09): 3 check bắt buộc, admin không bỏ qua → PR #12 `BLOCKED` khi CI đỏ (TC-04).
- Cục bộ: format, lint, typecheck, arch, test + coverage, dup, build, ops lint, docs đều xanh.

**Docs**: README (chạy bằng Docker), PLATFORM, ARCHITECTURE, SOLUTION, THREAT-MODEL, PII-REGISTER, sizing, project-structure,
ADR-0018 (accepted), ADR-0006 ghi chú.

**Chuyển sang TASK-012**: xử lý exception còn trả 500 (AccessDenied→403, Authentication→401, OptimisticLock→409,
DataIntegrityViolation→409, ConstraintViolation→400); header bảo mật nginx (nosniff, CSP/frame-ancestors);
`server.forward-headers-strategy` cho backend sau proxy.

## Risks / rollback notes

## Progress log
- 2026-12-09 21:37 — finished, PR to develop
- 2026-12-09 15:07 — Review: BLOCKER 0 · MAJOR 0 · MINOR 2 → TASK-012 (nginx security headers, forward-headers) — self review [code 260b3a5c4204]
- 2026-12-09 14:35 — checkpoint cp-3: docs: describe local runtime and switch file storage to Garage
- 2026-12-09 14:28 — checkpoint cp-2: feat(frontend): add generated API client and status page
- 2026-12-09 14:24 — checkpoint cp-1: feat(runtime): add compose stack with Garage, ClamAV, Mailpit
- 2026-12-09 13:59 — Plan approved by Tùng Nguyễn 
- 2026-12-09 13:56 — Plan approved by Tùng Nguyễn 
- 2026-12-09 13:46 — started on feature/TASK-011-runtime-local-docker-compose-va-ci-githu (base: develop @ ee50026)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
