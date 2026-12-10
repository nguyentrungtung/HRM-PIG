---
id: TASK-048
title: Nâng agent-kit lên 0.26.0 (ngân sách task từ project.yaml)
status: in-progress
type: chore
priority: P2
tags: []
size: S
template: 3
goal_ref: G?
change: 
depends_on: []
assignee:
branch: chore/TASK-048-nang-agent-kit-len-0-26-0-ngan-sach-task
worktree:
issue:
created: 2026-12-10
plan_approved:
started: 2026-12-10
done:
---
# TASK-048 — Nâng agent-kit lên 0.26.0 (ngân sách task từ project.yaml)
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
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
Source: yêu cầu của Tùng Nguyễn, 2026-12-10 — "merge xong rồi, chạy kit upgrade cho HRM đi" (agent-kit PR #18 đã merge, bản 0.26.0).
Vấn đề: HRM đã nâng `size_loc_m` lên 2000 trong `.agent/project.yaml` (2026-12-09), nhưng playbook `kit-plan`, `workflow.md`,
`_TEMPLATE.md` của kit 0.25.0 vẫn ghi cứng "150–350, budget 500", nên agent vẫn chia task nhỏ. Audit log (`.agent/local/audit.jsonl`)
ghi 6 lần commit checkpoint bị chặn vì subject > 100 ký tự và 3 lần guard chặn nhầm script ghi tài liệu có chữ sudo/.env.
Kit 0.26.0 sửa các điểm đó; task này kéo bản mới về HRM và đồng bộ tài liệu sống (ROADMAP, STATE) với ngân sách 2000.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: công cụ cho agent/dev, không có người dùng cuối
- [x] Data & validation — `project.yaml` giữ ngân sách hiện có (S 300 · M 2000 · checkpoint 500), thêm `size_test_pct` 50 và `size_test_regex`
- [x] Edge cases — file người dùng đã sửa (`AGENTS.md`, `ci.yml`, `ROADMAP.md`) nhận bản kit qua `*.kit-new`, gộp tay
- [x] Errors — n/a: không đổi hành vi sản phẩm
- [x] Numbers — ngân sách giữ như người dùng đặt 2026-12-09 (M 2000)
- [x] State — n/a
- [x] Integrations — CI: giữ `trivy-action` pin theo commit SHA (TASK-011), không lấy tag `0.28.0` của bản kit
- [x] Scope — chỉ nâng kit và đồng bộ ROADMAP/STATE; không đổi code sản phẩm

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given kit 0.26.0 đã cài, When mở phiên (`kit-context --brief`), Then dòng ngân sách in "S ≤ 300 · M ≤ 2000 · checkpoint every 500 · tests count 50%"
- [x] AC2 — Given playbook đã nâng, When agent đọc `kit-plan`/`workflow.md`/`AGENTS.md`, Then không còn số cứng "150–350"/"budget 500", chỉ có tên khoá `size_loc_*`
- [x] AC3 — Given một heredoc `cat > file <<'EOF'` ghi văn bản có chữ sudo/.env, When agent chạy, Then guard-bash cho qua; còn heredoc kèm lệnh chạy sau `EOF` thì vẫn chặn
- [x] AC4 — Given message checkpoint dài hơn 100 ký tự, When `kit-task checkpoint`, Then commit thành công với subject đã cắt "..." và message đủ trong body

## Out of scope
Code sản phẩm; TASK-010 vẫn ở `status: review` dù PR #11 đã merge — để người xử lý khi archive.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. `kit upgrade .` từ kit 0.26.0 (`~/.local/bin/kit`) trên nhánh task.
2. Gộp `*.kit-new`: `AGENTS.md` lấy bản kit (khác đúng hai đoạn: duyệt plan trong chat, ngân sách từ `project.yaml`; §7 giữ nguyên);
   `.github/workflows/ci.yml` giữ bản HRM (trivy pin SHA); `docs/plan/ROADMAP.md` giữ bản HRM (bản kit là template trống).
3. Đồng bộ ROADMAP (trạng thái TASK-009/046/010/011/012/013 → done, rủi ro ngân sách 2000, MinIO → Garage theo ADR-0018) và STATE (2000).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-048.md (create: .agent/scripts/kit-new testplan TASK-048) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
- Kit 0.25.0 → 0.26.0: hooks (`guard-bash`, `guard-files`, `post-edit`, `session-start`, `stop-gate`), `kit-task`, `kit-context`, `kit-new`,
  `lib.sh`, playbook `kit-plan`/`kit-task`, `workflow.md`, `_TEMPLATE.md`, `tasks/README.md`, `planner`, `.claude/settings.json`; `project.yaml`
  thêm `size_test_pct`, `size_test_regex`.
- Kiểm tra: `kit-context --brief` in "S ≤ 300 · M ≤ 2000 · checkpoint every 500 · tests count 50%" (AC1); `grep` không còn "150–350"
  trong playbook (AC2); heredoc ghi ghi chú có chữ sudo/.env chạy được, cùng heredoc kèm `echo` sau `EOF` bị chặn (AC3);
  checkpoint cp-1 commit được với subject cắt "..." (AC4).
- Docs: `docs/plan/ROADMAP.md`, `.agent/memory/STATE.md` đồng bộ ngân sách 2000 và trạng thái task đã merge.

## Risks / rollback notes

## Progress log
- 2026-12-10 10:50 — checkpoint cp-2: record plan, ACs and result of the kit 0.26.0 upgrade
- 2026-12-10 10:48 — checkpoint cp-1: upgrade agent-kit to 0.26.0, merge AGENTS.md, keep pinned trivy in CI, sync roadmap and state
- 2026-12-10 10:46 — started on chore/TASK-048-nang-agent-kit-len-0-26-0-ngan-sach-task (base: develop @ 440331c)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-10 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
