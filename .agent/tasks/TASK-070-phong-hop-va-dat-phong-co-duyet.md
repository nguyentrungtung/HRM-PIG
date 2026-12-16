---
id: TASK-070
title: Phòng họp và đặt phòng có duyệt
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: [TASK-069]
assignee:
branch: feature/TASK-070-phong-hop-va-dat-phong-co-duyet
worktree: ../HRM-TASK-070
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done:
---
# TASK-070 — Phòng họp và đặt phòng có duyệt
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS, shows the plan and asks
     "Approve this plan?"; on the human's yes it runs `kit-task plan-ok --by <name>` and the human Allows it (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Mở rộng module `calendar` (M2, E9) thêm danh mục phòng họp (`cal_room`) và đặt phòng họp (`cal_booking`) chống đặt trùng bằng PostgreSQL exclusion constraint (`EXCLUDE USING gist`), bước thời gian 15 phút, gợi ý khung giờ trống, mời người tham dự hiện lên lịch, và luồng duyệt cho phòng đặc biệt qua `WorkflowFacade`.

Source: US-40 (`docs/ba/stories/US-40-dat-phong-hop.md`), US-41 (`docs/ba/stories/US-41-phong-hop-can-duyet.md`), UC-24 (`docs/ba/use-cases/UC-24-dat-phong-hop.md`), BR-33, BR-36, BR-10, BR-11, FR-50, FR-51 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7b); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given phòng "Họp 1" trống 09:00–10:00 When tôi đặt 09:00–10:00 và mời A, B Then lượt đặt được xác nhận và A, B thấy sự kiện trên lịch
- [ ] AC2 — Given phòng "Họp 1" đã đặt 09:00–10:00 When tôi đặt 09:30–10:30 Then hệ thống từ chối và gợi ý 10:00–11:00 (negative)
- [ ] AC3 — Given tôi đặt 09:10–09:40 When lưu Then hệ thống yêu cầu theo bước 15 phút (negative)
- [ ] AC4 — Given phòng "VIP" có cờ cần duyệt When nhân viên đặt 14:00–15:00 Then lượt đặt ở Chờ duyệt, giữ chỗ, và người duyệt nhận thông báo
- [ ] AC5 — Given lượt đặt đang chờ duyệt giữ 14:00–15:00 When người khác đặt 14:30–15:30 Then bị từ chối vì trùng (negative)
- [ ] AC6 — Given người duyệt từ chối When xử lý Then khung giờ được giải phóng và người đặt nhận lý do

## Out of scope
- Sự kiện lịch công ty/cá nhân và sự kiện tự động (thuộc `TASK-069`).
- Đặt xe công, quản lý thiết bị phòng họp chi tiết dạng tài sản (thuộc giai đoạn sau / `asset`).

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
<!-- Link docs/qa/TASK-070.md (create: .agent/scripts/kit-new testplan TASK-070) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | |
| Data model (migrations → data-model doc) | |
| API contract | |
| Security / personal data | |
| Glossary (`docs/GLOSSARY.md`) | |
| Architecture / module boundaries | |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | |
| ADR | |

## Risks / rollback notes

## Progress log
- 2026-12-16 23:17 — started in worktree ../HRM-TASK-070 on feature/TASK-070-phong-hop-va-dat-phong-co-duyet (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
