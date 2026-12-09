---
id: TASK-009
title: Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc)
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: feature/TASK-009-khung-backend-spring-modulith-shared-loi
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 10:55
started: 2026-12-09
done: 2026-12-09
---
# TASK-009 — Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc)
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
Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc). Giai đoạn: P0 (docs/plan/ROADMAP.md). Ghi chú: Dựng `shared` (BaseEntity UUIDv7, PageResponse, ErrorCode, GlobalExceptionHandler, CurrentTenant, cache, redis, crypto khung), Flyway baseline, Testcontainers.

Source: docs/plan/ROADMAP.md (TASK-008, 2026-12-09); docs/architecture/SOLUTION.md, ADR liên quan.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: chưa có xác thực; Spring Security vào ở TASK-012 (health sẽ để `permitAll`)
- [x] Data & validation — chỉ khung: lỗi validation 400 có `errors[]` (TC-06); BaseEntity: id UUIDv7, `version`, cột audit
- [x] Edge cases — thiếu `X-Correlation-Id` → tự sinh (TC-08); tắt riêng một cache (TC-11)
- [x] Errors — RFC 9457: `BusinessException` → status của ErrorCode + `code`; validation → 400; lỗi khác → 500 không lộ chi tiết; luôn có `correlationId`
- [x] Numbers — `PageResponse` size tối đa 100 (backend.md §4); TTL cache mặc định 10 phút
- [x] State — n/a
- [x] Integrations — PostgreSQL (Flyway), Redis (cache); hợp đồng `/health` trong docs/api/openapi.yaml
- [x] Scope — KHÔNG Spring Security/đăng nhập (TASK-012), KHÔNG tenancy/RLS + key cache theo công ty (TASK-013), KHÔNG JobPublisher (TASK-016), KHÔNG `shared/crypto` (TASK-017), KHÔNG Dockerfile/compose/CI (TASK-011)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given repo mới When chạy `.agent/scripts/kit-run test` Then `ModularityTest` và `ArchitectureTest` (luật ADR-0010/0011/0013) chạy và pass
- [x] AC2 — Given ứng dụng đang chạy When gọi `GET /api/v1/health` Then trả 200 `{"status":"ok"}` đúng `docs/api/openapi.yaml`

## Out of scope
- Xem dòng Scope ở §2.
- AC3 (lỗi RFC 9457) và AC4 (cache bật/tắt) + test tích hợp Testcontainers → **TASK-046**: tách vì task vượt ngân sách 500 dòng (pom.xml 270 dòng), người dùng đồng ý 2026-12-09.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Tạo `backend/` (Maven, package gốc `vn.hrmpig`) theo ADR-0002/0010/0011 và `.agent/rules/project/backend.md`:
- `HrmApplication` + module `shared` (`package-info.java`: `@ApplicationModule(type = OPEN)`).
- `shared/internal/web`: `ErrorCode` (interface: `code()`, `status()`, `messageKey()`), `CommonErrorCode` (enum), `BusinessException`,
  `GlobalExceptionHandler` (`@RestControllerAdvice`, trả `ProblemDetail` + `code` + `correlationId`, 400 kèm `errors[]`, 500 chung chung),
  `CorrelationIdFilter` (đọc/sinh `X-Correlation-Id`, đặt MDC, trả lại header).
- `shared` public: `BaseEntity` (`@MappedSuperclass`: `id` UUIDv7, `createdAt/By`, `updatedAt/By`, `@Version version`), `PageResponse<T>`.
- `shared/internal/controller/HealthController`: `GET /api/v1/health` → `{"status":"ok"}` (đúng openapi). Actuator health/readiness bật riêng.
- `shared/cache`: `CacheNames`, `CacheProperties` (`app.cache.*`), `CacheConfig` (tắt → `NoOpCacheManager`; bật → `RedisCacheManager`, TTL từng
  cache, cache tắt riêng → no-op, JSON serializer). `shared/redis/RedisKeys` (tiền tố key).
- `application.yml`: datasource/Redis qua biến môi trường, `ddl-auto: validate`, `open-in-view: false`, Flyway, actuator probes, `app.cache`,
  log JSON (structured logging) ngoài profile `local`. Flyway `V202612091100__shared_baseline.sql` (`create extension btree_gist` cho exclusion constraint sau này).
- Test: `ModularityTest`, `ArchitectureTest` (thay snippet mẫu bằng luật ADR-0010/0011/0013), các test ở docs/qa/TASK-009.md.
- Plugin chất lượng trong pom: Spotless (palantir-java-format), Checkstyle, PMD, JaCoCo (`coverage.min`), khớp lệnh trong `.agent/project.yaml`.

Phiên bản & thư viện (thêm mới — lý do):
- **Spring Boot 4.2.0** (parent) — tài liệu SA ghi "Spring Boot 3", nhưng dòng 3.5 đã hết hỗ trợ miễn phí giữa 2026; Boot 4.2 là bản hiện hành. Java 21 giữ nguyên (ADR-0001).
- **Spring Modulith 2.2.0** (BOM, `spring-modulith-starter-core`, `-starter-test`) — ADR-0002; bản đi cùng Boot 4.x.
- Starter Boot: web, validation, data-jpa, flyway (+ `flyway-database-postgresql`), data-redis, cache, actuator; driver `postgresql`.
- **MapStruct 1.6.3** (+ processor) — ADR-0010; chưa dùng ở task này nhưng cấu hình processor chung một lần.
- **Testcontainers 2.0.5** (postgresql) + `spring-boot-testcontainers` — test tích hợp với DB/Redis thật (backend.md §8).
- **ArchUnit 1.5.1** — luật kiến trúc chạy được (ADR-0010/0011/0013).
- UUIDv7: dùng `@UuidGenerator(style = VERSION_7)` của Hibernate nếu bản Hibernate đi kèm Boot 4.2 hỗ trợ; nếu không, thêm `uuid-creator 6.1.1` (kiểm ở bước 2, ghi lại trong log).

### Alternatives considered
- Spring Boot 3.5.x: khớp chữ "Spring Boot 3" trong tài liệu nhưng đã hết hỗ trợ miễn phí → phải nâng cấp lớn ngay sau go-live. Loại.
- Gradle thay Maven: ADR-0001 và `.agent/project.yaml` đã chọn Maven. Loại.
- Tự viết lớp lỗi thay vì `ProblemDetail` của Spring: thừa; `ProblemDetail` đã đúng RFC 9457. Loại.

### Touches
- Mới: `backend/pom.xml`, `backend/src/main/java/vn/hrmpig/**`, `backend/src/main/resources/{application.yml, db/migration/V202612091100__shared_baseline.sql}`,
  `backend/src/test/java/vn/hrmpig/**`, cấu hình checkstyle/pmd trong `backend/`.
- Tài liệu: `.agent/context/ARCHITECTURE.md` + `docs/architecture/SOLUTION.md` (Spring Boot 4.2), `docs/qa/TASK-009.md`, README (cách chạy backend).
- Không đổi `docs/api/openapi.yaml` (đã có `/health`, `Problem.code`). Mọi task backend sau phụ thuộc khung này.

### Risks
- Boot 4.x đổi tên một số starter/thuộc tính so với tài liệu Boot 3 trên mạng → kiểm từng thứ khi build; build đỏ thì sửa ngay ở bước đó.
- Testcontainers cần Docker đang chạy (đã có Docker 28 trên máy); CI cấu hình ở TASK-011.
- ArchUnit luật "rỗng" (chưa có class) → dùng `allowEmptyShould(true)` để không fail giả; luật sẽ có tác dụng khi module đầu tiên xuất hiện.
- Rollback: `kit-task rollback --to base` (chỉ thêm thư mục mới).

### Slices
> Cập nhật 2026-12-09: chỉ Slice 1 làm trong task này; Slice 2 và 3 chuyển sang TASK-046 (vượt ngân sách kích thước).
1. pom + `HrmApplication` + `ModularityTest` + `ArchitectureTest` + `HealthController` (+ test) → AC1, AC2 (unit). Checkpoint.
2. Mô hình lỗi: `ErrorCode`, `BusinessException`, `GlobalExceptionHandler`, `CorrelationIdFilter`, `PageResponse`, `BaseEntity` (+ test) → AC3. Checkpoint.
3. Cache: `CacheProperties`, `CacheConfig`, `CacheNames`, `RedisKeys` (+ test) → AC4; Flyway baseline + `ApplicationIT` (Testcontainers); plugin chất lượng. Checkpoint.

## 4. Test plan
<!-- Link docs/qa/TASK-009.md (create: .agent/scripts/kit-new testplan TASK-009) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-009.md — TC-01…TC-03 (AC1, AC2). Các ca lỗi/cache/tích hợp chuyển sang docs/qa/TASK-046.md.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1 = Slice 1 (checkpoint cp-1) · 2. Tách TASK-046 · 3. Cập nhật tài liệu, review, verify, finish.

## 7. Result
- Có `backend/` Maven: Spring Boot 4.2.0, Spring Modulith 2.2.0, Java 21; `HrmApplication`, module `shared` (OPEN), `GET /api/v1/health`
  (khớp docs/api/openapi.yaml); `application.yml` (datasource/Redis qua biến môi trường, `ddl-auto: validate`, `open-in-view: false`, log JSON
  ngoài profile local); plugin Spotless (google-java-format — theo luật stack, thay palantir trong kế hoạch), Checkstyle `google_checks`,
  PMD (ruleset của kit), JaCoCo, enforcer.
- Kiểm chứng: `mvn -B test` → 11 test pass (ModularityTest, HealthControllerTest, 9 luật ArchitectureTest); `kit-run format_check lint typecheck arch` OK.
- Docs: SOLUTION.md + ARCHITECTURE.md ghi Spring Boot 4.2; README backend; CONVENTIONS (observed). Follow-up: TASK-046 (AC3, AC4, test tích hợp).
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 11:05 — finished, PR to develop
- 2026-12-09 11:04 — checkpoint cp-3: docs(qa): fix TASK-009 test refs and record review
- 2026-12-09 11:04 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — slice 1: luat phan lop/facade/redis/crypto co ArchUnit; health khop openapi; khong secret; cau hinh qua bien moi truong [code 4dff42be8a65]
- 2026-12-09 11:04 — checkpoint cp-2: docs: split AC3/AC4 into TASK-046, update docs for Boot 4.2
- 2026-12-09 10:59 — checkpoint cp-1: Backend skeleton: pom, modulith/arch tests, health endpoint
- 2026-12-09 10:55 — Plan approved by Tùng Nguyễn 
- 2026-12-09 10:52 — started on feature/TASK-009-khung-backend-spring-modulith-shared-loi (base: develop @ 1599516)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
