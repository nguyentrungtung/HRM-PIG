---
id: TASK-007
title: DevOps: nen tang van hanh HRM-PIG
status: done
type: docs
priority: P2
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: docs/TASK-007-devops-nen-tang-van-hanh-hrm-pig
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-09
done: 2026-12-09
---
# TASK-007 — DevOps: nen tang van hanh HRM-PIG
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
Thiết kế nền tảng vận hành (kit-devops) cho HRM-PIG: môi trường, hosting, CI/CD, triển khai, secrets, log, sao lưu, sizing, theo
SOLUTION §8 và ADR-0014. Người dùng chọn cách đơn giản vì công ty hiện ~100 người.

Source: SOLUTION.md §8 (bàn giao kit-devops); câu trả lời của người dùng 2026-12-09 (1a 2a 3a 6a, bỏ giám sát, bỏ sao lưu phức tạp, Gmail SMTP).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — IT nội bộ vận hành VPS; deploy prod qua GitHub Actions (ADR-0016)
- [x] Data & validation — n/a: không có dữ liệu nghiệp vụ mới; staging chỉ dữ liệu giả
- [x] Edge cases — deploy hỏng → rollback IMAGE_TAG; máy hỏng → snapshot (R-06)
- [x] Errors — n/a: tài liệu vận hành
- [x] Numbers — sizing.md: ~100 người hiện tại, prod 4 vCPU / 8 GB / 100 GB, ~1–2 triệu VND/tháng
- [x] State — n/a
- [x] Integrations — Gmail SMTP, GHCR, Let's Encrypt
- [x] Scope — chỉ thiết kế + tài liệu; KHÔNG viết compose prod/workflow CI (task dựng hạ tầng sau), KHÔNG giám sát (R-05)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given vòng hỏi DevOps đã trả lời When chạy `.agent/scripts/kit-trace` Then 0 lỗi và không còn câu hỏi chờ trong PLATFORM.md
- [x] AC2 — Given PLATFORM.md có sơ đồ triển khai When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ render được

## Out of scope
- Viết compose overlay prod, workflow GitHub Actions, runbook cài VPS — task dựng hạ tầng do kit-plan tạo.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-devops: vòng hỏi 1 (6 câu) + vòng 2 (câu 7–12, người dùng chọn đơn giản) → PLATFORM.md (môi trường, topology, CI/CD, deploy, secrets,
log tối thiểu, snapshot, việc người làm, rủi ro R-05/R-06) → sizing.md cho ~100 người → ADR-0016 → SOLUTION §0/§2/§8.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-007.md (create: .agent/scripts/kit-new testplan TASK-007) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
docs/platform/PLATFORM.md, docs/platform/sizing.md, ADR-0016 (accepted), SOLUTION.md cập nhật RPO/RTO và §8; biến SMTP Gmail thêm vào file mẫu biến môi trường.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 10:36 — finished, PR to develop
- 2026-12-09 10:35 — checkpoint cp-2: Simplify platform for 100 staff; accept ADR-0016
- 2026-12-09 10:20 — checkpoint cp-1: Platform design, sizing, ADR-0016; backup pending
- 2026-12-09 10:04 — started on docs/TASK-007-devops-nen-tang-van-hanh-hrm-pig (base: develop @ 381161c)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
