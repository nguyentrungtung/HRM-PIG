---
id: TASK-021
title: Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-017]
assignee:
branch: feature/TASK-021-nhap-ho-so-nhan-su-tu-excel-hop-dong-lao
worktree:
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-13
done:
---
# TASK-021 — Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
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
Nhập hồ sơ nhân sự từ Excel. Giai đoạn: M1 (docs/plan/ROADMAP.md). Ghi chú: Cần danh sách cột dữ liệu hiện có (đầu vào người dùng) — nếu chưa có, dùng file mẫu do hệ thống định nghĩa.

Source: US-06 (Nhập hồ sơ nhân sự từ Excel, `docs/ba/stories/US-06-nhap-ho-so-nhan-su-tu-excel.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-022 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Hợp đồng lao động và cảnh báo hết hạn.
TASK-022 — Source: US-07 (Quản lý hợp đồng và cảnh báo hết hạn, `docs/ba/stories/US-07-quan-ly-hop-dong-va-canh-bao-het-han.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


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
- [ ] AC1 — Given file mẫu có 1.200 dòng đều hợp lệ When tôi tải lên Then hệ thống tạo 1.200 hồ sơ và báo "Đã nhập 1.200 dòng"
- [ ] AC2 — Given file có dòng 15 thiếu CCCD và dòng 40 trùng email When tôi tải lên Then không hồ sơ nào được tạo và báo cáo lỗi liệt kê dòng 15 cột CCCD, dòng 40 cột Email (negative)
- [ ] AC3 — Given file sai cột so với mẫu When tôi tải lên Then hệ thống từ chối ngay và chỉ ra cột thiếu (negative)
- [ ] AC4 — Given nhân viên X có hợp đồng xác định thời hạn hết hạn ngày 30/06 When tới ngày 31/05 Then hợp đồng có nhãn "Sắp hết hạn" và HR công ty nhận thông báo
- [ ] AC5 — Given X có hợp đồng hiệu lực tới 30/06 When tôi thêm hợp đồng bắt đầu 15/06 Then hệ thống từ chối vì chồng ngày (negative)
- [ ] AC6 — Given tôi chọn loại "xác định thời hạn" When tôi lưu mà không nhập ngày kết thúc Then báo lỗi tại trường ngày kết thúc (negative)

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
<!-- Link docs/qa/TASK-021.md (create: .agent/scripts/kit-new testplan TASK-021) — part of the plan the human approves (size S: before verify).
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
- 2026-12-13 21:18 — started on feature/TASK-021-nhap-ho-so-nhan-su-tu-excel-hop-dong-lao (base: develop @ 7a35172)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
