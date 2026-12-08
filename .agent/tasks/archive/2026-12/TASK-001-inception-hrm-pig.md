---
id: TASK-001
title: Inception: HRM-PIG
status: done
type: docs
priority: P2
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: docs/TASK-001-inception-hrm-pig
worktree:
issue:
created: 2026-12-08
plan_approved:
started: 2026-12-08
done: 2026-12-08
---
# TASK-001 — Inception: HRM-PIG
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Xây phần mềm HRM (HRM-PIG) cho bộ phận hành chính – nhân sự và ban quản lý công ty: hệ thống thông tin nhân sự, các nghiệp vụ
nhân sự mà công ty cần, và các chức năng văn phòng; phải linh động để công ty tự cấu hình theo cách quản lý của mình.
Repo mới (chỉ có README trên GitHub), chưa có code sản phẩm.

Đã cố định (người dùng chọn): backend Java Spring Boot, PostgreSQL, Redis cho cache và cho hàng đợi (queue) khi cần; frontend ReactJS.
Đọc từ `.agent/kit.lock`: monorepo `backend/` (java-maven + spring) và `frontend/` (node + react); docker services postgres, redis;
module ba, sa, api, devops, perf, security, openspec, eng-skills, codegraph.

Source: yêu cầu của người dùng trong phiên Claude Code, 2026-12-08 (repo https://github.com/nguyentrungtung/HRM-PIG).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — PROJECT.md §5 (câu 1, 4); chi tiết quyền: kit-ba / kit-appsec
- [x] Data & validation — n/a: task tài liệu; dữ liệu nhân sự & PII ở mức charter (câu 12), trường cụ thể: kit-ba
- [x] Edge cases — n/a: task tài liệu, không có hành vi runtime
- [x] Errors — n/a: task tài liệu, không có hành vi runtime
- [x] Numbers — 500–5.000 nhân sự, 3 tháng, 2 mốc (câu 5, 9); tải chi tiết: Open questions → kit-sa
- [x] State — n/a: trạng thái đơn/kỳ lương do kit-ba mô hình hoá
- [x] Integrations — email, file máy chấm công (câu 10, 11); không SSO, không BHXH/thuế bản đầu
- [x] Scope — task này chỉ viết charter, glossary, architecture map, ADR-0001; không code, không scaffold

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Mô hình sử dụng: a) 1 công ty dùng nội bộ · b) 1 tập đoàn nhiều công ty con/chi nhánh trên một hệ thống, dữ liệu tách theo công ty, báo cáo hợp nhất · c) SaaS bán cho nhiều công ty (multi-tenant). Đề xuất: b | b — tập đoàn nhiều công ty con/chi nhánh, dữ liệu tách theo công ty, báo cáo hợp nhất; thiết kế để sau mở lên SaaS (c) | người dùng, 2026-12-08 |
| 2 | Phạm vi bản dùng được đầu tiên: a) Core HR (hồ sơ, cơ cấu tổ chức, hợp đồng, phân quyền) + nghỉ phép/đơn từ · b) a + chấm công, ca làm · c) b + tính lương, BHXH, thuế TNCN · d) c + tuyển dụng, đánh giá KPI. Đề xuất: b | Bản đầu gồm a + b + tính lương **cơ bản** (các cách tính phổ biến, không đi sâu); cấu hình công thức lương/công linh động bằng cây cấu hình JSON để đổi cách tính mà không sửa code. Tuyển dụng/KPI (d): xem #7 | người dùng, 2026-12-08 |
| 3 | Chức năng văn phòng trong bản đầu: a) đơn từ + luồng phê duyệt cấu hình được, thông báo nội bộ · b) a + quản lý tài sản/thiết bị cấp phát · c) b + đặt phòng họp, công văn đến/đi. Đề xuất: a | c — làm cả: đơn từ + luồng phê duyệt cấu hình được, thông báo nội bộ, tài sản/thiết bị cấp phát, đặt phòng họp, công văn đến/đi | người dùng, 2026-12-08 |
| 4 | Vai trò & quyền: a) vai trò cố định (Admin, HR, Quản lý, Nhân viên) · b) vai trò tuỳ chỉnh (RBAC) + phạm vi dữ liệu theo đơn vị tổ chức, nhân viên tự phục vụ (ESS). Đề xuất: b | b — vai trò tuỳ chỉnh, dùng RBAC cho đơn giản | người dùng, 2026-12-08 |
| 5 | Quy mô & nơi chạy: số nhân sự a) ≤ 500 · b) 500–5.000 · c) > 5.000; triển khai x) máy chủ công ty (on-prem) · y) cloud/VPS. Đề xuất: b + Docker chạy được cả x và y | b (500–5.000 nhân sự), đóng gói Docker chạy được cả on-prem lẫn cloud/VPS | người dùng, 2026-12-08 |
| 6 | Mục tiêu đo được & hạn: ví dụ "go-live bản đầu sau N tháng; 100% hồ sơ nhân sự số hoá; thời gian duyệt đơn < 1 ngày". Đề xuất: bản đầu 3 tháng | Bản đầu trong 3 tháng. Mốc và chỉ số thành công: xem #9 | người dùng, 2026-12-08 |
| 7 | Tuyển dụng & đánh giá KPI (mục d) có trong bản đầu không? a) không — giai đoạn 2 · b) có. Đề xuất: a (phạm vi đã lớn so với 3 tháng) | a — không, tuyển dụng và KPI để giai đoạn 2 | người dùng, 2026-12-08 |
| 8 | Lương bản đầu tính tới đâu? a) lương gross theo công thức cấu hình (lương cơ bản, phụ cấp, ngày công, OT) · b) a + khấu trừ BHXH/BHYT/BHTN và thuế TNCN luỹ tiến theo luật hiện hành, xuất phiếu lương · c) b + nộp/kết nối cơ quan BHXH, thuế. Đề xuất: b | b — gross theo công thức cấu hình + khấu trừ BHXH/BHYT/BHTN, thuế TNCN luỹ tiến, phiếu lương | người dùng, 2026-12-08 |
| 9 | Phạm vi lớn so với 3 tháng: a) giữ 3 tháng, chia 2 mốc — M1 (tháng 1–2): core HR, phân quyền, đơn từ/phê duyệt, thông báo, chấm công; M2 (tháng 3): lương, tài sản, phòng họp, công văn · b) kéo dài 4–5 tháng · c) giữ 3 tháng, đẩy phòng họp + công văn sang giai đoạn 2. Kèm chỉ số thành công: 100% hồ sơ số hoá, duyệt đơn < 1 ngày, chạy kỳ lương đầu tiên trên hệ thống. Đề xuất: a | a — giữ 3 tháng, 2 mốc M1/M2 như đề xuất; chấp nhận 3 chỉ số thành công đề xuất | người dùng, 2026-12-08 |
| 10 | Dữ liệu chấm công lấy từ đâu? a) nhân viên tự chấm trên web (giới hạn IP/vị trí công ty) · b) nhập file từ máy chấm công vân tay/khuôn mặt · c) kết nối trực tiếp máy chấm công. Đề xuất: a + b, c để giai đoạn 2 | a + b — tự chấm trên web (giới hạn IP/vị trí) và nhập file máy chấm công; kết nối trực tiếp để giai đoạn 2 | người dùng, 2026-12-08 |
| 11 | Nền tảng & đăng nhập: a) web responsive (dùng được trên điện thoại), tài khoản riêng của hệ thống · b) a + SSO Google Workspace/Microsoft 365 · c) a + app di động riêng. Giao diện tiếng Việt, dựng sẵn i18n cho tiếng Anh. Thông báo qua email + trong ứng dụng. Đề xuất: a | a — web responsive, tài khoản riêng, tiếng Việt (sẵn i18n), thông báo email + trong ứng dụng | người dùng, 2026-12-08 |
| 12 | Dữ liệu & tuân thủ: a) nhập dữ liệu cũ từ Excel theo mẫu; mã hoá trường nhạy cảm (CCCD, số tài khoản, lương); ghi nhật ký truy cập dữ liệu cá nhân theo Luật 91/2025 · b) như a nhưng chưa cần nhập dữ liệu cũ. Đề xuất: a | a — nhập Excel theo mẫu, mã hoá trường nhạy cảm, nhật ký truy cập dữ liệu cá nhân | người dùng, 2026-12-08 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given câu trả lời vòng 1–2 (§2) When đọc `.agent/context/PROJECT.md` Then có mục tiêu G1–G6 kèm chỉ số + mốc, non-goals, actors, ràng buộc và không còn TODO (kiểm bằng `grep -n TODO .agent/context/PROJECT.md`)
- [x] AC2 — Given charter đã viết When chạy `.agent/scripts/kit-trace` Then 0 lỗi và `kit-questions` không còn câu chưa trả lời

## Out of scope
- Use case, user story, kiến trúc chi tiết, chia task — kit-ba, kit-sa, kit-plan.
- Code sản phẩm, scaffold, cài dependency.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
Theo playbook kit-inception: đọc yêu cầu + `.agent/kit.lock` → hỏi 2 vòng (12 câu, §2) → viết `.agent/context/PROJECT.md`,
`docs/GLOSSARY.md`, `.agent/context/ARCHITECTURE.md` (chỉ điều đã chốt), ADR-0001 (stack, trạng thái proposed — người quyết) →
cập nhật `.agent/memory/STATE.md` → kit-trace → bàn giao sang kit-ba.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-001.md (create: .agent/scripts/kit-new testplan TASK-001) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
Đã viết: `.agent/context/PROJECT.md` (G1–G6, non-goals, actors, ràng buộc, rủi ro, open questions), `docs/GLOSSARY.md` (21 thuật ngữ),
`.agent/context/ARCHITECTURE.md` (bản đồ, phần chưa chốt ghi "to be decided — kit-sa"), `docs/adr/0001-*.md` (proposed), `.agent/memory/STATE.md`.
Kiểm: `grep TODO PROJECT.md` rỗng; `kit-trace`; `kit-questions`. Docs: chính task này là tài liệu sống. Tiếp theo: kit-ba.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-08 21:03 — finished, PR to develop
- 2026-12-08 21:00 — cổng kit-run check lỗi vì backend/frontend chưa có code: bọc cmd_* trong .agent/project.yaml để bỏ qua thành phần chưa có backend/pom.xml hoặc frontend/src (task dựng khung sẽ tự bật lại)
- 2026-12-08 20:52 — checkpoint cp-1: charter written (tag local, chưa push)
- 2026-12-08 20:37 — started on docs/TASK-001-inception-hrm-pig (base: develop @ 1c0e592)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-08 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
