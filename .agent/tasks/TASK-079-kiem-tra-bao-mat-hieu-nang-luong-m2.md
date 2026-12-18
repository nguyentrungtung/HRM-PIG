---
id: TASK-079
title: Kiểm tra bảo mật, hiệu năng, lương M2
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-070, TASK-071, TASK-072, TASK-073, TASK-076, TASK-077, TASK-078, TASK-045]
assignee:
branch: feature/TASK-079-kiem-tra-bao-mat-hieu-nang-luong-m2
worktree: ../HRM-TASK-079
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-18
done:
---
# TASK-079 — Kiểm tra bảo mật, hiệu năng, lương M2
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
Kiểm tra bảo mật, hiệu năng và độ chính xác nghiệp vụ trước release mốc M2:
1. Đối chiếu 100% số liệu tính lương (BHXH, BHYT, BHTN, thuế TNCN, thực lĩnh) khớp tới đơn vị đồng với bộ số liệu đối chiếu từ HR (`NFR-08`).
2. Đo hiệu năng lập/tính kỳ lương 5.000 nhân viên đạt mục tiêu < 5 phút (`SOLUTION.md` Q4).
3. Rà soát bảo mật cho các module M2 (`payroll`, `calendar`, `correspondence`, `onboarding`, bút danh hoá `SEC-18`, khoá `APP_REID_KEY`, xem xét lại rủi ro `R-01` MFA trước go-live M2), chạy `kit-sec-scan` và xác nhận `docs/ba/RTM.md` cho toàn bộ M1+M2 không còn ô trống ở các phần trong phạm vi.

Source: NFR-08 (`docs/ba/REQUIREMENTS.md`), `docs/ba/RTM.md`, `docs/architecture/SOLUTION.md` (§2 Q4, §9), `docs/security/THREAT-MODEL.md` (`SEC-18`, `R-01`), `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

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
- [ ] AC1 — Given bộ số liệu lương đối chiếu do HR cung cấp When chạy bộ test đối chiếu trên công thức và bảng BH/thuế tương ứng Then 100% khoản của mọi nhân viên mẫu khớp tới đơn vị đồng (`NFR-08`)
- [ ] AC2 — Given tập dữ liệu 5.000 nhân viên và bảng công đã chốt When chạy job lập kỳ lương `jobs:payroll` Then thời gian xử lý hoàn tất dưới 5 phút và không lỗi
- [ ] AC3 — Given bản dựng đủ các module M2 When chạy `kit-sec-scan` và rà soát bảo mật trường nhạy cảm lương, `APP_REID_KEY` (`SEC-18`) Then không còn cảnh báo High chưa xử lý và quyết định `R-01` được cập nhật
- [ ] AC4 — Given phạm vi M1+M2 (trừ `US-38` deferred) When rà soát `docs/ba/RTM.md` Then mọi dòng trong phạm vi đều có Task và Test case pass

## Out of scope
- Xây dựng tính năng mới ngoài phạm vi M2 hoặc `US-38` kiểm kê tài sản (đã hoãn sang giai đoạn sau).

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
<!-- Link docs/qa/TASK-079.md (create: .agent/scripts/kit-new testplan TASK-079) — part of the plan the human approves (size S: before verify).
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
- 2026-12-18 14:18 — started in worktree ../HRM-TASK-079 on feature/TASK-079-kiem-tra-bao-mat-hieu-nang-luong-m2 (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
