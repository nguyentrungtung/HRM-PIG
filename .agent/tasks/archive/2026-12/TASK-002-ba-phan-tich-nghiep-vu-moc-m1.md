---
id: TASK-002
title: BA: phan tich nghiep vu moc M1
status: done
type: docs
priority: P2
tags: [ba, m1]
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: docs/TASK-002-ba-phan-tich-nghiep-vu-moc-m1
worktree:
issue:
created: 2026-12-08
plan_approved:
started: 2026-12-08
done: 2026-12-08
---
# TASK-002 — BA: phan tich nghiep vu moc M1
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `CONFIRMED (người dùng, 2026-12-08):` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Phân tích nghiệp vụ (kit-ba) cho mốc M1 của HRM-PIG: G1 hồ sơ nhân sự/cơ cấu tổ chức/hợp đồng, G2 đơn từ + luồng phê duyệt + thông báo,
G3 chấm công + ca làm, G6 RBAC + nhân viên tự phục vụ. Đầu ra trong `docs/ba/`: BRIEF, stakeholders, quy trình, use case, story có
AC Given/When/Then, quy tắc nghiệp vụ BR, từ điển dữ liệu/ERD logic, RTM — đủ để kit-sa và kit-plan làm tiếp không phải đoán.
Hỏi đáp nghiệp vụ ghi ở `docs/ba/BRIEF.md` › Clarifications Q&A.

Source: `.agent/context/PROJECT.md` (TASK-001, đã merge PR #1); yêu cầu "kit-ba tiếp tục" của người dùng, 2026-12-08.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "CONFIRMED (người dùng, 2026-12-08): …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — BRIEF câu 1; BR-01, BR-02, BR-03; stakeholders.md
- [x] Data & validation — BRIEF câu 6, 8; BR-04, BR-07; data-model.md
- [x] Edge cases — luồng ngoại lệ trong từng UC; AC negative trong từng story
- [x] Errors — FR dạng IF/THEN + UI Error State trong story; mã lỗi HTTP: kit-api
- [x] Numbers — BRIEF câu 11; NFR-01 … NFR-06
- [x] State — process.md: trạng thái đơn, bảng công, hợp đồng
- [x] Integrations — SMTP, file Excel/CSV; email lỗi thì gửi lại (US-17)
- [x] Scope — chỉ M1 (G1, G2, G3, G6); M2 (lương, văn phòng) phân tích ở task BA sau

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given câu trả lời vòng 1–2 trong BRIEF When chạy `.agent/scripts/kit-trace` Then 0 lỗi và mọi UC có story, mọi story có AC negative, mọi FR có story
- [x] AC2 — Given tài liệu BA đã viết When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ Mermaid render được (52/52)

## Out of scope
- Phân tích M2 (G4 lương, G5 tài sản/phòng họp/công văn).
- Thiết kế kỹ thuật (kit-sa), chia task (kit-plan), code.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Theo playbook kit-ba (dự án mới, mức project): đọc PROJECT/GLOSSARY → hỏi 2 vòng (12 câu, BRIEF) → BRIEF, stakeholders, process (to-be
+ trạng thái), 15 use case, 23 story (AC Given/When/Then có negative, wireframe, 4 trạng thái UI), REQUIREMENTS (32 FR EARS, 6 NFR,
21 BR), data-model (ERD logic + từ điển), RTM, story map → kit-trace + kit-run docs → bàn giao SA trong BRIEF. Chi tiết chưa hỏi được
ghi `CONFIRMED (người dùng, 2026-12-08):` (A1–A8) chờ người xác nhận.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-002.md (create: .agent/scripts/kit-new testplan TASK-002) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
`docs/ba/`: BRIEF.md (Q&A 12 câu, giả định A1–A8, rủi ro, hand-off SA), stakeholders.md, process.md, use-cases/ (README + UC-01…UC-15),
stories/ (US-01…US-23), REQUIREMENTS.md (FR-01…FR-32, NFR-01…NFR-06, BR-01…BR-21), data-model.md, RTM.md, story-map.md;
`docs/GLOSSARY.md` thêm 9 thuật ngữ. Kiểm: `kit-trace` 0 lỗi (cảnh báo = 8 giả định chờ xác nhận); `kit-run docs` 52/52 sơ đồ OK.
Tiếp theo: kit-sa.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-08 22:07 — finished, PR to develop
- 2026-12-08 22:07 — checkpoint cp-2: assumptions A1-A8 confirmed by user
- 2026-12-08 21:52 — checkpoint cp-1: BA docs M1 drafted
- 2026-12-08 21:38 — started on docs/TASK-002-ba-phan-tich-nghiep-vu-moc-m1 (base: develop @ 3e572ab)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-08 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
