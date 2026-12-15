---
id: TASK-066
title: Xoá ngày kết thúc khi đổi hợp đồng sang không xác định thời hạn
status: done
type: bugfix
priority: P2
tags: []
size: S
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: bugfix/TASK-066-xoa-ngay-ket-thuc-khi-doi-hop-dong-sang
worktree: ../HRM-TASK-066
issue:
created: 2026-12-15
plan_approved:
started: 2026-12-15
done: 2026-12-15
---
# TASK-066 — Xoá ngày kết thúc khi đổi hợp đồng sang không xác định thời hạn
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
Source: yêu cầu của Tùng Nguyễn, 2026-12-15 (CodeRabbit MINOR trên PR #48, ghi ở STATE "Next up").
Trong `ContractForm`, khi đổi loại hợp đồng sang "Không xác định thời hạn" (INDEFINITE), ô "Đến ngày" bị khoá nhưng vẫn hiện ngày cũ.
Dữ liệu gửi lên đã đúng (`toRequest` gửi `endDate: null`), nhưng người nhập thấy một ngày kết thúc không còn hiệu lực — dễ hiểu nhầm.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: giữ nguyên quyền sửa hợp đồng hiện có
- [x] Data & validation — giữ periodRule; chỉ xoá phần tử cuối của period
- [x] Edge cases — đổi lại sang loại có thời hạn thì ô Đến ngày trống, người dùng nhập lại
- [x] Errors — n/a: không có lỗi mới
- [x] Numbers — n/a
- [x] State — n/a: không đổi trạng thái hợp đồng
- [x] Integrations — n/a: chỉ frontend
- [x] Scope — chỉ ContractForm

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Cho hợp đồng có ngày kết thúc, When người dùng đổi loại sang "Không xác định thời hạn" Then ô "Đến ngày" bị khoá và trống, và hợp đồng lưu với `endDate: null`.

## Out of scope

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Trong `ContractForm.tsx` thêm `onValuesChange` cho `Form`: khi `type` đổi thành INDEFINITE, đặt `period` = `[start, null]` (giữ ngày bắt đầu). Test trước trong `contracts.test.tsx`.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-066.md (create: .agent/scripts/kit-new testplan TASK-066) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
[docs/qa/TASK-066.md](../../docs/qa/TASK-066.md) — TC-01 viết trước, đã thấy đỏ (ô Đến ngày vẫn hiện 30/06/2027) rồi xanh.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
`ContractForm` xoá ngày kết thúc khỏi `period` khi loại đổi sang INDEFINITE (giữ ngày bắt đầu); ô Đến ngày bị khoá và trống. Kiểm: test mới trong `contracts.test.tsx`, 18/18 test module employee, eslint, tsc, prettier.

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
- 2026-12-15 15:02 — finished, PR to develop
- 2026-12-15 14:56 — finished, PR to develop
- 2026-12-15 14:51 — checkpoint cp-2: record review and update STATE
- 2026-12-15 14:47 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — tự review diff (onValuesChange chỉ chạy khi người dùng đổi; giữ ngày bắt đầu) [code c7ecb2f944df]
- 2026-12-15 14:45 — checkpoint cp-1: clear the end date when a contract becomes indefinite
- 2026-12-15 14:43 — started in worktree ../HRM-TASK-066 on bugfix/TASK-066-xoa-ngay-ket-thuc-khi-doi-hop-dong-sang (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-15 — merged in PR #51 (merge commit eadf594); closed and archived
- 2026-12-15 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
