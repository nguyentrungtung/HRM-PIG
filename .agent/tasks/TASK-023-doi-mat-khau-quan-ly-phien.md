---
id: TASK-023
title: Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-015, TASK-017]
assignee:
branch: feature/TASK-023-doi-mat-khau-quan-ly-phien-canh-bao-dang
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-14
done:
---
# TASK-023 — Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc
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
Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-49 (Đổi mật khẩu và quản lý phiên đăng nhập, `docs/ba/stories/US-49-doi-mat-khau-va-quan-ly-phien-dang-nhap.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-024 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Tự khoá tài khoản khi nghỉ việc.
TASK-024 — Source: US-50 (Tự khoá tài khoản khi nghỉ việc, `docs/ba/stories/US-50-tu-khoa-tai-khoan-khi-nghi-viec.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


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
- [ ] AC1 — Given tôi đang đăng nhập trên 2 thiết bị When tôi đổi mật khẩu với mật khẩu hiện tại đúng và mật khẩu mới "Hoa-sen-2026" Then mật khẩu được đổi và phiên trên thiết bị kia bị đăng xuất
- [ ] AC2 — Given tôi đổi mật khẩu When mật khẩu mới là "12345678910" (nằm trong danh sách phổ biến) Then hệ thống từ chối và nêu lý do (negative)
- [ ] AC3 — Given tôi đăng nhập thành công từ trình duyệt chưa từng dùng When đăng nhập xong Then tôi nhận email cảnh báo có thời điểm, IP, trình duyệt
- [ ] AC4 — Given tôi có 3 phiên đang hoạt động When tôi chọn "Đăng xuất" một phiên Then phiên đó hết hiệu lực ngay ở lần gọi tiếp theo
- [ ] AC5 — Given quản trị chọn tài khoản X When bấm "Thu hồi mọi phiên" Then mọi phiên của X hết hiệu lực
- [ ] AC6 — Given X có ngày nghỉ việc 30/04 When hết ngày 30/04 Then tài khoản X bị khoá và mọi phiên của X hết hiệu lực
- [ ] AC7 — Given tài khoản X đã khoá do nghỉ việc When X đăng nhập Then hệ thống báo tài khoản không còn hiệu lực (negative)
- [ ] AC8 — Given HR huỷ quyết định nghỉ việc của X trước 30/04 When hết ngày 30/04 Then tài khoản X không bị khoá

## Out of scope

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
<!-- Link docs/qa/TASK-023.md (create: .agent/scripts/kit-new testplan TASK-023) — part of the plan the human approves (size S: before verify).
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
- 2026-12-14 22:08 — started on feature/TASK-023-doi-mat-khau-quan-ly-phien-canh-bao-dang (base: develop @ aafc8de)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
