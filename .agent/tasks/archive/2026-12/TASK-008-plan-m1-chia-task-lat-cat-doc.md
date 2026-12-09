---
id: TASK-008
title: Plan M1: chia task lat cat doc
status: done
type: docs
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: docs/TASK-008-plan-m1-chia-task-lat-cat-doc
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-09
done: 2026-12-09
---
# TASK-008 — Plan M1: chia task lat cat doc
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
Lập kế hoạch M1 (kit-plan): chia stories M1 thành task lát cắt dọc size M có AC và phụ thuộc, viết ROADMAP.

Source: yêu cầu "tiếp tục" của người dùng sau merge PR #7, 2026-12-09; docs/ba/story-map.md.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: lập kế hoạch; quyền nằm trong từng story
- [x] Data & validation — n/a: trong từng task
- [x] Edge cases — n/a: trong từng task
- [x] Errors — n/a: trong từng task
- [x] Numbers — 37 task M1, ~11 tuần, mốc P0 31/12/2026, M1 28/02/2027, M2 31/03/2027
- [x] State — n/a
- [x] Integrations — phụ thuộc giữa task trong ROADMAP (đồ thị không vòng)
- [x] Scope — tạo task M1 + ROADMAP; task M2 tạo ở lần kit-plan sau

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given BA M1 + SA + AppSec + DevOps When chạy `.agent/scripts/kit-trace` Then 0 lỗi và mọi story M1 có task trong RTM
- [x] AC2 — Given ROADMAP có đồ thị phụ thuộc When chạy `.agent/scripts/kit-run docs` Then sơ đồ render được

## Out of scope
- Tạo task M2 (chờ đầu vào lương/ngân hàng). Viết code.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-plan: P0 walking skeleton (TASK-009…TASK-012) → M1 theo lát cắt dọc mỗi story một task size M (gộp US-15+US-16, US-28+US-29; tách US-01
thành tenancy TASK-013 + cây đơn vị TASK-014; US-53 phần M1 TASK-043) → hạ tầng prod TASK-044 → kiểm tra trước go-live TASK-045.
AC copy từ story; depends_on theo luồng dữ liệu. ROADMAP + RTM cột Task + STATE.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-008.md (create: .agent/scripts/kit-new testplan TASK-008) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
37 task TASK-009…TASK-045, docs/plan/ROADMAP.md, docs/ba/RTM.md (cột Task), STATE.md.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 10:46 — finished, PR to develop
- 2026-12-09 10:46 — checkpoint cp-1: Plan M1: 37 tasks, roadmap, RTM tasks
- 2026-12-09 10:42 — started on docs/TASK-008-plan-m1-chia-task-lat-cat-doc (base: develop @ ec9611d)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
