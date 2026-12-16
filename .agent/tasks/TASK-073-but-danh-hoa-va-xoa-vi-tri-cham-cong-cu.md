---
id: TASK-073
title: Bút danh hoá và xoá vị trí chấm công cũ
status: in-progress
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G6
change: 
depends_on: [TASK-067]
assignee:
branch: feature/TASK-073-but-danh-hoa-va-xoa-vi-tri-cham-cong-cu
worktree: ../HRM-TASK-073
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done:
---
# TASK-073 — Bút danh hoá và xoá vị trí chấm công cũ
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
Cài đặt cơ chế bút danh hoá (pseudonymization) hồ sơ nhân sự nghỉ việc lâu năm (mặc định 10 năm theo cấu hình công ty) với bảng `emp_reidentification` mã hoá AES-256-GCM bằng khoá riêng `APP_REID_KEY`, màn hình tra lại danh tính chỉ dành cho vai trò Quản trị dữ liệu (`privacy.reidentify`, tách biệt khỏi Quản trị hệ thống, nhập lý do ≥ 10 ký tự, hiện 5 phút, ghi `audit_log`), giới hạn quyền xem giấy tờ không bắt buộc của người nghỉ > 2 năm, và job hằng tháng xoá IP/toạ độ chấm công sau 12 tháng kể từ khi chốt kỳ công.

Source: US-52 (`docs/ba/stories/US-52-but-danh-hoa-va-tra-lai-danh-tinh.md`), UC-32 (`docs/ba/use-cases/UC-32-but-danh-hoa-va-tra-lai-danh-tinh.md`), BR-43, FR-64, FR-65, FR-66 (`docs/ba/REQUIREMENTS.md`); ADR-0015 (`docs/adr/0015-luu-vinh-vien-va-but-danh-hoa.md`); SEC-18 (`docs/security/THREAT-MODEL.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given X nghỉ việc 01/03/2016 và công ty cấu hình 10 năm When job chạy sau 01/03/2026 Then họ tên, CCCD, ngày sinh, SĐT, email, địa chỉ, STK, MST, số BHXH của X được thay bằng mã PSN và số liệu công/lương vẫn giữ
- [ ] AC2 — Given tôi có vai trò Quản trị dữ liệu When nhập mã PSN của X và lý do "Toà án yêu cầu cung cấp" Then thấy danh tính X trong 5 phút và có bản ghi nhật ký kèm lý do
- [ ] AC3 — Given tôi là Quản trị hệ thống (không có vai trò Quản trị dữ liệu) When mở màn hình tra danh tính Then hệ thống từ chối (negative)
- [ ] AC4 — Given lượt chấm công của kỳ công đã chốt 13 tháng trước When job xoá dữ liệu vị trí chạy Then IP và toạ độ bị xoá, giờ chấm công giữ nguyên

## Out of scope
- Xoá vĩnh viễn hồ sơ, hợp đồng, bảng công, bảng lương (ADR-0015 quy định lưu vĩnh viễn và bút danh hoá).
- Thủ tục pháp chế xác nhận thời hạn lưu trữ (R-03 do con người xác nhận ngoài code).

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
<!-- Link docs/qa/TASK-073.md (create: .agent/scripts/kit-new testplan TASK-073) — part of the plan the human approves (size S: before verify).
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
- 2026-12-16 20:32 — started in worktree ../HRM-TASK-073 on feature/TASK-073-but-danh-hoa-va-xoa-vi-tri-cham-cong-cu (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
