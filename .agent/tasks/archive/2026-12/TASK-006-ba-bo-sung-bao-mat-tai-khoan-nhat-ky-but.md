---
id: TASK-006
title: BA bo sung: bao mat tai khoan, nhat ky, but danh hoa, du lieu dau ky
status: done
type: docs
priority: P2
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: []
assignee:
branch: docs/TASK-006-ba-bo-sung-bao-mat-tai-khoan-nhat-ky-but
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-09
done: 2026-12-09
---
# TASK-006 — BA bo sung: bao mat tai khoan, nhat ky, but danh hoa, du lieu dau ky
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
Bổ sung BA cho phạm vi phát sinh từ SA/AppSec: bảo mật tài khoản (bù cho việc chưa có MFA), tự khoá tài khoản khi nghỉ việc,
tra cứu nhật ký truy cập, bút danh hoá + tra lại danh tính (ADR-0015), nhập dữ liệu đầu kỳ khi go-live.

Source: câu hỏi "còn gì cần BA phân tích không?" và trả lời "làm theo đề xuất" của người dùng, 2026-12-09; THREAT-MODEL.md (SEC-18, SEC-20).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — vai trò mới Kiểm toán, Quản trị dữ liệu (BR-42, BR-43); tách khỏi Quản trị hệ thống
- [x] Data & validation — BR-39 (mật khẩu), BR-44 (file đầu kỳ), docs/ba/data-model.md (3 thực thể mới)
- [x] Edge cases — nhập lại không trùng (BR-44), huỷ nghỉ việc trước ngày hiệu lực (BR-41), lọc nhật ký tối đa 12 tháng
- [x] Errors — exception flows UC-30…UC-33; AC negative trong US-49…US-53
- [x] Numbers — 10 năm bút danh hoá, 12 tháng IP/GPS, xem danh tính 5 phút, lý do ≥ 10 ký tự
- [x] State — tài khoản: hoạt động → khoá (nghỉ việc) (BR-41); không thêm máy trạng thái khác
- [x] Integrations — email cảnh báo qua SMTP (notification); sự kiện nghỉ việc từ employee → identity
- [x] Scope — chỉ tài liệu BA; KHÔNG MFA (R-01), KHÔNG quản lý sự đồng ý (R-02)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given vòng hỏi 5 đã trả lời When chạy `.agent/scripts/kit-trace` Then 0 lỗi và US-49…US-53, UC-30…UC-33, FR-59…FR-67, BR-39…BR-44 nối với nhau trong RTM
- [x] AC2 — Given 4 use case mới có sơ đồ When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ render được

## Out of scope
- MFA, quản lý sự đồng ý (rủi ro chấp nhận ở TASK-005). Đầu vào còn treo: file máy chấm công, mẫu file ngân hàng, bộ số liệu lương, dữ liệu as-is.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-ba bổ sung: vòng hỏi 5 (câu 25–30, BRIEF) → UC-30…UC-33 + US-49…US-53 (kit-new) → FR-59…FR-67, BR-39…BR-44 → RTM, story map,
use-case README, data-model BA, stakeholders; US-10 sửa chính sách mật khẩu theo BR-39; modules.md thêm bảng; đổi tên bảng
tái định danh sang `emp_reidentification` cho đúng tiền tố module.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-006.md (create: .agent/scripts/kit-new testplan TASK-006) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
4 use case, 5 story, 9 FR, 6 BR mới; RTM/story map/README/data-model/stakeholders cập nhật. Nhánh xếp chồng trên TASK-005 (PR #5).
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 09:47 — finished, PR to develop
- 2026-12-09 09:47 — checkpoint cp-1: BA: US-49..US-53, UC-30..UC-33, BR-39..BR-44
- 2026-12-09 09:41 — started on docs/TASK-006-ba-bo-sung-bao-mat-tai-khoan-nhat-ky-but (base: develop @ 0122c34)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
