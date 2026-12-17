---
id: TASK-075
title: Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-074]
assignee:
branch: feature/TASK-075-luong-ho-so-luong-va-nhap-du-lieu-dau-ky
worktree: ../HRM-TASK-075
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-17
done:
---
# TASK-075 — Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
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
Lưu trữ và quản lý thông tin lương theo ngày hiệu lực của từng nhân viên (`pay_employee_salary` — lương cơ bản, lương đóng BH, phụ cấp, số người phụ thuộc, tài khoản nhận lương; mã hoá trường nhạy cảm theo BR-03, che/chặn người không có quyền nhạy cảm và ghi `audit_log`), dựng tab Lương trên hồ sơ nhân sự, đồng thời mở rộng chức năng Nhập dữ liệu đầu kỳ (phần 2) để nhập file Excel all-or-nothing idempotent cho Thông tin lương và Tài sản đang cấp phát (qua `AssetFacade`).

Source: US-33 (`docs/ba/stories/US-33-thong-tin-luong-cua-nhan-vien.md`), US-53 (`docs/ba/stories/US-53-nhap-du-lieu-dau-ky.md`), UC-20 (`docs/ba/use-cases/UC-20-tinh-duyet-va-chot-ky-luong.md`), UC-33 (`docs/ba/use-cases/UC-33-nhap-du-lieu-dau-ky.md`), BR-03, BR-08, BR-28, BR-44, FR-44, FR-67 (`docs/ba/REQUIREMENTS.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given X có lương cơ bản 10.000.000 từ 01/01 và 12.000.000 từ 01/04 When lập kỳ lương tháng 4 hoặc tra cứu mức lương hiệu lực tháng 4 Then dùng 12.000.000
- [ ] AC2 — Given tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở tab Lương của nhân viên Then không thấy số liệu (negative)
- [ ] AC3 — Given tôi có quyền nhạy cảm và mở thông tin lương nhân viên X When tải dữ liệu thành công Then có bản ghi nhật ký truy cập dữ liệu nhạy cảm (`audit_log`)
- [ ] AC4 — Given tôi đã nhập file thông tin lương đầu kỳ When nhập lại cùng file Then không tạo bản ghi trùng (idempotent theo khoá)
- [ ] AC5 — Given file Excel tài sản đầu kỳ hợp lệ 50 dòng gắn người giữ theo mã nhân viên When tôi nhập dữ liệu đầu kỳ tài sản Then 50 tài sản được tạo/cập nhật không trùng và ghi nhật ký nhập

## Out of scope
- Bộ máy công thức AST và bảng BH/thuế (thuộc `TASK-074`).
- Lập, duyệt, chốt kỳ lương và xuất phiếu lương (thuộc `TASK-076`).
- Nhập hợp đồng và quỹ phép đầu kỳ (đã làm ở `TASK-036`).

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
<!-- Link docs/qa/TASK-075.md (create: .agent/scripts/kit-new testplan TASK-075) — part of the plan the human approves (size S: before verify).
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
- 2026-12-17 09:56 — started in worktree ../HRM-TASK-075 on feature/TASK-075-luong-ho-so-luong-va-nhap-du-lieu-dau-ky (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
