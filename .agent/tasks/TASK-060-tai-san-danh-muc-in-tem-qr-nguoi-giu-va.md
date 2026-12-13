---
id: TASK-060
title: Tài sản: danh mục, in tem QR, người giữ và lịch sử
status: in-progress
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: []
assignee:
branch: feature/TASK-060-tai-san-danh-muc-in-tem-qr-nguoi-giu-va
worktree: ../HRM-TASK-060
issue:
created: 2026-12-13
plan_approved:
started: 2026-12-13
done:
---
# TASK-060 — Tài sản: danh mục, in tem QR, người giữ và lịch sử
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
Module `asset` mới (M2, E8) theo luồng đơn giản người dùng chốt ngày 2026-12-13 (TASK-059): danh mục tài sản/máy móc theo công ty,
loại tài sản có tiền tố mã, mã tự sinh, in tem QR khổ A4 để dán lên tài sản, giao/thu hồi cho người giữ hoặc vị trí kèm lịch sử,
"Tài sản của tôi" cho nhân viên. Không biên bản, không xác nhận, không kiểm kê.

Source: US-37 (`docs/ba/stories/US-37-danh-muc-tai-san.md`), US-39 (`docs/ba/stories/US-39-cap-phat-va-thu-hoi-tai-san-co-bien-ban.md`),
BR-31, FR-47, FR-48, FR-68 (`docs/ba/REQUIREMENTS.md`); ADR-0022 (proposed); docs/plan/ROADMAP.md (TASK-059, 2026-12-13).

Đã đọc (TASK-059): module `asset` đã khai trong `.agent/rules/project/modules.md` nhưng chưa có trên đĩa; lưu file nằm trong
`document` (`FileStoragePort`, internal) — task này dựng `AttachmentFacade` công khai để lưu ảnh tài sản (ADR-0022).
Quyền theo công ty qua `CallerAccess` (`can`/`reaches`); thêm chức năng mới vào `Feature`. Dữ liệu mẫu dev: thêm một `DevSeedStep`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [ ] Actor & permission — who, which role, what if unauthorized
- [ ] Data & validation — fields, types, required, limits, uniqueness, defaults
- [ ] Edge cases — empty, max size, duplicates, concurrency, partial failure, retries/idempotency
- [ ] Errors — what the user/caller sees for each failure (status, message)
- [ ] Numbers — volumes, latency, timeouts, page sizes, retention
- [ ] State — allowed states and transitions
- [ ] Integrations — who calls whom, contract owner, other side down
- [ ] Scope — what is explicitly NOT part of this task

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Luồng tài sản gồm những gì? | Danh mục + tem + người giữ/vị trí + lịch sử; không biên bản, không xác nhận, không kiểm kê | người dùng, 2026-12-13 |
| 2 | Tem in kiểu gì? | QR + mã chữ (+ tên ngắn), nhiều tem trên tờ A4; QR mở trang tài sản, cần đăng nhập | người dùng, 2026-12-13 |

CONFIRMED: lưới tem mặc định 3 × 8 = 24 tem/tờ A4 (decal 70 × 37 mm), in bằng trang HTML + CSS `@page` qua hộp in của trình duyệt (không sinh PDF phía server). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: QR sinh ở frontend (thư viện QR nhỏ, ghi lý do khi thêm phụ thuộc); nội dung QR = URL tuyệt đối `/assets/{id}` của hệ thống. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: mã tự sinh = tiền tố loại + "-" + 4 chữ số tăng dần theo công ty và loại; HR sửa được mã, vẫn phải duy nhất trong công ty. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: quyền: HR (vai trò có chức năng Tài sản) xem/thêm/sửa/giao/thu hồi trong phạm vi công ty; nhân viên chỉ thấy "Tài sản của tôi". (Tùng Nguyễn, 2026-12-13)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [ ] AC1 — Given tôi thêm laptop loại "Laptop" (tiền tố "LT") serial "SN123" để trống mã When lưu Then tài sản có mã "LT-0001" và trạng thái Trong kho
- [ ] AC2 — Given đã có mã "LT-0001" trong công ty When tôi thêm hoặc sửa tài sản thành mã "LT-0001" Then hệ thống báo trùng mã (negative)
- [ ] AC3 — Given "LT-0001" đang có người giữ When tôi thanh lý Then hệ thống từ chối, yêu cầu thu hồi trước (negative)
- [ ] AC4 — Given tôi chọn 30 tài sản When bấm "In tem" Then trang in A4 có 30 tem, mỗi tem có QR, mã và tên ngắn
- [ ] AC5 — Given tôi có quyền xem tài sản When mở đường dẫn trong QR của "LT-0001" Then thấy trang chi tiết "LT-0001"
- [ ] AC6 — Given người dùng không có quyền xem tài sản của công ty đó When mở đường dẫn trong QR Then hệ thống không hiện thông tin tài sản (negative)
- [ ] AC7 — Given "LT-0001" Trong kho When tôi giao cho nhân viên X Then tài sản Đang dùng, người giữ là X và lịch sử có dòng giao (ngày, người thao tác)
- [ ] AC8 — Given "LT-0001" đang do X giữ When tôi giao cho Y mà chưa thu hồi Then hệ thống từ chối (negative)
- [ ] AC9 — Given tôi thu hồi "LT-0001" với tình trạng Hỏng When lưu Then tài sản Hỏng, không còn người giữ và lịch sử có dòng thu hồi
- [ ] AC10 — Given máy chiếu "MC-0002" When tôi đặt vị trí "Phòng họp tầng 3" thuộc đơn vị Văn phòng Then tài sản Đang dùng tại vị trí đó
- [ ] AC11 — Given X đang giữ 2 tài sản When X mở "Tài sản của tôi" Then thấy đúng 2 tài sản đó, chỉ xem
- [ ] AC12 — Given HR công ty A When gọi API danh sách tài sản Then không thấy tài sản của công ty B (negative, RLS)

## Out of scope
- Kiểm kê (US-38), biên bản cấp phát/thu hồi và xác nhận của nhân viên, khấu hao, bảo trì — giai đoạn 2.
- Nhập Excel tài sản đầu kỳ (US-53, BR-44) — làm cùng phần 2 của dữ liệu đầu kỳ.
- Thu hồi tài sản trong checklist nghỉ việc (US-47) — task onboarding sau; task này chỉ công bố `AssetFacade` để dùng.
- Tạo tài sản từ dòng quyết toán tạm ứng — TASK-061 (task này chỉ có cột liên kết nguồn).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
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
<!-- Link docs/qa/TASK-060.md (create: .agent/scripts/kit-new testplan TASK-060) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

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
- 2026-12-13 22:46 — started in worktree ../HRM-TASK-060 on feature/TASK-060-tai-san-danh-muc-in-tem-qr-nguoi-giu-va (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-13 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
