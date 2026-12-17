---
id: TASK-076
title: Lương: kỳ lương, duyệt chốt và phiếu lương
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-074, TASK-075, TASK-067]
assignee:
branch: feature/TASK-076-luong-ky-luong-duyet-chot-va-phieu-luong
worktree: ../HRM-TASK-076
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-17
done:
---
# TASK-076 — Lương: kỳ lương, duyệt chốt và phiếu lương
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
Lập, rà soát, duyệt, chốt kỳ lương tháng (`pay_run`, `pay_payslip`) trên nền bảng công đã chốt (`AttendanceFacade`), tính toán theo lô qua Redis Streams `jobs:payroll`, nhập thưởng/khấu trừ và tính lại, trình duyệt qua `WorkflowFacade`, xuất file Excel chi lương ngân hàng (cấu hình cột theo ngân hàng) và cho nhân viên xem/tải PDF phiếu lương (email chỉ báo có phiếu, không chứa số tiền).

Lưu ý đầu vào trước khi bắt đầu bước xuất file ngân hàng và kiểm chứng `NFR-08`: cần lấy **mẫu file chi lương ngân hàng** và **bộ số liệu lương đối chiếu** từ người dùng (đang mở ở `STATE.md`).

Source: US-34 (`docs/ba/stories/US-34-lap-ky-luong-va-ra-soat.md`), US-35 (`docs/ba/stories/US-35-duyet-chot-ky-luong-va-xuat-file-chi-luong.md`), US-36 (`docs/ba/stories/US-36-nhan-vien-xem-phieu-luong.md`), UC-20 (`docs/ba/use-cases/UC-20-tinh-duyet-va-chot-ky-luong.md`), UC-21 (`docs/ba/use-cases/UC-21-xem-phieu-luong.md`), BR-29, BR-30, BR-10, BR-11, FR-42, FR-43, FR-44, FR-45, FR-46 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7, §7c); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given bảng công tháng 3 đã chốt When tôi lập kỳ lương tháng 3 Then mọi nhân viên của công ty có dòng lương tính theo bảng công thức hiện hành
- [ ] AC2 — Given bảng công tháng 4 chưa chốt When tôi lập kỳ lương tháng 4 Then hệ thống báo phải chốt bảng công trước (negative)
- [ ] AC3 — Given tôi nhập thưởng 1.000.000 cho X When bấm Tính lại Then thu nhập chịu thuế và thuế TNCN của X được tính lại
- [ ] AC4 — Given kỳ lương ở Chờ duyệt When người duyệt cuối cùng duyệt Then kỳ ở Đã duyệt và HR được báo
- [ ] AC5 — Given kỳ lương Đã duyệt When HR chốt Then kỳ khoá, phiếu lương phát hành và nút "Xuất file chi lương" bật
- [ ] AC6 — Given kỳ lương đã chốt When HR mở lại không nhập lý do Then hệ thống không cho (negative)
- [ ] AC7 — Given người duyệt từ chối kèm lý do When xử lý Then kỳ về Nháp và HR thấy lý do (negative)
- [ ] AC8 — Given kỳ lương tháng 3 đã chốt When tôi mở Phiếu lương Then thấy chi tiết từng khoản, công, bảo hiểm, thuế, thực lĩnh tháng 3
- [ ] AC9 — Given kỳ lương tháng 4 chưa chốt When tôi mở Phiếu lương Then không thấy tháng 4 (negative)
- [ ] AC10 — Given kỳ lương chốt When hệ thống gửi email Then email chỉ báo đã có phiếu lương, không chứa số tiền (negative)

## Out of scope
- Nộp tự động tờ khai BHXH / thuế cho cơ quan nhà nước (non-goal trong `PROJECT.md`).
- Lương sản phẩm/doanh số (non-goal giai đoạn 2 trong `PROJECT.md`).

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
<!-- Link docs/qa/TASK-076.md (create: .agent/scripts/kit-new testplan TASK-076) — part of the plan the human approves (size S: before verify).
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
- 2026-12-17 22:47 — started in worktree ../HRM-TASK-076 on feature/TASK-076-luong-ky-luong-duyet-chot-va-phieu-luong (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
