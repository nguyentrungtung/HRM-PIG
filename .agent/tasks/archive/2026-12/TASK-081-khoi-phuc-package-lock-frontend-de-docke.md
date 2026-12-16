---
id: TASK-081
title: Khôi phục package-lock frontend để Docker npm ci build được
status: done
type: fix
priority: P1
tags: []
size: S
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: fix/TASK-081-khoi-phuc-package-lock-frontend-de-docke
worktree: ../HRM-TASK-081
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done: 2026-12-16
---
# TASK-081 — Khôi phục package-lock frontend để Docker npm ci build được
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

Source: người dùng yêu cầu 2026-12-16 sau khi rebuild stack dev từ `develop` (a96da20) — `deploy/dev-rebuild.sh` lỗi ở `frontend build: npm ci` "Missing: @floating-ui/dom@1.8.0 from lock file".

- Đọc được: image frontend dùng `node:22-alpine` (npm 10); máy dev dùng npm 11.6.2. Checkpoint 3 của TASK-036 (`158b502`) commit `package-lock.json` bị npm 11 ghi lại, mất mục `node_modules/@floating-ui/dom` (phụ thuộc optional của `@tiptap/extension-bubble-menu`) — đúng lỗi TASK-064 đã sửa.
- Nguyên nhân lặp lại: `cmd_install` trong `.agent/project.yaml` chạy `npm install`, lệnh này ghi lại lock theo npm của máy; checkpoint commit luôn file đó. CI không thấy vì CI cài bằng npm 11.
- `package.json` không đổi từ `158b502^` → lock của `158b502^` là bản đúng; `npm ci --dry-run` trong `node:22-alpine` với bản này: thành công.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: chỉ đổi file lock, lệnh cài đặt và một test; không đụng quyền.
- [x] Data & validation — lock phải có mục cho mọi `dependencies`/`optionalDependencies` của mọi gói đã khoá (điều npm 10 kiểm khi `npm ci`).
- [x] Edge cases — gói lồng (`a/node_modules/b`) tìm ngược lên thư mục cha như npm; `peerDependencies` không bắt buộc có mục.
- [x] Errors — test đỏ liệt kê "gói → phụ thuộc thiếu"; `npm ci` báo lock lệch thay vì tự ghi lại.
- [x] Numbers — n/a.
- [x] State — n/a.
- [x] Integrations — n/a: không gọi hệ thống ngoài (npm registry chỉ khi cài).
- [x] Scope — xem "Out of scope".

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Cho `package-lock.json` trên nhánh, Khi chạy `npm ci` bằng npm 10 (image `node:22-alpine`) và build image frontend, Thì cài đặt thành công và `deploy/dev-rebuild.sh` dựng xong stack (frontend healthy).
- [x] AC2 — Cho một file lock thiếu mục của một phụ thuộc (như `@tiptap/extension-bubble-menu → @floating-ui/dom`), Khi chạy test frontend, Thì test `package-lock.json` đỏ và nêu đúng gói và phụ thuộc thiếu.
- [x] AC3 — Cho người phát triển chạy `kit-run install` (cũng là bước cài của CI), Khi máy dùng npm 11, Thì frontend cài bằng `npm ci` và `package-lock.json` không bị ghi lại.

## Out of scope
- Ép phiên bản npm trên máy dev (`packageManager`, `.nvmrc`) — test AC2 đã bắt được lock lệch bất kể npm nào.
- Thêm gói mới vẫn dùng `npm install <gói>` như thường; test AC2 chặn nếu lock sinh ra thiếu mục.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. `frontend/package-lock.json` ← bản của `158b502^` (sau TASK-064); `package.json` giữ nguyên.
2. `frontend/src/app/__tests__/package-lock.test.ts`: đọc lock (`?raw`), với mỗi gói kiểm mọi `dependencies`/`optionalDependencies` có mục `node_modules/<tên>` ở thư mục của gói hoặc thư mục cha (cách npm tìm).
3. `.agent/project.yaml` `cmd_install`: frontend `npm install` → `npm ci` (không ghi lại lock; CI và máy dev cùng dùng).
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
<!-- Link docs/qa/TASK-081.md (create: .agent/scripts/kit-new testplan TASK-081) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-081.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Test lock (đỏ với lock `158b502`, xanh với lock đã khôi phục) + khôi phục lock + `cmd_install` dùng `npm ci`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- `frontend/package-lock.json` về bản sau TASK-064 (có lại `node_modules/@floating-ui/dom`); `package.json` không đổi.
- Test mới `frontend/src/app/__tests__/package-lock.test.ts`: mọi phụ thuộc của mọi gói đã khoá phải có mục trong lock (đỏ với lock hỏng: `@tiptap/extension-bubble-menu → @floating-ui/dom`; xanh với lock đã sửa).
- `.agent/project.yaml` `cmd_install`: frontend `npm ci` thay `npm install` → `kit-run install` (máy dev và CI) không ghi lại lock nữa.
- Kiểm: `npm ci --dry-run` trong `node:22-alpine` (npm 10.9.9) thành công; `deploy/dev-rebuild.sh` với lock này dựng đủ 8 container healthy (2026-12-16); `kit-run install` xong `package-lock.json` không đổi (`cmp`).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) |n/a — không đổi hành vi module |
| Data model (migrations → data-model doc) |n/a — không có migration |
| API contract |n/a — không đổi API |
| Security / personal data |n/a — không đụng dữ liệu cá nhân |
| Glossary (`docs/GLOSSARY.md`) |n/a — không có thuật ngữ mới |
| Architecture / module boundaries |n/a — không đổi ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) |n/a — sửa hạ tầng build, không có FR/US |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) |.agent/memory/LESSONS.md |
| ADR |n/a — không có quyết định kiến trúc mới |

## Risks / rollback notes
- Thêm gói mới bằng npm 11 vẫn có thể sinh lock thiếu mục; test `package-lock.test.ts` sẽ đỏ trong `kit-run check`/CI. Rollback: revert PR.

## Progress log
- 2026-12-16 17:41 — checkpoint cp-4: refresh review after develop sync
- 2026-12-16 17:41 — Review: TASK-081 BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent self-review after develop sync (task diff unchanged; daily report taken from develop) [code aeec72f2ca20]
- 2026-12-16 17:28 — finished, PR to develop
- 2026-12-16 17:23 — checkpoint cp-3: docs: mark manual test cases
- 2026-12-16 17:21 — checkpoint cp-2: docs: record review
- 2026-12-16 17:21 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent self-review (lock = 158b502^ verbatim; test red on 158b502 lock, green on fix; npm 10.9.9 ci dry-run OK) [code 611f643b8b7d]
- 2026-12-16 17:21 — checkpoint cp-1: fix: restore npm 10 lockfile, lock completeness test, install via npm ci
- 2026-12-16 17:13 — started in worktree ../HRM-TASK-081 on fix/TASK-081-khoi-phuc-package-lock-frontend-de-docke (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
