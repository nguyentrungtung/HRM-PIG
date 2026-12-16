---
id: TASK-080
title: Nâng agent-kit 0.28 và tối ưu Vitest
status: done
type: chore
priority: P1
tags: []
size: S
template: 4
goal_ref: G1
change: 
depends_on: []
assignee:
branch: chore/TASK-080-nang-agent-kit-0-28-va-toi-uu-vitest
worktree: ../HRM-TASK-080
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done: 2026-12-16
---
# TASK-080 — Nâng agent-kit 0.28 và tối ưu Vitest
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
Khi chạy nhiều worktree song song trên HRM, `vitest` mặc định bung quá nhiều worker và đặt `testTimeout: 5000ms` khiến test React/AntD/jsdom bị timeout giả khi tải CPU cao; đồng thời `agent-kit 0.27.0` chạy lại `prepush_checks` ở `checkpoint`/`finish` và chưa bỏ qua code checks cho nhánh `docs-only` ở local lẫn CI.

Task này nâng `HRM` lên `agent-kit 0.28.0` (đã bổ sung local `docs-only`, chống lặp `pre-push`, và khoá tuần tự `parallel_test_jobs: 1` giữa các worktree) và tối ưu cấu hình `frontend/vite.config.ts`.

Source: yêu cầu của người dùng ngày 2026-12-16 ("xử lý cho tôi và cập nhật cho repo agent-kit để các agent sau không gặp vấn đề này"); `agent-kit` PR #22 (`nguyentrungtung/agent-kit`, 0.28.0).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: nâng cấp công cụ workflow & cấu hình test dev/CI, không đổi phân quyền ứng dụng
- [x] Data & validation — n/a: không đổi schema hay dữ liệu nghiệp vụ
- [x] Edge cases — gộp `.kit-new` giữ pin SHA `trivy-action` `v0.36.0` trong `.github/workflows/ci.yml`; kiểm thử `isolate: false` cho thấy `route-error.test.tsx` dùng chung `sessionStorage` bị fail nên bỏ `isolate: false`
- [x] Errors — n/a: không đổi mã lỗi API/UI
- [x] Numbers — `testTimeout: 15_000`, `hookTimeout: 15_000`, `maxWorkers: process.env.CI ? 4 : 2`, `parallel_test_jobs: 1`
- [x] State — n/a: không đổi trạng thái nghiệp vụ
- [x] Integrations — CI GitHub Actions (`.github/workflows/ci.yml`) dùng `kit-ci scope`; các worktree cùng repo dùng chung slot lock trong `git-common-dir`
- [x] Scope — không sửa code sản phẩm hay thêm/bớt test case nghiệp vụ

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given dự án HRM đang ở `agent-kit 0.27.0` When chạy `kit upgrade` lên `0.28.0` và gộp hết file `.kit-new` Then `kit.lock` ghi `0.28.0`, không còn `*.kit-new` và `.github/workflows/ci.yml` có bước `scope` mà vẫn giữ pin `trivy-action` `v0.36.0`
- [x] AC2 — Given cấu hình `.agent/project.yaml` đã bật `ci_docs_only_regex`, `ci_docs_code_regex` và `parallel_test_jobs: 1` When nhánh chỉ sửa tài liệu chạy `kit-run check` hoặc push Then bỏ qua bước lint/test code mà vẫn chạy `specs`, `trace`, `secrets`
- [x] AC3 — Given `frontend/vite.config.ts` đặt `testTimeout: 15_000`, `hookTimeout: 15_000` và `maxWorkers` giới hạn cục bộ When chạy toàn bộ bộ test frontend `npm test` Then 42/42 file (225/225 test) pass 100%

## Out of scope
- Đổi logic test hay refactor `route-error.test.tsx` để chạy `isolate: false` (để sau nếu cần).
- Thay đổi cấu hình ngân sách `size_loc_m: 6000` của HRM.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. Chạy `kit upgrade` từ `agent-kit 0.28.0` (`feat/ci-docs-only`, PR #22) vào worktree `../HRM-TASK-080`.
2. Gộp `.agent/scripts/kit-ci.kit-new` và `.github/workflows/ci.yml.kit-new` (giữ pin `trivy-action` `v0.36.0`), xoá toàn bộ `*.kit-new`.
3. Bật `ci_docs_only_regex` trong `.agent/project.yaml` (cùng `ci_docs_code_regex: ^docs/api/` và `parallel_test_jobs: 1`).
4. Cập nhật `frontend/vite.config.ts`: thêm `testTimeout: 15_000`, `hookTimeout: 15_000`, `maxWorkers: process.env.CI ? 4 : 2` (đã thử `isolate: false`, phát hiện `route-error.test.tsx` rò `sessionStorage` giữa file nên bỏ `isolate: false`).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
n/a — task `chore` size S; kiểm chứng bằng `npm test` (42/42 file, 225/225 test pass trong 72.26s), `kit-task verify` và `kit-run check` trong `kit-task finish`.

## 5. Implementation steps
1. Nâng cấp `agent-kit 0.28.0` và gộp `.kit-new`.
2. Bật `ci_docs_only_regex` và cập nhật `frontend/vite.config.ts`.
3. Chạy `npm test`, `kit-task verify` và `kit-task finish`.

## 7. Result
Đã nâng cấp HRM lên `agent-kit 0.28.0`, bật `ci_docs_only_regex` & `parallel_test_jobs: 1`, giữ pin `trivy-action` `v0.36.0` trong `.github/workflows/ci.yml`, và tối ưu `frontend/vite.config.ts` (`testTimeout: 15_000`, `hookTimeout: 15_000`, `maxWorkers: process.env.CI ? 4 : 2`). Đã kiểm chứng `npm test` đạt 42/42 file (225/225 test) pass trong 72.26s.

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
- 2026-12-16 14:01 — finished, PR to develop
- 2026-12-16 13:55 — finished, PR to develop
- 2026-12-16 13:50 — checkpoint cp-1: nang agent-kit 0.28.0, bat docs-only/parallel_test_jobs va toi uu vitest
- 2026-12-16 13:47 — started in worktree ../HRM-TASK-080 on chore/TASK-080-nang-agent-kit-0-28-va-toi-uu-vitest (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
