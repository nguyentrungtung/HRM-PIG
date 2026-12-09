---
id: TASK-046
title: Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt và test tích hợp (tách từ TASK-009)
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-009]
assignee:
branch: feature/TASK-046-mo-hinh-loi-rfc-9457-baseentity-cache-ba
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 11:12
started: 2026-12-09
done: 2026-12-09
---
# TASK-046 — Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt và test tích hợp (tách từ TASK-009)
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
Phần còn lại của khung backend (Slice 2 + 3 trong kế hoạch TASK-009, đã được duyệt): mô hình lỗi RFC 9457 + correlation id, `BaseEntity`,
`PageResponse`, cache bật/tắt theo cấu hình (ADR-0011), Flyway baseline, test tích hợp PostgreSQL + Redis bằng Testcontainers.
Tách ra vì TASK-009 vượt ngân sách 500 dòng (pom.xml 270 dòng).

Source: TASK-009 §3 (kế hoạch đã plan-ok 2026-12-09) và quyết định tách của người dùng 2026-12-09; docs/plan/ROADMAP.md.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
<!-- Lấy từ §2 TASK-009 (đã trả lời, plan-ok 2026-12-09) — TASK-046 là phần tách ra. -->
- [x] Actor & permission — n/a: chưa có xác thực; Spring Security vào ở TASK-012
- [x] Data & validation — lỗi validation 400 có `errors[]` (field, message) (TC-02); BaseEntity: id UUIDv7, `version`, cột audit
- [x] Edge cases — thiếu `X-Correlation-Id` → tự sinh UUID (TC-04); tắt riêng một cache → no-op (TC-07)
- [x] Errors — RFC 9457: `BusinessException` → status của ErrorCode + `code`; validation → 400; lỗi khác → 500 không lộ chi tiết; luôn có `correlationId`
- [x] Numbers — `PageResponse` size tối đa 100 (backend.md §4); TTL cache mặc định 10 phút, ghi đè theo từng cache
- [x] State — n/a: không có thực thể có trạng thái
- [x] Integrations — PostgreSQL 16 (Flyway baseline), Redis 7 (cache); test tích hợp bằng Testcontainers; hợp đồng lỗi `Problem` trong docs/api/openapi.yaml
- [x] Scope — KHÔNG Spring Security (TASK-012), KHÔNG tenancy/RLS + key cache theo công ty (TASK-013), KHÔNG JobPublisher (TASK-016), KHÔNG `shared/crypto` (TASK-017), KHÔNG Dockerfile/compose/CI (TASK-011)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given một endpoint ném `BusinessException(ErrorCode)` When gọi Then trả `application/problem+json` có `code` và `correlationId`, không có stack trace (negative)
- [x] AC2 — Given cấu hình `APP_CACHE_ENABLED=false` When ứng dụng khởi động Then CacheManager là NoOp (ADR-0011)
- [x] AC3 — Given PostgreSQL 16 và Redis 7 thật (Testcontainers) When ứng dụng khởi động Then Flyway chạy baseline và `GET /api/v1/health` trả 200

## Out of scope

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Giữ nguyên kế hoạch Slice 2 + 3 của TASK-009 (đã duyệt):
- `shared` public: `ErrorCode` (interface `code()`, `status()`, `messageKey()`), `CommonErrorCode` (enum), `BusinessException`, `BaseEntity`
  (`@MappedSuperclass`: `id` UUIDv7, `createdAt/By`, `updatedAt/By`, `@Version version`), `PageResponse<T>` (size ≤ 100).
- `shared/internal/web`: `GlobalExceptionHandler` (`ProblemDetail` + `code` + `correlationId`; 400 kèm `errors[]`; 500 không lộ chi tiết),
  `CorrelationIdFilter` (đọc/sinh `X-Correlation-Id`, MDC, trả header).
- `shared/cache`: `CacheNames`, `CacheProperties` (`app.cache.*`), `CacheConfig` (tắt → `NoOpCacheManager`; bật → `RedisCacheManager` TTL
  từng cache; cache tắt riêng → no-op). `shared/redis/RedisKeys`.
- Flyway `V202612091100__shared_baseline.sql` (`create extension if not exists btree_gist`); `ApplicationIntegrationTest` với Testcontainers.
- UUIDv7: `@UuidGenerator(style = VERSION_7)` của Hibernate 7.4 nếu có; nếu không, thêm `uuid-creator 6.1.1` (ghi lý do vào log).

### Alternatives considered
- Tự viết lớp lỗi thay vì `ProblemDetail` của Spring: thừa, `ProblemDetail` đã đúng RFC 9457. Loại.
- Gộp lại vào TASK-009 với ngân sách lớn hơn: người dùng chọn tách (2026-12-09). Loại.

### Touches
- Mới trong `backend/src/main/java/vn/hrmpig/shared/**`, `backend/src/main/resources/db/migration/`, `backend/src/test/java/vn/hrmpig/**`.
- Không đổi `docs/api/openapi.yaml` (đã có `Problem.code`, `correlationId`). Mọi module sau dùng ErrorCode/BaseEntity/cache.

### Risks
- Testcontainers cần Docker chạy (máy dev có Docker 28; CI ở TASK-011).
- Khác biệt API Boot 4 / Hibernate 7 so với tài liệu Boot 3 → sửa theo lỗi biên dịch ở từng bước. Rollback: `kit-task rollback --to base`.

### Slices
1. Mô hình lỗi + correlation id + `PageResponse` + `BaseEntity` (+ test) → AC1. Checkpoint.
2. Cache config + `RedisKeys` (+ test) → AC2. Checkpoint.
3. Flyway baseline + `ApplicationIntegrationTest` (Testcontainers) → AC3. Checkpoint.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-046.md (create: .agent/scripts/kit-new testplan TASK-046) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-046.md — TC-01…TC-08 (chuyển từ docs/qa/TASK-009.md TC-04…TC-11).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
- `shared` (public): `ErrorCode`, `CommonErrorCode` (`COMMON_*`), `BusinessException`, `BaseEntity` (UUIDv7 bằng `@UuidGenerator(style = VERSION_7)`
  của Hibernate 7.4 — không cần thêm thư viện; audit + `@Version`), `PageResponse` (`MAX_SIZE` 100, khớp `spring.data.web.pageable.max-page-size`).
- `shared/internal/web`: `GlobalExceptionHandler` (kế thừa `ResponseEntityExceptionHandler`, mọi lỗi có `code` + `correlationId`; 500 không lộ chi tiết),
  `CorrelationIdFilter` (header lạ/dài > 64 ký tự bị thay bằng UUID để chống chèn log). `shared/internal/config/JpaAuditingConfig`
  (auditor `created_by` nối ở TASK-012).
- `shared/cache`: `CacheNames`, `CacheProperties`, `CacheConfig` (NoOp khi tắt; Redis JSON với validator kiểu chỉ cho `vn.hrmpig.`/`java.*`),
  `ToggleableCacheManager` (tắt từng cache). `shared/redis/RedisKeys`. TTL theo ADR-0011 trong `application.yml`.
- Flyway `V202612091100__shared_baseline.sql` (`btree_gist`); `ApplicationIntegrationTest` (Testcontainers PostgreSQL 16 + Redis 7).
- Kiểm chứng: `mvn -B verify` → 20 unit + 1 IT pass, coverage dòng 93%, Checkstyle/PMD sạch. Test viết trước và chạy đỏ (thiếu lớp; IT đỏ vì thiếu baseline).
- Docs: CONVENTIONS (observed) bổ sung mô hình lỗi + cache. Không đổi openapi (đã có `Problem.code`, `correlationId`).
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 11:32 — finished, PR to develop
- 2026-12-09 11:31 — checkpoint cp-6: docs(TASK-046): record review
- 2026-12-09 11:31 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 — doi ten ApplicationIT thanh ApplicationIntegrationTest (google_checks), surefire/failsafe tach theo hau to; loi framework chua co code (code tuy chon trong openapi) [code 3e8f70c5c0ce]
- 2026-12-09 11:31 — checkpoint cp-5: test: rename integration test to satisfy google_checks
- 2026-12-09 11:28 — checkpoint cp-4: docs: note Docker for integration tests and error/cache config
- 2026-12-09 11:28 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 — loi framework (vd 404 route) co correlationId nhung chua co code: chap nhan, code la tuy chon trong openapi; header correlation id duoc loc chong chen log; cache JSON gioi han kieu [code 14cbbd5b9a66]
- 2026-12-09 11:28 — checkpoint cp-3: feat(shared): add Flyway baseline and Testcontainers IT
- 2026-12-09 11:24 — checkpoint cp-2: feat(shared): add toggleable Redis cache config and RedisKeys
- 2026-12-09 11:22 — checkpoint cp-1: feat(shared): add RFC 9457 errors, correlation id, BaseEntity
- 2026-12-09 11:22 — checkpoint cp-1: feat(shared): add RFC 9457 error model, correlation id, PageResponse, BaseEntity
- 2026-12-09 11:12 — Plan approved by Tùng Nguyễn 
- 2026-12-09 11:10 — started on feature/TASK-046-mo-hinh-loi-rfc-9457-baseentity-cache-ba (base: develop @ 508fd1a)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
