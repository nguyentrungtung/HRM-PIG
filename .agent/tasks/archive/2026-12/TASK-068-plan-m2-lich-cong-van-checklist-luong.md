---
id: TASK-068
title: Plan M2: lịch, công văn, checklist, lương
status: done
type: docs
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: []
assignee:
branch: docs/TASK-068-plan-m2-lich-cong-van-checklist-luong
worktree: ../HRM-TASK-068
issue:
created: 2026-12-16
plan_approved:
started: 2026-12-16
done: 2026-12-16
---
# TASK-068 — Plan M2: lịch, công văn, checklist, lương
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
Lập kế hoạch (`kit-plan`) cho toàn bộ phần M2 còn lại (bao phủ các mục tiêu `G4`, `G5`, `G6`, `G8`, `G9`) gồm: Lịch & Phòng họp, Công văn đến/đi, Mẫu & checklist tiếp nhận/nghỉ việc, Bút danh hoá & xoá vị trí chấm công cũ, Lương + dữ liệu đầu kỳ, Bảng tổng quan HR, Kiểm tra trước release M2, cùng 1 task follow-up sau `TASK-023` (`SEC-20` email đổi mật khẩu + đồng bộ hạn khoá nghỉ việc).

Source: quyết định của người dùng ngày 2026-12-16 ("lên plan các task M2 để chạy song song theo quy trình agent-kit"); `docs/ba/story-map.md`, `docs/ba/RTM.md`, `docs/ba/REQUIREMENTS.md`, `docs/plan/ROADMAP.md`, `docs/architecture/SOLUTION.md`, `docs/security/THREAT-MODEL.md` (`SEC-18`, `SEC-20`, `R-01`), `.agent/memory/STATE.md`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — phân quyền theo module mới (`calendar`, `correspondence`, `onboarding`, `payroll`, `reporting`, `privacy.reidentify`) ghi cụ thể ở từng task `TASK-069`…`TASK-079`
- [x] Data & validation — mô hình logic `docs/ba/data-model.md`, các quy tắc `BR-26`…`BR-38`, `BR-41`, `BR-43`, `BR-44`, `NFR-08`
- [x] Edge cases — tham chiếu vòng/biến lạ công thức lương, đặt trùng phòng 15', cấp số công văn đồng thời, đóng hồ sơ khi còn tài sản chưa thu hồi, nhập lại đầu kỳ không trùng: đưa vào AC từng task
- [x] Errors — n/a: task lập kế hoạch tài liệu; mã lỗi HTTP/RFC 9457 chi tiết thiết kế trong §3 từng task triển khai
- [x] Numbers — ngân sách size M = 6.000 dòng (`.agent/project.yaml`); kỳ lương 5.000 NV < 5 phút (`Q4`), bút danh hoá 10 năm (`ADR-0015`), xoá vị trí chấm công 12 tháng (`BR-43`)
- [x] State — trạng thái kỳ lương, công văn đi, lịch đặt phòng, checklist, tài khoản nghỉ việc theo `docs/ba/process.md` và `docs/ba/REQUIREMENTS.md`
- [x] Integrations — `calendar` đọc ngày lễ từ `attendance` (`modules.md`), dùng `WorkflowFacade` (duyệt phòng/công văn/lương), `AttachmentFacade` (công văn đi), `AssetFacade` (checklist nghỉ việc, đầu kỳ tài sản), `AttendanceFacade` (kỳ công đã chốt)
- [x] Scope — không viết code sản phẩm; giữ `US-38` (kiểm kê tài sản) ở giai đoạn sau; gom 2 mục sau `TASK-023` thành `TASK-078`; không sửa `STATE.md` trong PR này để tránh conflict với 4 worktree M1

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Phạm vi lập kế hoạch (`kit-plan`) M2 đợt này? | Lập kế hoạch toàn bộ phần M2 còn lại (Lịch & Phòng họp, Công văn, Checklist & Tổng quan HR, Bút danh hoá, Lương + đầu kỳ, Hardening M2) | Tùng Nguyễn, 2026-12-16 |
| 2 | Xử lý nhóm Lương (`US-30`…`US-36`) khi chưa có bộ số liệu đối chiếu & mẫu file ngân hàng? | Lập đủ 3 task Lương ngay; làm trước công thức/BH-thuế/hồ sơ lương, còn mẫu chi lương ngân hàng & bộ đối chiếu `NFR-08` bổ sung trước khi làm bước kỳ lương (`TASK-076`) | Tùng Nguyễn, 2026-12-16 |
| 3 | Cách xử lý `US-38` (kiểm kê tài sản) và 2 mục tồn từ `TASK-023` trong `STATE.md`? | Giữ `US-38` (kiểm kê tài sản) ở giai đoạn sau; gom 2 mục tồn từ `TASK-023` (email báo đổi mật khẩu `SEC-20` + hạn khoá tài khoản nghỉ việc) vào 1 task nhỏ riêng (`TASK-078`) | Tùng Nguyễn, 2026-12-16 |
| 4 | Sau khi chốt phạm vi, triển khai bước plan M2 thế nào? | Thực hiện đúng workflow: tạo task `docs/TASK-068` trên worktree, sinh các `TASK-NNN`, cập nhật `ROADMAP`/`RTM`/`modules.md`, verify và mở PR về `develop` | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given người dùng chốt phạm vi plan toàn bộ M2 còn lại và follow-up `TASK-023` When hoàn tất lập kế hoạch Then có đủ 11 task `TASK-069`…`TASK-079` với `goal_ref`, `depends_on`, `Source:` và AC `Given/When/Then` đầy đủ
- [x] AC2 — Given các nhóm nghiệp vụ M2 cần sắp lịch chạy song song When cập nhật `docs/plan/ROADMAP.md` và `docs/ba/RTM.md` Then bảng breakdown theo đợt song song, biểu đồ Mermaid dependency M2, rủi ro và mọi dòng `FR-*` M2 trong RTM được cập nhật đầy đủ
- [x] AC3 — Given sự kiện tự động ngày lễ (`US-45`) và luồng thu hồi tài sản đơn giản (`US-47`, `TASK-059`) When rà soát kiến trúc và BA Then `.agent/rules/project/modules.md` (`calendar` phụ thuộc `attendance`) và `US-47` (`Data notes`) đồng bộ nhất quán
- [x] AC4 — Given toàn bộ tài liệu kế hoạch đã hoàn tất When chạy `kit-trace`, `kit-run docs` và `kit-task verify` Then `kit-trace` đạt 0 lỗi, `kit-trace assumptions` trống, biểu đồ Mermaid hợp lệ và mọi gate verify đều xanh

## Out of scope
- Viết code sản phẩm cho `TASK-069`…`TASK-079`.
- Kiểm kê tài sản (`US-38` — tiếp tục hoãn sang giai đoạn sau).
- Chỉnh sửa `.agent/memory/STATE.md` (tránh xung đột merge với các worktree M1 đang mở).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Thực hiện đúng playbook `kit-plan` trên worktree riêng `../HRM-TASK-068`:
1. Sinh 11 task dọc (`TASK-069`…`TASK-079`) bằng `kit-task new` với tiêu đề gọn (nhánh ≤ 60 ký tự), tách Lương thành 3 lát dọc (`TASK-074` công thức/BH-thuế, `TASK-075` hồ sơ lương/đầu kỳ, `TASK-076` kỳ lương/chi ngân hàng/phiếu lương) để phần không phụ thuộc đầu vào ngoài chạy song song ngay.
2. Cập nhật `.agent/rules/project/modules.md` (bổ sung `attendance` vào phụ thuộc `calendar`) và `US-47` (`Data notes` khớp luồng tài sản đơn giản không biên bản).
3. Cập nhật `docs/ba/RTM.md` (gán `TASK-069`…`TASK-078` vào các dòng `FR-*` còn trống) và `docs/plan/ROADMAP.md` (bảng task M2 theo 4 wave song song, đồ thị Mermaid M2, rủi ro đầu vào `TASK-076`).
4. Kiểm chứng bằng `kit-trace`, `kit-trace assumptions`, `kit-run docs` và `kit-task verify`.

### Alternatives considered
- Gộp toàn bộ Lương (`US-30`…`US-36`) vào 1 task duy nhất: loại — vượt trần `size_loc_m` và bị chặn toàn bộ vì `US-34`/`US-35` cần mẫu file ngân hàng & bộ đối chiếu `NFR-08`.
- Tạm hoãn toàn bộ nhóm Lương sang đợt plan sau: loại — làm chậm tiến độ trong khi bộ máy công thức AST, bảng BH/thuế (`TASK-074`) và hồ sơ lương (`TASK-075`) đã đủ thông số để chạy song song ngay.

### Touches
Chỉ tài liệu & kế hoạch: `.agent/tasks/TASK-068`…`TASK-079`, `.agent/rules/project/modules.md`, `docs/ba/stories/US-47-thuc-hien-checklist-nghi-viec-va-ban-giao-tai-san.md`, `docs/ba/RTM.md`, `docs/plan/ROADMAP.md`.

### Risks
- Xung đột merge với 4 worktree M1 đang chạy: giảm thiểu bằng việc không sửa `.agent/memory/STATE.md` trong PR này và chỉ thêm task mới từ `TASK-068` trở đi.

### Slices
Một lát tài liệu kế hoạch hoàn chỉnh.

## 4. Test plan
n/a — task tài liệu; kiểm bằng `kit-trace` (0 lỗi), `kit-trace assumptions`, `kit-run docs` và `kit-task verify`.

## 5. Implementation steps
1. Tạo `TASK-068` trên worktree `../HRM-TASK-068`.
2. Tạo và điền đầy đủ 11 task `TASK-069`…`TASK-079` (`goal_ref`, `depends_on`, `Source:`, AC `Given/When/Then`, `Out of scope`).
3. Đồng bộ `modules.md`, `US-47`, `RTM.md`, `ROADMAP.md`.
4. Chạy `kit-trace`, `kit-run docs`, `kit-task verify` và mở PR bằng `kit-task finish`.

## 7. Result
Đã lập xong kế hoạch toàn bộ phần M2 còn lại và follow-up `TASK-023` gồm 11 task (`TASK-069`…`TASK-079`) chia theo 4 đợt chạy song song, cập nhật đồng bộ `modules.md`, `US-47`, `docs/ba/RTM.md` và `docs/plan/ROADMAP.md`. Kiểm chứng: `kit-trace`, `kit-trace assumptions`, `kit-run docs` và `kit-task verify` đều pass.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — các module M2 mới chưa có code; viết khi triển khai `TASK-069`…`TASK-077` |
| Data model (migrations → data-model doc) | n/a — task tài liệu kế hoạch, chưa có migration |
| API contract | n/a — chưa có endpoint mới |
| Security / personal data | n/a — `SEC-18`, `SEC-20` đã có trong `THREAT-MODEL.md`, ánh xạ vào `TASK-073`, `TASK-078`, `TASK-079` |
| Glossary (`docs/GLOSSARY.md`) | n/a — thuật ngữ M2 đã có từ pha BA |
| Architecture / module boundaries | `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md`, `docs/ba/stories/US-47-thuc-hien-checklist-nghi-viec-va-ban-giao-tai-san.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — task docs không phát sinh rework |
| ADR | n/a — dùng lại `ADR-0007`, `ADR-0015`, không thêm ADR mới |

## Risks / rollback notes

## Progress log
- 2026-12-16 14:01 — finished, PR to develop
- 2026-12-16 11:58 — checkpoint cp-1: kit-plan M2: tao TASK-069..079, cap nhat ROADMAP, RTM, US-47, modules.md
- 2026-12-16 11:50 — started in worktree ../HRM-TASK-068 on docs/TASK-068-plan-m2-lich-cong-van-checklist-luong (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
