---
id: TASK-012
title: Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh)
status: in-progress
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
plan_approved:
started: 2026-12-09
done:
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

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [ ] Actor & permission — who, which role, what if unauthorized
- [ ] Data & validation — fields, types, required, limits, uniqueness, defaults
- [ ] Edge cases — empty, max size, duplicates, concurrency, partial failure, retries/idempotency
- [ ] Errors — what the user/caller sees for each failure (status, message)
- [ ] Numbers — volumes, latency, timeouts, page sizes, retention
- [ ] State — allowed states and transitions
- [ ] Integrations — who calls whom, contract owner, other side down
- [ ] Scope — what is explicitly NOT part of this task

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [ ] AC1 — Given tài khoản đã kích hoạt When tôi nhập đúng email và mật khẩu Then tôi vào trang chủ theo vai trò
- [ ] AC2 — Given tôi nhập sai mật khẩu When tôi bấm Đăng nhập Then hệ thống báo "Email hoặc mật khẩu không đúng" mà không cho biết email có tồn tại (negative)
- [ ] AC4 — Given màn hình đăng nhập When chạy Playwright kèm quét axe Then không có vi phạm WCAG 2.1 AA (thay cho ESLint jsx-a11y, quyết định 2026-12-09 ở TASK-010)
- [ ] AC3 — Given tôi đã nhập sai 5 lần liên tiếp When tôi thử lần thứ 6 trong 15 phút Then hệ thống báo tài khoản tạm khoá (negative)
- [ ] AC5 — Given API có bảo mật When gọi thiếu phiên / không đủ quyền / sửa bản ghi đã đổi / vi phạm ràng buộc / tham số sai Then trả ProblemDetail 401 / 403 / 409 / 409 / 400 có `code` và `correlationId`, không lộ tên ràng buộc hay stack trace (negative; chuyển từ TASK-011 ngày 2026-12-09)

## Out of scope

Chuyển từ TASK-011 (2026-12-09), làm cùng phần bảo mật web: nginx thêm `X-Content-Type-Options: nosniff` và CSP `frame-ancestors 'none'`;
backend đặt `server.forward-headers-strategy: framework` vì chạy sau nginx.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-012.md (create: .agent/scripts/kit-new testplan TASK-012) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 21:54 — started on feature/TASK-012-dang-nhap-xuyen-suot-walking-skeleton-ho (base: develop @ 30c5a69)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
