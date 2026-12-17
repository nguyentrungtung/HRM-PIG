---
id: TASK-085
title: Sửa lệch múi giờ UTC/VN trong test giữ tài liệu và bút danh hoá
status: done
type: bugfix
priority: P1
tags: []
size: S
template: 4
goal_ref: G6
change: 
depends_on: []
assignee:
branch: bugfix/TASK-085-sua-lech-mui-gio-utc-vn-trong-test-giu-t
worktree: ../HRM-TASK-085
issue:
created: 2026-12-17
plan_approved:
started: 2026-12-17
done: 2026-12-17
---
# TASK-085 — Sửa lệch múi giờ UTC/VN trong test giữ tài liệu và bút danh hoá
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
Sau khi PR #67 (`TASK-073`) merge vào `develop`, job CI `quality` trên GitHub Actions (chạy theo múi giờ `UTC`) bị fail 2 integration test khi thời điểm chạy rơi vào khung 00:00–07:00 giờ Việt Nam (`Asia/Ho_Chi_Minh`):
- `DocumentAccessGuard` (dòng 76), `EmployeeDocumentService` (dòng 84, 135, 201) và `PseudonymizationScheduler` (dòng 97) đều tính `today` theo `LocalDate.now(clock.withZone(ZoneId.of("Asia/Ho_Chi_Minh")))`.
- Trong khi đó `DocumentRetentionIntegrationTest` (dòng 160) và `PseudonymizationIntegrationTest` (dòng 218) lại khởi tạo `LocalDate today = LocalDate.now()` theo múi giờ mặc định của JVM (`UTC` trên CI).
- Khi `Asia/Ho_Chi_Minh` đã sang ngày 17/12 nhưng `UTC` vẫn là 16/12, mốc ranh giới `today.minusYears(2)` và `today.minusYears(10)` / `today.minusYears(5)` bị lệch thành quá hạn 1 ngày so với service, gây fail 2 assertion (`expected 200 but was 403` và `expected null but was "PSN-..."`).

Source: GitHub Actions run 49855506604 trên PR #70 (2026-12-17); docs/qa/TASK-073.md.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: không thay đổi phân quyền; chỉ sửa múi giờ dữ liệu kiểm thử của `DocumentRetentionIntegrationTest` (HR, Data Admin) và `PseudonymizationIntegrationTest`
- [x] Data & validation — dùng `LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))` để tính `today` trong 2 integration test, khớp `ZoneId` nghiệp vụ
- [x] Edge cases — kiểm tra đúng trường hợp ranh giới 2 năm (`DocumentRetentionIntegrationTest`) và 5 năm / 10 năm (`PseudonymizationIntegrationTest`) khi JVM chạy ở `TZ=UTC` lúc giao ngày VN
- [x] Errors — n/a: không thay đổi mã lỗi hay thông điệp trả về
- [x] Numbers — n/a: giữ nguyên các mốc 2 năm, 5 năm, 10 năm
- [x] State — n/a: không thay đổi trạng thái nghiệp vụ
- [x] Integrations — n/a: không thêm tích hợp mới
- [x] Scope — chỉ sửa 2 file integration test của `TASK-073`; không sửa production code hay các file dùng chung (`LESSONS.md`, `openapi.yaml`, `docs/daily/`) để không tạo conflict với PR #70 và PR #71

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given JVM chạy ở múi giờ `UTC` khi giờ `Asia/Ho_Chi_Minh` đã sang ngày mới When chạy `DocumentRetentionIntegrationTest.restrictsNonMandatoryDocumentsAfterTwoYearsToDataAdmin` Then nhân viên ở đúng mốc ranh giới 2 năm (`todayVn.minusYears(2)`) vẫn được HR tải giấy tờ không bắt buộc (HTTP 200)
- [x] AC2 — Given JVM chạy ở múi giờ `UTC` khi giờ `Asia/Ho_Chi_Minh` đã sang ngày mới When chạy `PseudonymizationIntegrationTest.respectsCompanyRetentionBoundaryAndIsIdempotent` Then nhân viên ở đúng mốc ranh giới 10 năm/5 năm theo ngày Việt Nam không bị bút danh hoá (`pseudonym == null`)

## Out of scope
- Không thay đổi production code trong `DocumentAccessGuard`, `EmployeeDocumentService`, `PseudonymizationScheduler`.
- Không chỉnh sửa `LESSONS.md`, `docs/daily/`, `openapi.yaml` hay `frontend/` trong task này.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. Tái hiện lỗi dưới `TZ=UTC` trên 2 integration test `DocumentRetentionIntegrationTest` và `PseudonymizationIntegrationTest`.
2. Đổi `LocalDate.now()` sang `LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))` tại `DocumentRetentionIntegrationTest.java` và `PseudonymizationIntegrationTest.java` để đồng bộ với múi giờ nghiệp vụ (`ZoneId.of("Asia/Ho_Chi_Minh")`) của `DocumentAccessGuard`, `EmployeeDocumentService` và `PseudonymizationScheduler`.
3. Xác minh lại dưới `TZ=UTC` và chạy `kit-run check` toàn bộ.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-085.md (create: .agent/scripts/kit-new testplan TASK-085) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
Xem bộ ca kiểm thử tại `docs/qa/TASK-085.md`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Chạy tái hiện đỏ dưới `TZ=UTC` cho `DocumentRetentionIntegrationTest` và `PseudonymizationIntegrationTest`.
2. Sửa `LocalDate.now()` → `LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))` ở 2 file test và chạy lại dưới `TZ=UTC` + `kit-run check`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- Đổi `LocalDate.now()` sang `LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))` trong `DocumentRetentionIntegrationTest.java` và `PseudonymizationIntegrationTest.java` để ngày kiểm thử khớp múi giờ nghiệp vụ của `DocumentAccessGuard`, `EmployeeDocumentService` và `PseudonymizationScheduler`.
- Xác minh Red → Green dưới `TZ=UTC` (5/5 test case trong `DocumentRetentionIntegrationTest` và `PseudonymizationIntegrationTest` pass, 0 failure) và `.agent/scripts/kit-run check` pass toàn bộ (format, lint, typecheck, arch, 249 backend unit tests, 59/59 Vitest files với 331/331 tests, specs, trace, secrets).
- Docs: none — chỉ sửa múi giờ ngày kiểm thử trong 2 integration test để khớp `ZoneId.of("Asia/Ho_Chi_Minh")` của service.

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
- 2026-12-17 00:39 — finished, PR to develop
- 2026-12-17 00:33 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — self-review timezone fix in TASK-073 integration tests [code 8fc34a6afcd8]
- 2026-12-17 00:33 — checkpoint cp-1: fix: use Asia/Ho_Chi_Minh timezone in TASK-073 retention & pseudonymization ITs
- 2026-12-17 00:25 — started in worktree ../HRM-TASK-085 on bugfix/TASK-085-sua-lech-mui-gio-utc-vn-trong-test-giu-t (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-17 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
