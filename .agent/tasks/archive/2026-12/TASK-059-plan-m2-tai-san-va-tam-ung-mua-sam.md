---
id: TASK-059
title: Plan M2: tài sản và tạm ứng mua sắm
status: done
type: docs
priority: P1
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: []
assignee:
branch: docs/TASK-059-plan-m2-tai-san-va-tam-ung-mua-sam
worktree: ../HRM-TASK-059
issue:
created: 2026-12-13
plan_approved:
started: 2026-12-13
done: 2026-12-14
---
# TASK-059 — Plan M2: tài sản và tạm ứng mua sắm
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
Lập kế hoạch (kit-plan) cho module tài sản theo luồng đơn giản và nghiệp vụ mới tạm ứng mua sắm (văn phòng phẩm, đồ sinh hoạt,
giấy tờ, đồ mua cho công ty): cập nhật BA, đề xuất ADR, tạo task tính năng, cập nhật roadmap.

Source: yêu cầu của người dùng trong phiên 2026-12-13 ("kit-plan module Tài sản, ứng tiền mua sắm trước…; quản lý tài sản luồng
đơn giản, chỉ in mã tài sản để dán và quản lý trên hệ thống"); US-37, US-38, US-39 (`docs/ba/stories/`).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — HR công ty (tài sản, chi, xác nhận quyết toán), nhân viên (đề nghị, quyết toán, tài sản của tôi); ghi trong TASK-060/061
- [x] Data & validation — BR-31, BR-45, data-model (LOAI_TAI_SAN, TAI_SAN, LICH_SU_TAI_SAN, TAM_UNG, DONG_QUYET_TOAN)
- [x] Edge cases — trùng mã, giao khi đang có người giữ, dòng thiếu chứng từ, sửa sau khi chốt: thành AC negative ở TASK-060/061
- [x] Errors — n/a: task tài liệu; lỗi cụ thể thuộc AC của TASK-060/061
- [x] Numbers — 24 tem/tờ A4, hạn quyết toán 15 ngày, chứng từ ≤ 10 MB (CONFIRMED ở TASK-060/061)
- [x] State — sơ đồ trạng thái tài sản và tạm ứng trong `docs/ba/process.md`
- [x] Integrations — ADR-0022: advance → workflow (`WorkflowFacade`, `RequestDecided`), document (`AttachmentFacade`), asset (`AssetFacade`)
- [x] Scope — không viết code; chỉ BA, ADR, task, roadmap

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Tài sản gồm những gì? | Danh mục + tem + người giữ/vị trí + lịch sử; không biên bản, không kiểm kê | Tùng Nguyễn, 2026-12-13 |
| 2 | Tem in kiểu gì? | QR + mã chữ, khổ A4 | Tùng Nguyễn, 2026-12-13 |
| 3 | Luồng tạm ứng tới đâu? | Ứng → chi → quyết toán, hoàn lại / chi bù | Tùng Nguyễn, 2026-12-13 |
| 4 | Liên kết mua sắm – tài sản, ai chi tiền? | Tạo tài sản từ dòng quyết toán; HR công ty chi (không thêm vai trò Kế toán) | Tùng Nguyễn, 2026-12-13 |
| 5 | Duyệt kế hoạch, giả định 1–9 và ADR-0022? | Đồng ý ("Okie tiếp tục") | Tùng Nguyễn, 2026-12-13 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given người dùng yêu cầu kit-plan tài sản và tạm ứng mua sắm When kế hoạch hoàn tất Then có TASK-060, TASK-061 với AC Given/When/Then, depends_on và roadmap cập nhật
- [x] AC2 — Given phạm vi tài sản đổi sang luồng đơn giản When cập nhật BA Then US-37, US-39, BR-31, FR-47, FR-48 khớp lựa chọn và US-38 ghi giai đoạn 2
- [x] AC3 — Given nghiệp vụ tạm ứng mới When cập nhật BA Then có US-54, US-55, BR-45, FR-69…FR-73 và dòng RTM trỏ tới TASK-061
- [x] AC4 — Given thêm module `advance` When cập nhật kiến trúc Then `modules.md` có dòng `advance` và ADR-0022 được người dùng quyết định

## Out of scope
- Viết code tài sản / tạm ứng (TASK-060, TASK-061).
- Use case UC riêng cho US-54, US-55 (kit-trace chỉ cảnh báo).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Theo playbook kit-plan: hỏi người dùng 4 câu chốt phạm vi; cập nhật `docs/ba/` (stories, REQUIREMENTS, RTM, story-map, data-model, process), GLOSSARY, PROJECT.md non-goals/G5; ADR-0022 cho module `advance`; `kit-task new` TASK-060, TASK-061 điền §1, §2, AC, out of scope; ROADMAP thêm mục M2 tài sản & tạm ứng; STATE Next up.

### Alternatives considered
Một task chung tài sản + tạm ứng: loại — hai aggregate và hai màn hình khác nhau, tạm ứng phụ thuộc API của tài sản. Ba task (tách kiểm kê): loại — kiểm kê để giai đoạn 2.

### Touches
Chỉ tài liệu: `docs/ba/**`, `docs/adr/0022-*`, `docs/GLOSSARY.md`, `docs/plan/ROADMAP.md`, `.agent/context/PROJECT.md`, `.agent/rules/project/modules.md`, `.agent/tasks/TASK-059/060/061`, `.agent/memory/STATE.md`, `DECISIONS.md`.

### Risks
STATE.md / ROADMAP có thể xung đột khi merge với nhánh khác — chỉ thêm dòng, rebase trước khi merge.

### Slices
Một lát: tài liệu kế hoạch.

## 4. Test plan
n/a — task tài liệu; kiểm bằng `kit-trace` (0 lỗi) và `kit-task verify`.

## 5. Implementation steps
1. Chốt phạm vi với người dùng.
2. Cập nhật BA, ADR, modules.md.
3. Tạo và điền TASK-060, TASK-061.
4. ROADMAP, STATE, kit-trace.

## 7. Result
Kế hoạch xong: TASK-060 (tài sản) chạy được ngay, TASK-061 (tạm ứng) sau TASK-060. ADR-0022 accepted (Tùng Nguyễn, 2026-12-13). `kit-trace`: 0 lỗi.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — module chưa có code; viết ở TASK-060/061 |
| Data model (migrations → data-model doc) | `docs/ba/data-model.md` |
| API contract | n/a — chưa có endpoint |
| Security / personal data | n/a — không thêm dữ liệu cá nhân nhạy cảm (BR-03) |
| Glossary (`docs/GLOSSARY.md`) | `docs/GLOSSARY.md` |
| Architecture / module boundaries | `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md`, `docs/ba/REQUIREMENTS.md`, stories |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — không có rework |
| ADR | `docs/adr/0022-module-advance-cho-tam-ung-mua-sam-duyet-qua-loai.md` |

## Risks / rollback notes

## Progress log
- 2026-12-13 22:28 — checkpoint cp-3: bo thay doi STATE.md de tranh conflict voi develop
- 2026-12-13 22:00 — finished, PR to develop
- 2026-12-13 21:55 — checkpoint cp-2: chot gia dinh, ADR-0022 accepted, hoan thien TASK-059
- 2026-12-13 21:36 — checkpoint cp-1: kit-plan tai san va tam ung: BA, ADR-0022, TASK-060/061, roadmap
- 2026-12-13 21:31 — started in worktree ../HRM-TASK-059 on docs/TASK-059-plan-m2-tai-san-va-tam-ung-mua-sam (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-13 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
