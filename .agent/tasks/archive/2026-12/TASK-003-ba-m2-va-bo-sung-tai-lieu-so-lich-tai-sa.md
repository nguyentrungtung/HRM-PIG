---
id: TASK-003
title: BA: M2 va bo sung tai lieu so, lich, tai san
status: done
type: docs
priority: P2
tags: [ba, m2]
size: M
template: 3
goal_ref: G4
change: 
depends_on: []
assignee:
branch: docs/TASK-003-ba-m2-va-bo-sung-tai-lieu-so-lich-tai-sa
worktree:
issue:
created: 2026-12-08
plan_approved:
started: 2026-12-08
done: 2026-12-08
---
# TASK-003 — BA: M2 va bo sung tai lieu so, lich, tai san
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
Người dùng thấy BA M1 còn thiếu: quản lý tài sản, kho hồ sơ/tài liệu số (tải hợp đồng, giấy tờ), lịch sự kiện có nhắc, và hỏi còn gì
nên bổ sung. Task này phân tích phần M2 đã chốt từ inception (G4 lương, G5 tài sản/phòng họp/công văn) và phạm vi mới G7–G9.
Nhánh xếp chồng trên TASK-002 (PR #2 chưa merge lúc bắt đầu).

Source: yêu cầu người dùng trong phiên Claude Code, 2026-12-08; BRIEF câu 13–24.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — BR-23, BR-24, BR-25, BR-30, BR-36; stakeholders.md (văn thư, người duyệt kỳ lương)
- [x] Data & validation — BRIEF câu 15, 19–21; data-model.md bổ sung
- [x] Edge cases — đặt phòng trùng, cấp số công văn đồng thời, tham chiếu vòng công thức; AC negative từng story
- [x] Errors — FR dạng IF/THEN + UI Error State
- [x] Numbers — 20 MB/file, nhắc 30 ngày, NFR-07, NFR-08; dung lượng tổng → câu hỏi mở cho kit-sa
- [x] State — process.md: kỳ lương, tài sản, công văn đến, công văn đi
- [x] Integrations — file chi lương ngân hàng (mẫu: câu hỏi mở); không đồng bộ lịch ngoài, không ký số
- [x] Scope — BA cho G4, G5, G7, G8, G9; không thiết kế kỹ thuật, không code

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given câu trả lời vòng 3–4 (BRIEF câu 13–24) When chạy `.agent/scripts/kit-trace` Then 0 lỗi, mọi UC mới có story, mọi story có AC negative, mọi FR có story
- [x] AC2 — Given tài liệu BA bổ sung When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ render được (85/85)

## Out of scope
- Thiết kế kỹ thuật (kit-sa), chia task (kit-plan), code.
- Mục giai đoạn 2: ký số, đồng bộ lịch, khấu hao, vật tư, KPI, khen thưởng – kỷ luật, đào tạo, đặt xe.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-ba: hỏi 2 vòng (câu 13–24) → cập nhật PROJECT.md (G7–G9, non-goals, rủi ro phạm vi) → 14 UC (UC-16…UC-29), 25 story (US-24…US-48),
26 FR (FR-33…FR-58), 2 NFR, 17 BR (BR-22…BR-38) → process (kỳ lương, công văn đi, trạng thái), data-model, RTM, story map,
stakeholders, BRIEF (giả định B1–B7, hand-off SA), GLOSSARY → kit-trace + kit-run docs.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-003.md (create: .agent/scripts/kit-new testplan TASK-003) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
Đã thêm UC-16…UC-29, US-24…US-48, FR-33…FR-58, NFR-07/08, BR-22…BR-38; cập nhật PROJECT.md (G7–G9), BRIEF, process, data-model,
RTM, story-map, stakeholders, GLOSSARY. Kiểm: kit-trace 0 lỗi; kit-run docs 85/85. Tiếp theo: kit-sa.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-08 22:26 — finished, PR to develop
- 2026-12-08 22:26 — checkpoint cp-2: assumptions B1-B7 confirmed by user
- 2026-12-08 22:24 — checkpoint cp-1: BA M2 and additions drafted
- 2026-12-08 22:18 — started on docs/TASK-003-ba-m2-va-bo-sung-tai-lieu-so-lich-tai-sa (base: develop @ 3e572ab)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-08 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
