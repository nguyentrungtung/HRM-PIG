---
id: TASK-026
title: Cấu hình loại đơn + Luồng phê duyệt có điều kiện
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G2
change: 
depends_on: [TASK-017]
assignee:
branch: feature/TASK-026-cau-hinh-loai-don-luong-phe-duyet-co-die
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-11
done:
---
# TASK-026 — Cấu hình loại đơn + Luồng phê duyệt có điều kiện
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
Cấu hình loại đơn. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-11 (Cấu hình loại đơn, `docs/ba/stories/US-11-cau-hinh-loai-don.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-027 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Luồng phê duyệt có điều kiện.
TASK-027 — Source: US-12 (Cấu hình luồng phê duyệt có điều kiện, `docs/ba/stories/US-12-cau-hinh-luong-phe-duyet-co-dieu-kien.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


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
- [ ] AC1 — Given công ty mới tạo When tôi mở Loại đơn Then thấy bộ mẫu: nghỉ phép năm, nghỉ không lương, nghỉ chế độ, đi muộn/về sớm, giải trình chấm công, làm thêm giờ, công tác
- [ ] AC2 — Given tôi tạo loại đơn "Đề nghị cấp thiết bị" với trường "Mô tả" (chữ, bắt buộc) và "Đính kèm" (file) When tôi kích hoạt Then nhân viên công ty thấy loại đơn này khi tạo đơn
- [ ] AC3 — Given loại đơn "Công tác" đã có đơn phát sinh When tôi xoá Then hệ thống chỉ cho ngừng dùng (negative)
- [ ] AC4 — Given loại đơn "Nghỉ phép năm" có bước 1 = quản lý trực tiếp, bước 2 = trưởng đơn vị cấp trên với điều kiện số ngày > 3 When nhân viên gửi đơn 2 ngày Then đơn chỉ đi qua bước 1
- [ ] AC5 — Given cùng luồng When nhân viên gửi đơn 5 ngày Then đơn đi bước 1 rồi bước 2
- [ ] AC6 — Given nhân viên là chính trưởng đơn vị của bước 2 When gửi đơn 5 ngày Then bước 2 chuyển cho người duyệt của cấp kế, không giao cho chính người gửi (negative)
- [ ] AC7 — Given nhân viên không có quản lý trực tiếp When gửi đơn Then bước 1 giao cho HR công ty (negative)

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
<!-- Link docs/qa/TASK-026.md (create: .agent/scripts/kit-new testplan TASK-026) — part of the plan the human approves (size S: before verify).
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
- 2026-12-11 20:57 — started on feature/TASK-026-cau-hinh-loai-don-luong-phe-duyet-co-die (base: develop @ c6b2cc2)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
