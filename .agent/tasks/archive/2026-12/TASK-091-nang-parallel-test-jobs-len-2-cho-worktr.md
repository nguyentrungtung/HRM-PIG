---
id: TASK-091
title: Nâng parallel_test_jobs lên 2 cho worktree local
status: done
type: chore
priority: P2
tags: []
size: S
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: chore/TASK-091-nang-parallel-test-jobs-len-2-cho-worktr
worktree: ../HRM-TASK-091
issue:
created: 2026-12-17
plan_approved:
started: 2026-12-17
done: 2026-12-17
---
# TASK-091 — Nâng parallel_test_jobs lên 2 cho worktree local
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
Hiện tại `.agent/project.yaml` (dòng 102, thiết lập từ `TASK-080` khi nâng `agent-kit 0.28.0`) đang đặt `parallel_test_jobs: 1`. Trong `.agent/scripts/kit-run` (`acquire_heavy_slot`, dòng 61–126), cấu hình này giới hạn số bước nặng (`test`, `coverage`, `build`, `audit`, `dup`, `e2e`) chạy song song giữa các git worktree cục bộ thông qua các thư mục khoá `slot-1` .. `slot-$max` tại `$(git rev-parse --git-common-dir)/kit-run-slots/` (bỏ qua khi có biến môi trường `CI`).

Do mức giới hạn bằng `1`, khi có nhiều worktree local chạy kiểm thử cùng lúc trên máy phát triển (đo bằng `sysctl -n hw.ncpu hw.memsize`: 8 CPU, 17.179.869.184 bytes = 16 GB RAM), toàn bộ bước nặng phải xếp hàng tuần tự từng job một, làm chậm chu kỳ xác minh song song dù phần cứng đủ chạy 2 job đồng thời (và `.agent/scripts/kit-run` dòng 38 đã chặn `VITEST_MAX_WORKERS=2` cho mỗi tiến trình frontend).

Mục tiêu: nâng `parallel_test_jobs` từ `1` lên `2` trong `.agent/project.yaml` để tối đa 2 worktree local có thể chạy bước nặng `kit-run` song song an toàn mà không làm thay đổi mã ứng dụng hay hành vi CI.

Source: yêu cầu và phê duyệt trực tiếp của người dùng ngày 2026-12-17 về việc nâng `parallel_test_jobs` lên `2` cho worktree local.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: chỉ thay đổi cấu hình công cụ workflow cục bộ (`.agent/project.yaml`), không ảnh hưởng phân quyền người dùng hay ứng dụng
- [x] Data & validation — giá trị `parallel_test_jobs` phải là số nguyên không âm; đặt `2` khớp kiểm tra `case "$max" in ''|0|*[!0-9]*)` và `[ "$max" -gt 0 ]` trong `.agent/scripts/kit-run` dòng 66–67
- [x] Edge cases — nếu tiến trình giữ `slot-1` hoặc `slot-2` bị dừng đột ngột, logic thu hồi stale lock trong `.agent/scripts/kit-run` (dòng 88–117) tự giải phóng slot theo PID chết; khi chạy trên CI (`CI` được đặt), `acquire_heavy_slot` thoát sớm ở dòng 63 nên không ảnh hưởng pipeline CI
- [x] Errors — khi cả 2 slot đang bận, worktree thứ 3 ghi thông báo `waiting for parallel worktree slot (..., parallel_test_jobs=2)...` ra stderr và chờ 1 giây mỗi vòng cho tới khi có slot trống, không gây lỗi dừng lệnh
- [x] Numbers — phần cứng máy local: 8 CPU / 16 GB RAM (`sysctl -n hw.ncpu hw.memsize` = `8` / `17179869184`); `parallel_test_jobs` tăng từ `1` lên `2`; mỗi job Vitest local giữ `VITEST_MAX_WORKERS=2` (`.agent/scripts/kit-run` dòng 38)
- [x] State — n/a: không thay đổi trạng thái nghiệp vụ; thư mục slot lock trong `git-common-dir/kit-run-slots/` chỉ là trạng thái tạm thời của tiến trình và được dọn bằng `trap` (`EXIT`/`INT`/`TERM`)
- [x] Integrations — dùng chung thư mục `$(git rev-parse --git-common-dir)/kit-run-slots/` giữa các git worktree cục bộ của repo; không thay đổi tích hợp dịch vụ ngoài hay workflow GitHub Actions
- [x] Scope — chỉ sửa dòng `parallel_test_jobs: 1` → `parallel_test_jobs: 2` trong `.agent/project.yaml`, cập nhật file task và `docs/qa/TASK-091.md`; không chạm mã nguồn backend/frontend, `README.md`, `deploy/`, `docs/api/openapi.yaml`, migration hay `.agent/scripts/kit-run`

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Có cho phép nâng `parallel_test_jobs` từ `1` lên `2` cho worktree local trên máy Mac 8 CPU / 16 GB RAM không? | Đồng ý nâng `parallel_test_jobs` lên `2` (phạm vi chore cấu hình `.agent/project.yaml`). | User / 2026-12-17 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tệp `.agent/project.yaml` đang cấu hình `parallel_test_jobs: 1` When cập nhật sang `parallel_test_jobs: 2` và đọc khoá qua hàm `cfg parallel_test_jobs 1` trong `.agent/scripts/lib.sh` Then giá trị trả về là `2` và `git diff .agent/project.yaml` chỉ thay đổi duy nhất dòng `parallel_test_jobs`
- [x] AC2 — Given `.agent/scripts/kit-run` đọc `max="$(cfg parallel_test_jobs 1)"` trong `acquire_heavy_slot` When chạy các bước kiểm tra `kit-run` ngoài môi trường CI và chạy cổng `kit-trace` / `kit-task verify` Then `kit-run` cấu hình tối đa 2 slot đồng thời (`slot-1`, `slot-2`), bỏ qua giới hạn trên CI, và toàn bộ cổng kiểm tra đều pass

## Out of scope
- Không chỉnh sửa mã nguồn backend, frontend, migration CSDL, `README.md`, `deploy/`, hay `docs/api/openapi.yaml`.
- Không thay đổi script `.agent/scripts/kit-run`, mức `VITEST_MAX_WORKERS`, hay cấu hình CI GitHub Actions.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. Sửa duy nhất dòng 102 trong `.agent/project.yaml`: đổi `parallel_test_jobs: 1` thành `parallel_test_jobs: 2`, giữ nguyên chú thích và toàn bộ các khoá cấu hình khác.
2. Xác minh khả năng đọc cấu hình của `.agent/scripts/kit-run` bằng `grep -n parallel_test_jobs .agent/project.yaml`, `git diff .agent/project.yaml`, lệnh `source .agent/scripts/lib.sh && cfg parallel_test_jobs 1` (kỳ vọng `2`), `.agent/scripts/kit-trace` và `.agent/scripts/kit-run trace`.
3. Tạo và hoàn thiện kế hoạch kiểm thử `docs/qa/TASK-091.md` qua `.agent/scripts/kit-new testplan TASK-091`, thực hiện review, chạy `.agent/scripts/kit-run install`, `.agent/scripts/kit-task verify` và `.agent/scripts/kit-task finish` (gồm `kit-run check`).

### Alternatives considered
- Đặt `parallel_test_jobs: 0` (không giới hạn): loại vì chạy 3+ worktree nặng cùng lúc trên máy 8 CPU / 16 GB RAM dễ gây nghẽn tài nguyên và timeout giả cho Vitest/Maven.
- Giữ nguyên `parallel_test_jobs: 1`: loại vì mọi worktree local phải xếp hàng tuần tự, lãng phí năng lực xử lý song song của máy 8 CPU / 16 GB RAM.

### Touches
- `.agent/project.yaml` (duy nhất dòng 102: `parallel_test_jobs: 1` → `2`)
- `.agent/tasks/TASK-091-nang-parallel-test-jobs-len-2-cho-worktr.md`
- `docs/qa/TASK-091.md`

### Risks
- Chạy 2 job kiểm thử nặng (`mvn test` + `vitest`) đồng thời tăng mức dùng CPU/RAM cục bộ so với 1 job; đã giới hạn tối đa 2 slot kèm `VITEST_MAX_WORKERS=2`. Nếu máy có dấu hiệu quá tải, có thể hoàn tác ngay về `parallel_test_jobs: 1`.

### Slices
- Slice 1 (size S, duy nhất): Đổi `parallel_test_jobs: 1` → `2` trong `.agent/project.yaml`, hoàn thiện tài liệu task & `docs/qa/TASK-091.md`, xác minh `lib.sh` `cfg` + `kit-trace` + `kit-task verify` + `kit-run check`.

## 4. Test plan
Xem [docs/qa/TASK-091.md](docs/qa/TASK-091.md) (tạo bằng `.agent/scripts/kit-new testplan TASK-091`).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Cập nhật `.agent/project.yaml` dòng 102 (`parallel_test_jobs: 1` → `parallel_test_jobs: 2`).
2. Kiểm chứng `cfg parallel_test_jobs 1` trả về `2`, kiểm tra diff `.agent/project.yaml` chỉ thay đổi 1 dòng, chạy `.agent/scripts/kit-trace` và `.agent/scripts/kit-run trace`.
3. Hoàn thiện `docs/qa/TASK-091.md` và file task, checkpoint, xin review từ verifier, cài đặt dependency (`kit-run install`), chạy `kit-task verify` và `kit-task finish`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
Đã nâng cấu hình `parallel_test_jobs` từ `1` lên `2` tại dòng 102 của `.agent/project.yaml` để tối đa 2 git worktree local chạy song song các bước nặng trong `.agent/scripts/kit-run` trên máy phát triển 8 CPU / 16 GB RAM; bổ sung kế hoạch kiểm chứng tại `docs/qa/TASK-091.md`.

Kiểm chứng:
- `grep -n parallel_test_jobs .agent/project.yaml` xác nhận dòng 102 là `parallel_test_jobs: 2` và `git diff .agent/project.yaml` chỉ thay đổi đúng 1 dòng.
- `bash -c 'source .agent/scripts/lib.sh && cfg parallel_test_jobs 1'` trả về `2` (exit 0).
- `.agent/scripts/kit-trace` trả về `0 error(s)`; `.agent/scripts/kit-run trace` hoàn tất `[kit] OK (1 step(s) ran)` với cấu hình mới.
- `.agent/scripts/kit-task verify` trả về `[kit] gates OK`; `kit-run check` được chạy tiếp ở bước `kit-task finish`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — chỉ đổi cấu hình công cụ workflow cục bộ `.agent/project.yaml`, không đổi module nghiệp vụ |
| Data model (migrations → data-model doc) | n/a — không thay đổi CSDL hay migration |
| API contract | n/a — không thay đổi `docs/api/openapi.yaml` hay endpoint HTTP |
| Security / personal data | n/a — không thay đổi cơ chế bảo mật hay xử lý dữ liệu cá nhân |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm/đổi thuật ngữ miền nghiệp vụ |
| Architecture / module boundaries | n/a — không thay đổi kiến trúc hay ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — task `chore` hạ tầng dev local, không giao nhận FR/US/BR |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — không phát sinh BLOCKER/MAJOR hay lỗi lặp mới |
| ADR | n/a — điều chỉnh tham số vận hành local đã có trong `.agent/project.yaml`, không phải quyết định kiến trúc mới |

## Risks / rollback notes
Nếu chạy 2 worktree nặng song song gây nghẽn CPU/RAM trên máy cấu hình thấp hơn, chỉ cần hoàn tác duy nhất dòng 102 của `.agent/project.yaml` về `parallel_test_jobs: 1`.

## Progress log
- 2026-12-17 17:37 — finished, PR to develop
- 2026-12-17 17:27 — checkpoint cp-2: Record verifier LGTM review
- 2026-12-17 17:27 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 1 (goal_ref placeholder) — by verifier [code 7f0b16ecc84e]
- 2026-12-17 17:26 — checkpoint cp-1: Raise parallel_test_jobs from 1 to 2
- 2026-12-17 17:21 — started in worktree ../HRM-TASK-091 on chore/TASK-091-nang-parallel-test-jobs-len-2-cho-worktr (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-17 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
