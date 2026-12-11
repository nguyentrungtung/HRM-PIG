---
id: TASK-054
title: Nâng agent-kit lên 0.27 và thêm module obsidian
status: done
type: chore
priority: P1
tags: [agent-kit, docs]
size: M
template: 3
goal_ref: G?
change: 
depends_on: []
assignee:
branch: chore/TASK-054-nang-agent-kit-len-0-27-va-them-module-o
worktree:
issue:
created: 2026-12-11
plan_approved:
started: 2026-12-11
done: 2026-12-11
---
# TASK-054 — Nâng agent-kit lên 0.27 và thêm module obsidian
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
Source: yêu cầu của người dùng, 2026-12-11 (chat) — HRM không có gate cho tài liệu module, daily, bài học; agent-kit gốc đã có ở 0.27.
- Đã đọc: HRM `kit.lock` = 0.25.0; agent-kit 0.27.0 (gate Docs impact, LESSONS từ review, `kit-new module-doc`,
  `kit-daily --missing`) nằm trên nhánh chưa push, nay đã merge (agent-kit PR #19, `983c0a1`).
- HRM đã tự làm một phần bằng luật `.agent/rules/project/documentation.md` (10/12), nhưng không có gate nên TASK-050…052 không bị kiểm.
- Module `obsidian` (`kit-kb`) có trong agent-kit nhưng HRM chưa cài.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — who, which role, what if unauthorized — n/a: công cụ dev, không đổi quyền của ứng dụng
- [x] Data & validation — fields, types, required, limits, uniqueness, defaults — n/a: không đổi dữ liệu ứng dụng
- [x] Edge cases — empty, max size, duplicates, concurrency, partial failure, retries/idempotency — file HRM đã sửa tay → `*.kit-new`, gộp tay
- [x] Errors — what the user/caller sees for each failure (status, message) — n/a: không đổi hành vi ứng dụng
- [x] Numbers — volumes, latency, timeouts, page sizes, retention — n/a
- [x] State — allowed states and transitions — task đang làm (template 3) giữ gate cũ; task mới template 4
- [x] Integrations — who calls whom, contract owner, other side down — CI chạy `kit-task verify` với kit mới
- [x] Scope — what is explicitly NOT part of this task — không viết bù docs module identity/organization/shared; không cài vault/lịch harvest (người làm trên máy)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given HRM ở kit 0.25 When chạy `kit upgrade` + `kit add obsidian` Then `kit.lock` ghi 0.27.0, có module obsidian và không còn file `*.kit-new`
- [x] AC2 — Given task mới tạo sau nâng cấp When `kit-task new` Then task có `template: 4` và bảng `### Docs impact` (thêm dòng BA của HRM)

## Out of scope
- Viết bù `docs/modules/` identity, organization, shared (task riêng).
- `kit-kb init/register/schedule` — người chạy một lần trên máy.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. Cập nhật agent-kit `main` (0.27.0), chạy `kit upgrade .` rồi `kit add obsidian --dir .`.
2. Gộp `*.kit-new`: `AGENTS.md` lấy bản kit (luồng duyệt plan trong chat, ngân sách đọc từ `project.yaml`; số 6000 vẫn ở `project.yaml`);
   `docs/README.md` gộp tay (giữ ADR-0019, thêm `kit-new module-doc`); `ci.yml` giữ bản HRM (trivy-action pin SHA v0.36.0, mới hơn
   tag 0.28.0 của kit); `docs/plan/ROADMAP.md` giữ bản HRM (kế hoạch thật).
3. `_TEMPLATE.md`: thêm dòng `BA (docs/ba/RTM.md)` vào bảng Docs impact theo luật dự án.
4. `kit-daily --missing`, `kit-run check`, checkpoint.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
Chỉ giữ luật viết tay của HRM — loại vì không có gate, task 050–052 đã bỏ qua được.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
.agent/ (scripts, hooks, rules, skills, template), `.claude/settings.json`, `.claude/skills/kit-kb`, `AGENTS.md`, `docs/README.md`.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
Hook/gate mới chặn nhầm task đang làm → task template 3 giữ gate cũ. Rollback: `kit-task rollback` về `kit/TASK-054/base`.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. upgrade + gộp kit-new 2. thêm obsidian 3. kiểm tra + checkpoint

## 4. Test plan
<!-- Link docs/qa/TASK-054.md (create: .agent/scripts/kit-new testplan TASK-054) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-054.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Upgrade 0.25 → 0.27, gộp kit-new, thêm obsidian, dòng BA trong template.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
- agent-kit 0.25.0 → 0.27.0 (`kit upgrade .`), thêm module `obsidian` (`kit add obsidian`): `kit-kb`, playbook `kit-kb`,
  plugin context/doctor. Task mới dùng `template: 4` với bảng Docs impact; HRM thêm dòng BA (`docs/ba/RTM.md`).
- Gộp `*.kit-new`: `AGENTS.md` lấy bản kit; `docs/README.md` gộp tay; `ci.yml` và `docs/plan/ROADMAP.md` giữ bản HRM.
- Kiểm: AC1/AC2 theo `docs/qa/TASK-054.md` (pass); `kit-daily --missing` → không thiếu ngày nào; `kit-run check` OK (8 bước,
  kit-trace 0 lỗi, 11 cảnh báo cũ về module chưa tạo).
- Docs: `docs/README.md` (bản đồ tài liệu). `.agent/rules/project/documentation.md` giữ nguyên theo yêu cầu người dùng.
- Việc sau: viết bù `docs/modules/` identity, organization, shared; người chạy `kit-kb init/register/schedule` một lần trên máy.


## Risks / rollback notes

## Progress log
- 2026-12-11 12:56 — finished, PR to develop
- 2026-12-11 12:54 — checkpoint cp-2: review recorded
- 2026-12-11 12:54 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent (self-review: kit-new merges, settings.json, template row; kit files reviewed in agent-kit PR #19) [code 8457780f5a25]
- 2026-12-11 12:53 — checkpoint cp-1: upgrade agent-kit 0.27, merge kit-new, add obsidian module, BA row in Docs impact
- 2026-12-11 12:27 — started on chore/TASK-054-nang-agent-kit-len-0-27-va-them-module-o (base: develop @ 479fb23)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
