---
id: TASK-083
title: Nâng size_loc_m 8500 và đánh dấu schema.d.ts
status: done
type: chore
priority: P2
tags: []
size: S
template: 4
goal_ref: G4
change: 
depends_on: []
assignee:
branch: chore/TASK-083-nang-size-loc-m-8500-va-danh-dau-schema
worktree: ../HRM-TASK-083
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done: 2026-12-16
---
# TASK-083 — Nâng size_loc_m 8500 và đánh dấu schema.d.ts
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
File `frontend/src/shared/api/schema.d.ts` (được sinh tự động bởi `kit-run apigen`) hiện chưa đánh dấu `linguist-generated=true` trong `.gitattributes`, nên bị `loc_since` tính 100% vào ngân sách dòng của mỗi task. Khi các module M2 full-stack (`TASK-074`, `TASK-072`, `TASK-069`) làm trọn gói DB + backend + OpenAPI + React UI + tests trong một vertical slice, `size_loc_m: 6000` không đủ chứa cả backend và frontend (cụ thể `TASK-074` đạt 5.493 / 6.000 sau phần backend + `schema.d.ts`).

Source: quyết định của Tùng Nguyễn ngày 2026-12-16 (chọn nâng `size_loc_m` lên `8500` trong `.agent/project.yaml` và đánh dấu `frontend/src/shared/api/schema.d.ts` là `linguist-generated=true` trong `.gitattributes`).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — người dùng (`Tùng Nguyễn`) phê duyệt nâng `size_loc_m` và cập nhật `.gitattributes` ngoài các guardrail cấm sửa
- [x] Data & validation — `.agent/project.yaml` đặt `size_loc_m: 8500`; `.gitattributes` thêm `frontend/src/shared/api/schema.d.ts linguist-generated=true` ngoài khối `# >>> agent-kit ... # <<< agent-kit`
- [x] Edge cases — kiểm tra `git check-attr linguist-generated frontend/src/shared/api/schema.d.ts` trả về `linguist-generated: true`
- [x] Errors — n/a: thay đổi cấu hình, không có API hay luồng người dùng
- [x] Numbers — `size_loc_m`: `6000` → `8500`; `size_loc_s` (`300`) và `checkpoint_max_loc` (`500`) giữ nguyên
- [x] State — n/a: không có trạng thái nghiệp vụ
- [x] Integrations — tương thích `loc_since` trong `.agent/scripts/kit-task` (đọc `git check-attr --stdin linguist-generated`)
- [x] Scope — không chỉnh `.agent/hooks/`, `.agent/githooks/`, CI gates hay code sản phẩm

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Có nâng `size_loc_m` lên `8500` và đánh dấu `schema.d.ts` là `linguist-generated=true` qua PR riêng vào `develop` không? | Đồng ý (Phương án A1) | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
- [x] AC1 — Given `.agent/project.yaml` đã cập nhật When chạy `kit-task size` cho task size M Then ngân sách báo `budget=8500`
- [x] AC2 — Given `.gitattributes` đã cập nhật When chạy `git check-attr linguist-generated frontend/src/shared/api/schema.d.ts` Then trả về `linguist-generated: true` và `loc_since` không tính file này

## Out of scope
- Thay đổi `size_loc_s`, `checkpoint_max_loc`, CI workflow hoặc hook bảo vệ.
- Sửa code sản phẩm `backend/` hoặc `frontend/`.

## 3. Solution
### Approach
1. Đổi `size_loc_m: 6000` → `size_loc_m: 8500` trong `.agent/project.yaml`.
2. Thêm `frontend/src/shared/api/schema.d.ts linguist-generated=true` vào cuối `.gitattributes` (ngoài block managed của `agent-kit`).
3. Kiểm chứng `git check-attr`, `kit-trace`, `kit-task verify` và mở PR bằng `kit-task finish`.

## 4. Test plan
Kiểm bằng `git check-attr linguist-generated frontend/src/shared/api/schema.d.ts`, `kit-trace` và `kit-task verify`.

## 5. Implementation steps
1. Sửa `.agent/project.yaml` và `.gitattributes`.
2. Hoàn thiện `TASK-083` và chạy verify + mở PR.

## 7. Result
Đã nâng `size_loc_m` từ `6000` lên `8500` trong `.agent/project.yaml` và đánh dấu `frontend/src/shared/api/schema.d.ts linguist-generated=true` trong `.gitattributes`. Kiểm chứng: `git check-attr` trả về `linguist-generated: true`, `kit-trace` 0 lỗi, `kit-task verify` pass.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — thay đổi cấu hình ngân sách task |
| Data model (migrations → data-model doc) | n/a — không có migration |
| API contract | n/a — không đổi API |
| Security / personal data | n/a — không chạm dữ liệu cá nhân hay guardrail bảo mật |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ |
| Architecture / module boundaries | n/a — không đổi ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — task `chore` cấu hình |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — không có review finding |
| ADR | n/a — cấu hình cục bộ theo `.agent/project.yaml` |

## Risks / rollback notes

## Progress log
- 2026-12-16 17:53 — finished, PR to develop
- 2026-12-16 17:43 — checkpoint cp-1: nang size_loc_m 8500 va danh dau schema.d.ts linguist-generated
- 2026-12-16 17:42 — started in worktree ../HRM-TASK-083 on chore/TASK-083-nang-size-loc-m-8500-va-danh-dau-schema (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
