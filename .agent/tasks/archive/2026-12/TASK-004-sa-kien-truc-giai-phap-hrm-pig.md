---
id: TASK-004
title: SA: kien truc giai phap HRM-PIG
status: done
type: docs
priority: P2
tags: [sa, architecture]
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: docs/TASK-004-sa-kien-truc-giai-phap-hrm-pig
worktree:
issue:
created: 2026-12-08
plan_approved:
started: 2026-12-08
done: 2026-12-08
---
# TASK-004 — SA: kien truc giai phap HRM-PIG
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
Thiết kế kiến trúc giải pháp (kit-sa) cho HRM-PIG từ BA M1 + M2 (docs/ba, BRIEF › hand-off SA) và PROJECT.md: chọn kiểu kiến trúc,
module và ranh giới, tenancy, auth, bất đồng bộ, lưu file, công thức lương, ID, frontend; ghi ADR; bàn giao DevOps/AppSec.
Người dùng chưa trả lời vòng hỏi §0 mà yêu cầu chạy tiếp → 6 câu ghi ASSUMPTION theo đề xuất (chặn finish tới khi xác nhận).

Source: yêu cầu "bắt đầu kit-sa và làm workflow tiếp theo" của người dùng, 2026-12-08; docs/ba/BRIEF.md.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — ADR-0003, ADR-0004; RBAC trong identity
- [x] Data & validation — docs/architecture/data-model.md (quyết định chung); chi tiết bảng theo task
- [x] Edge cases — SOLUTION §7b: đồng thời (công văn, đặt phòng, duyệt), idempotent outbox/jobs, all-or-nothing import
- [x] Errors — RFC 9457 (SOLUTION §9b)
- [x] Numbers — Q1–Q8 (SOLUTION §2); RTO/RPO là ASSUMPTION §0 câu 2
- [x] State — n/a: máy trạng thái nghiệp vụ đã có ở docs/ba/process.md
- [x] Integrations — SMTP, file máy chấm công, ngân hàng (SOLUTION §3, ARCHITECTURE.md)
- [x] Scope — kiến trúc, ADR, modules, cấu trúc thư mục, design system; KHÔNG code, KHÔNG thiết kế chi tiết hạ tầng (kit-devops) và bảo mật (kit-appsec)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given BA M1+M2 và vòng hỏi §0 When chạy `.agent/scripts/kit-trace` Then 0 lỗi (cảnh báo còn lại: thư mục module chưa tồn tại vì chưa có code, và ASSUMPTION chờ xác nhận)
- [x] AC2 — Given SOLUTION.md và ADR When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ render được

## Out of scope
- kit-devops (docs/platform), kit-appsec (docs/security) — bàn giao, làm ở task riêng.
- kit-plan (chia task) — sau khi ADR được duyệt.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-sa: đọc BA + PROJECT → hỏi §0 (6 câu, ASSUMPTION) → Q1–Q8 → chấm điểm kiểu kiến trúc (options/architecture-style.md) → ADR-0002…0009
→ modules.md (16 module, DAG) → SOLUTION.md (C4, runtime, hotspots §7b, cross-cutting, chi phí, rủi ro) → project-structure, data-model,
ui-design-system → ARCHITECTURE.md → kit-trace + kit-run docs.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-004.md (create: .agent/scripts/kit-new testplan TASK-004) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
docs/architecture/: SOLUTION.md, options/architecture-style.md, project-structure.md, data-model.md, ui-design-system.md;
docs/adr/0002…0009 (proposed); .agent/rules/project/modules.md; .agent/context/ARCHITECTURE.md. Sửa thêm: khôi phục 3 file mẫu kit
(SOLUTION/PLATFORM/THREAT-MODEL) và dòng hướng dẫn trong BRIEF bị sed của TASK-002 sửa nhầm. Tiếp theo: người duyệt ADR + ASSUMPTION → kit-plan.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-08 23:05 — finished, PR to develop
- 2026-12-08 23:02 — checkpoint cp-4: ADR-0013 crypto and token standard, jobs catalogue
- 2026-12-08 22:57 — checkpoint cp-3: ADR-0012, project coding rules, API auth, test plan
- 2026-12-08 22:57 — checkpoint cp-3: Add ADR-0012 AntD+Tailwind, project coding rules, API auth fix, test plan
- 2026-12-08 22:52 — checkpoint cp-2: Confirm SA assumptions; add ADR-0010 layering+Facade, ADR-0011 cache
- 2026-12-08 22:41 — checkpoint cp-1: SA docs drafted: SOLUTION, ADR 0002-0009, modules, design system
- 2026-12-08 22:40 — checkpoint cp-1: SA docs drafted: SOLUTION, ADR-0002..0009, modules, structure, data-model, design system
- 2026-12-08 22:29 — started on docs/TASK-004-sa-kien-truc-giai-phap-hrm-pig (base: develop @ 1b41380)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-08 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
