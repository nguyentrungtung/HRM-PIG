---
id: TASK-055
title: Tài liệu module identity, organization, shared
status: done
type: docs
priority: P1
tags: [docs, modules]
size: M
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: docs/TASK-055-tai-lieu-module-identity-organization-sh
worktree:
issue:
created: 2026-12-11
plan_approved:
started: 2026-12-11
done: 2026-12-11
---
# TASK-055 — Tài liệu module identity, organization, shared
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
Source: yêu cầu của người dùng, 2026-12-11 (chat, "làm đi" sau TASK-054); `docs/modules/README.md` ghi identity,
organization, shared "chưa có — viết bù".
- Đã đọc: API công khai và Javadoc của 3 module, controller (endpoint + `@PreAuthorize`), enum mã lỗi, migration (bảng,
  unique, RLS), `router.tsx`, tag trong `openapi.yaml`, `LESSONS.md`. Khuôn theo `docs/modules/employee.md`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — who, which role, what if unauthorized — n/a: chỉ viết tài liệu
- [x] Data & validation — fields, types, required, limits, uniqueness, defaults — ràng buộc lấy từ migration và DTO, không suy đoán
- [x] Edge cases — empty, max size, duplicates, concurrency, partial failure, retries/idempotency — tên cache khai mà chưa dùng → ghi rõ 'chưa dùng'
- [x] Errors — what the user/caller sees for each failure (status, message) — n/a: tài liệu
- [x] Numbers — volumes, latency, timeouts, page sizes, retention — n/a
- [x] State — allowed states and transitions — vòng đời tài khoản PENDING → ACTIVE → DISABLED
- [x] Integrations — who calls whom, contract owner, other side down — n/a: tài liệu
- [x] Scope — what is explicitly NOT part of this task — không đổi code; không viết lại employee.md, audit.md

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given docs/modules thiếu identity, organization, shared When đọc docs/modules/README.md Then cả ba có file riêng (mục đích, dữ liệu, ràng buộc + lỗi, API + quyền, API cho module khác, điểm dễ sai) và index trỏ tới
- [x] AC2 — Given tài liệu mới When chạy kit-run docs và đối chiếu với code Then không lỗi; mỗi endpoint, mã lỗi, bảng nêu trong tài liệu có trong code

## Out of scope
- Đổi code ứng dụng (kể cả cache khai mà chưa dùng, `OrganizationPermissions.MANAGE` chỉ cho quản trị hệ thống).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Đọc code từng module (API công khai, service, controller, migration, router) → viết theo khuôn employee.md → đối chiếu lại từng khẳng định với code (đã sửa: tag OpenAPI, cache chưa dùng, nội dung migration baseline).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-055.md (create: .agent/scripts/kit-new testplan TASK-055) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-055.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Viết identity.md, organization.md, shared.md; sửa index.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- Thêm `docs/modules/identity.md`, `organization.md`, `shared.md`; `docs/modules/README.md` trỏ tới cả ba.
- Kiểm: đối chiếu từng endpoint, mã lỗi, ràng buộc với code; `kit-run docs`.
- Phát hiện khi viết (chưa sửa, chỉ ghi lại): tên cache `org-unit-tree`, `company-settings`, `leave-types` khai mà chưa dùng;
  ghi công ty/đơn vị vẫn chỉ cho quản trị hệ thống dù đã có quyền `ORGANIZATION:*`.
- `kit-new module-doc` thêm dòng 2 cột vào index 3 cột của HRM → đã sửa tay index.
- Sửa 2 test frontend chập chờn chặn push (hook pre-push): chờ trang lazy lần đầu bằng `FIRST_LOAD` —
  `employee.test.tsx` (nút "Lưu" của `/nhan-su/moi`) và `access.test.tsx` ("Menu chính"). Trước đó hỏng khi máy tải nặng;
  sau khi sửa chạy lại xanh.


### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/identity.md`, `docs/modules/organization.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | n/a — không đổi schema |
| API contract | n/a — không đổi endpoint |
| Security / personal data | n/a — chỉ mô tả, không đổi kiểm soát |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ |
| Architecture / module boundaries | n/a — không đổi ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — không giao FR/US mới |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — không có review BLOCKER/MAJOR |
| ADR | n/a — không có quyết định mới |

## Risks / rollback notes

## Progress log
- 2026-12-11 14:21 — finished, PR to develop
- 2026-12-11 14:17 — checkpoint cp-3: wait FIRST_LOAD for lazy routes in employee and access tests
- 2026-12-11 14:13 — finished, PR to develop
- 2026-12-11 13:58 — checkpoint cp-2: review recorded
- 2026-12-11 13:58 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent (self-review: every endpoint, error code, table and cache claim re-checked against code) [code df32c0a0fc6a]
- 2026-12-11 13:57 — checkpoint cp-1: module docs identity, organization, shared
- 2026-12-11 13:51 — started on docs/TASK-055-tai-lieu-module-identity-organization-sh (base: develop @ aaa0854)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
