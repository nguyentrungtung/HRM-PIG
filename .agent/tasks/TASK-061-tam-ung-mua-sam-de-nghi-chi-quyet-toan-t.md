---
id: TASK-061
title: Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
status: in-progress
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: [TASK-060]
assignee:
branch: feature/TASK-061-tam-ung-mua-sam-de-nghi-chi-quyet-toan-t
worktree: ../HRM-TASK-061
issue:
created: 2026-12-13
plan_approved:
started: 2026-12-14
done:
---
# TASK-061 — Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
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
Module `advance` mới (M2, E12): nhân viên (thường là hành chính) đề nghị tạm ứng tiền để mua văn phòng phẩm, đồ sinh hoạt, giấy tờ/lệ phí,
thiết bị cho công ty; đề nghị đi luồng duyệt của loại đơn mẫu "Tạm ứng mua sắm" (điều kiện theo số tiền); HR công ty ghi đã chi;
nhân viên nộp quyết toán kèm ảnh chứng từ; HR trả về hoặc xác nhận (đã nhận hoàn / đã chi bù); dòng quyết toán là thiết bị thì
HR tạo tài sản từ dòng đó. Danh sách "Tạm ứng chưa quyết toán" có nhãn Quá hạn.

Source: US-54 (`docs/ba/stories/US-54-de-nghi-tam-ung-mua-sam-va-chi-tien.md`), US-55 (`docs/ba/stories/US-55-quyet-toan-tam-ung-mua-sam.md`),
BR-45, FR-69…FR-73 (`docs/ba/REQUIREMENTS.md`); ADR-0022 (proposed); yêu cầu của người dùng 2026-12-13 (TASK-059).

Đã đọc (TASK-059): `workflow` có loại đơn mẫu (`RequestTypeTemplate`), trường NUMBER/SELECT, luồng duyệt có điều kiện, sự kiện
`RequestDecided` (APPROVED/REJECTED) nhưng chưa có API công khai để module khác gửi đơn → task này thêm `WorkflowFacade.submitSystemRequest`
và mẫu `ADVANCE_PURCHASE` (ADR-0022). Chứng từ lưu qua `AttachmentFacade` (TASK-060). Tạo tài sản qua `AssetFacade` (TASK-060).
Thông báo trong ứng dụng chưa có (TASK-030) → báo bằng email qua job gửi mail sẵn có.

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
| 1 | Luồng tới đâu? | Ứng → duyệt → chi → quyết toán kèm chứng từ → hoàn lại / chi bù; danh sách chưa quyết toán | người dùng, 2026-12-13 |
| 2 | Liên kết với tài sản? | Có: tạo tài sản từ dòng quyết toán | người dùng, 2026-12-13 |
| 3 | Ai chi tiền? | HR công ty (không thêm vai trò Kế toán) | người dùng, 2026-12-13 |
| 4 | Có quản lý tồn kho văn phòng phẩm? | Không — chỉ tiền ứng và chứng từ (non-goal giai đoạn 2) | người dùng, 2026-12-13 |

CONFIRMED: danh mục cố định: Văn phòng phẩm · Đồ sinh hoạt · Giấy tờ/lệ phí · Thiết bị · Khác (chưa cho HR tự thêm). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: hạn quyết toán mặc định 15 ngày sau ngày chi, cấu hình theo công ty. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: được đề nghị tạm ứng mới dù còn khoản chưa quyết toán (chỉ hiện cảnh báo, không chặn). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: chứng từ: ảnh JPG/PNG hoặc PDF, ≤ 10 MB mỗi file, quét virus như giấy tờ nhân viên. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: thông báo (cần chi, đã chi, trả về, đã quyết toán) gửi email; chuông trong ứng dụng thêm khi TASK-030 xong. (Tùng Nguyễn, 2026-12-13)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [ ] AC1 — Given tôi gửi đề nghị 2.000.000 đ danh mục "Văn phòng phẩm" mục đích "Mua giấy in quý 1" When người duyệt cuối duyệt Then khoản tạm ứng "Chờ chi" và HR công ty nhận email cần chi
- [ ] AC2 — Given khoản "Chờ chi" When HR ghi đã chi 2.000.000 đ chuyển khoản ngày 05/01 Then khoản "Đã chi", hạn quyết toán = 05/01 + số ngày cấu hình và người đề nghị nhận email
- [ ] AC3 — Given số tiền 0 đ hoặc mục đích trống When tôi gửi Then báo lỗi tại trường đó, không tạo đề nghị (negative)
- [ ] AC4 — Given khoản "Đã chi" When người đề nghị bấm huỷ Then hệ thống không cho (negative)
- [ ] AC5 — Given luồng duyệt "Tạm ứng mua sắm" có điều kiện số tiền > 5.000.000 thêm bước Giám đốc When tôi đề nghị 8.000.000 đ Then đơn đi qua bước Giám đốc
- [ ] AC6 — Given người duyệt từ chối đơn When tôi mở khoản tạm ứng Then khoản ở trạng thái "Từ chối" kèm lý do
- [ ] AC7 — Given đã nhận 2.000.000 đ When tôi nộp quyết toán 1.200.000 đ + 650.000 đ kèm ảnh hoá đơn Then khoản "Chờ xác nhận quyết toán", chênh lệch "Hoàn lại 150.000 đ"
- [ ] AC8 — Given quyết toán hoàn lại 150.000 đ When HR xác nhận đã nhận lại tiền Then khoản "Đã quyết toán" và không sửa được nữa
- [ ] AC9 — Given đã nhận 2.000.000 đ, chi 2.300.000 đ When HR xác nhận và ghi đã chi bù 300.000 đ Then khoản "Đã quyết toán", chênh lệch "Chi bù 300.000 đ"
- [ ] AC10 — Given một dòng không có chứng từ và không có lý do When tôi nộp quyết toán Then báo lỗi ở dòng đó (negative)
- [ ] AC11 — Given HR trả quyết toán về với lý do "Thiếu hoá đơn đỏ" When tôi mở khoản tạm ứng Then thấy lý do, sửa và nộp lại được
- [ ] AC12 — Given dòng "Máy in Canon LBP 2900, 3.500.000 đ, 06/01" When HR bấm "Tạo tài sản" và lưu Then tài sản mới có tên, giá trị, ngày mua điền sẵn và liên kết với dòng đó
- [ ] AC13 — Given HR mở "Tạm ứng chưa quyết toán" When lọc theo người đề nghị Then thấy số đã chi, hạn quyết toán và nhãn "Quá hạn" với khoản quá hạn
- [ ] AC14 — Given nhân viên không phải người đề nghị và không có quyền Tạm ứng When gọi API xem khoản tạm ứng Then bị từ chối 403 (negative)

## Out of scope
- Tồn kho văn phòng phẩm, nhà cung cấp, đơn mua hàng (PO), nhiều đợt chi cho một khoản tạm ứng — giai đoạn 2.
- Hạch toán kế toán, xuất phiếu chi/phiếu thu, kết nối phần mềm kế toán — không làm.
- Trừ tạm ứng quá hạn vào lương — phụ thuộc module lương (M2), chưa làm.
- Thông báo trong ứng dụng (chuông) — TASK-030; ở đây chỉ email.
- Trường FILE của đơn từ nói chung — chỉ dùng `AttachmentFacade` cho chứng từ tạm ứng.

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
<!-- Link docs/qa/TASK-061.md (create: .agent/scripts/kit-new testplan TASK-061) — part of the plan the human approves (size S: before verify).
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
- 2026-12-14 16:23 — started in worktree ../HRM-TASK-061 on feature/TASK-061-tam-ung-mua-sam-de-nghi-chi-quyet-toan-t (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-13 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
