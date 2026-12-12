---
id: TASK-032
title: Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G3
change: 
depends_on: [TASK-017, TASK-028]
assignee:
branch: feature/TASK-032-ca-lam-ngay-nghi-tuan-ngay-le-gan-ca-chi
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-12
done:
---
# TASK-032 — Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép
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
Ca làm, ngày nghỉ tuần, ngày lễ, gán ca. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-19 (Ca làm, ngày nghỉ tuần, ngày lễ và gán ca, `docs/ba/stories/US-19-ca-lam-ngay-nghi-tuan-ngay-le-va-gan-ca.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-033 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Chính sách phép năm và quỹ phép.
TASK-033 — Source: US-18 (Chính sách phép năm và quỹ phép, `docs/ba/stories/US-18-chinh-sach-phep-nam-va-quy-phep.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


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
- [ ] AC1 — Given ca "Đêm" 22:00–06:00 When nhân viên chấm vào 21:58 ngày 05/03 và ra 06:03 ngày 06/03 Then cả hai lượt thuộc ngày công 05/03
- [ ] AC2 — Given phòng Kho gán ca "Hành chính" và nhân viên X ở phòng Kho được gán riêng ca "Đêm" từ 01/03 When tính công ngày 02/03 của X Then dùng ca "Đêm"
- [ ] AC3 — Given X đã gán ca "Đêm" 01/03–31/03 When tôi gán thêm cho X ca "Hành chính" 15/03–20/03 Then hệ thống báo chồng ngày (negative)
- [ ] AC4 — Given chính sách mặc định 12 ngày, +1 ngày mỗi 5 năm When nhân viên có thâm niên 6 năm Then quỹ phép năm là 13 ngày, cộng dồn theo tháng
- [ ] AC5 — Given hạn dùng phép tồn là 31/03 When sang ngày 01/04 Then phép tồn năm trước của mọi nhân viên về 0
- [ ] AC6 — Given tôi điều chỉnh quỹ phép thủ công When tôi lưu mà không nhập lý do Then hệ thống không cho lưu (negative)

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
<!-- Link docs/qa/TASK-032.md (create: .agent/scripts/kit-new testplan TASK-032) — part of the plan the human approves (size S: before verify).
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
- 2026-12-12 09:44 — started on feature/TASK-032-ca-lam-ngay-nghi-tuan-ngay-le-gan-ca-chi (base: develop @ d211880)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
