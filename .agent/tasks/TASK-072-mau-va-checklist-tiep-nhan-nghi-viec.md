---
id: TASK-072
title: Mẫu và checklist tiếp nhận, nghỉ việc
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G9
change: 
depends_on: []
assignee:
branch: feature/TASK-072-mau-va-checklist-tiep-nhan-nghi-viec
worktree: ../HRM-TASK-072
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done:
---
# TASK-072 — Mẫu và checklist tiếp nhận, nghỉ việc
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
Dựng module `onboarding` (M2, E11) quản lý mẫu checklist tiếp nhận/nghỉ việc theo công ty (`onb_template`), tự sinh checklist (`onb_checklist`, `onb_item`) khi tạo nhân viên mới hoặc khai báo nghỉ việc, tự liệt kê tài sản nhân viên đang giữ qua `AssetFacade` để thu hồi về kho/bỏ người giữ (theo luồng tài sản đơn giản đã chốt ở `TASK-059`), và chặn đóng hồ sơ nghỉ việc khi còn việc chưa xong trừ khi HR bỏ qua kèm lý do.

Source: US-46 (`docs/ba/stories/US-46-mau-checklist-tiep-nhan-va-nghi-viec.md`), US-47 (`docs/ba/stories/US-47-thuc-hien-checklist-nghi-viec-va-ban-giao-tai-san.md`), UC-28 (`docs/ba/use-cases/UC-28-checklist-tiep-nhan-va-nghi-viec.md`), BR-37, BR-31, FR-48, FR-56, FR-57 (`docs/ba/REQUIREMENTS.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given mẫu "Tiếp nhận" có việc "Cấp laptop" (phụ trách: IT, hạn: ngày vào làm) When tôi tạo nhân viên mới ngày vào 01/04 Then checklist của nhân viên có việc "Cấp laptop" hạn 01/04 giao cho IT
- [ ] AC2 — Given tôi tạo việc không chọn người phụ trách When lưu mẫu Then hệ thống báo thiếu người phụ trách (negative)
- [ ] AC3 — Given X nghỉ việc 30/04 và đang giữ laptop "LT-001" When tôi khai báo ngày nghỉ Then checklist nghỉ việc của X có việc "Thu hồi LT-001"
- [ ] AC4 — Given checklist còn việc "Thu hồi LT-001" chưa xong When tôi đóng hồ sơ nghỉ việc Then hệ thống không cho (negative)
- [ ] AC5 — Given tôi bỏ qua việc kèm lý do "Mất, đã bồi thường" When đóng hồ sơ Then hồ sơ được đóng và lý do được lưu

## Out of scope
- Biên bản bàn giao / thu hồi có ký xác nhận (đã bỏ ở luồng tài sản đơn giản theo `TASK-059`).
- Quyết toán lương/phép khi nghỉ việc (thuộc luồng lương `TASK-076`).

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
<!-- Link docs/qa/TASK-072.md (create: .agent/scripts/kit-new testplan TASK-072) — part of the plan the human approves (size S: before verify).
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
- 2026-12-16 15:47 — started in worktree ../HRM-TASK-072 on feature/TASK-072-mau-va-checklist-tiep-nhan-nghi-viec (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
