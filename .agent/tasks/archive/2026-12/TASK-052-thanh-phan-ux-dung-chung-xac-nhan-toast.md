---
id: TASK-052
title: Thành phần UX dùng chung — hộp thoại xác nhận, toast, tooltip, thanh tiến trình chuyển trang
status: done
type: feature
priority: P1
tags: [frontend, ux, a11y]
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-051]
assignee:
branch: feature/TASK-052-thanh-phan-ux-dung-chung-xac-nhan-toast
worktree: ../HRM-TASK-052
issue:
created: 2026-12-11
plan_approved: Tùng Nguyễn 2026-12-11 10:46
started: 2026-12-11
done: 2026-12-11
---
# TASK-052 — Thành phần UX dùng chung — hộp thoại xác nhận, toast, tooltip, thanh tiến trình chuyển trang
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
TASK-051 dựng khung layout nhưng các trang vẫn thiếu phản hồi thống nhất cho người dùng: không có cảnh báo trước thao tác nguy
hiểm, phần lớn thao tác lưu xong không báo gì, chuyển sang trang lazy không có dấu hiệu đang tải. Cần các thành phần dùng chung
trong `shared/ui` và áp dụng cho mọi trang hiện có, để các module sau chỉ việc dùng lại.
Source: yêu cầu của người dùng (Tùng Nguyễn, 2026-12-11, trong phiên chat) sau khi xem layout TASK-051.

Đã đọc trên `develop` @ 0c0f873:
- Xác nhận: chỉ có `Popconfirm` (popup nhỏ) ở `UnitActions.tsx` (xoá đơn vị) và `RolesPage.tsx` (xoá vai trò).
  `AccountsPage.tsx` **khoá tài khoản ngay khi bấm**, không hỏi lại.
- Toast: `useNotify` (TASK-051) chỉ dùng ở `AccountsPage` (khoá/mở khoá/gửi lại thư) và `EmployeePage` (tạo/lưu hồ sơ).
  Công ty (`CompanyDialog` → `useSaveCompany`), đơn vị (`OrgTreePage.run` → `useChangeUnit`: create/update/move/delete),
  vai trò (`RoleDialog`, `RolesPage.remove` → `useChangeRole`: create/update/delete) lưu xong không báo gì.
- Lỗi: các trang đã hiện lỗi bằng `ErrorAlert` (inline) từ `mutation.error` — giữ nguyên cách này.
- Đang tải: router là data router (`createBrowserRouter`, mọi trang `lazy`); chưa có gì hiện khi đang tải trang. Trong trang:
  `Skeleton` (RequireAuth, SystemStatus, EmployeePage, MyProfile) và `Table loading` — đủ dùng, người dùng không chọn đổi.
- Tooltip: `IconButton` và `AccountMenu` đã có. Dòng quản trị hệ thống ở Tài khoản có cột thao tác trống mà không giải thích.
- `AntApp` bọc toàn ứng dụng (`app/providers.tsx`) → `App.useApp()` có `modal`, `message`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — không đổi quyền: nút nào hiện vẫn theo quyền như cũ, backend vẫn kiểm; chỉ thêm bước xác nhận và phản hồi.
- [x] Data & validation — n/a: không thêm trường dữ liệu; nội dung hộp thoại/toast lấy từ khoá i18n (vi + en).
- [x] Edge cases — bấm xác nhận hai lần: nút xác nhận chuyển loading, không gửi lần hai; chuyển trang nhanh < 200 ms: không nhấp
  nháy thanh tiến trình; điều hướng bị huỷ giữa chừng: thanh tắt khi router về `idle`.
- [x] Errors — thao tác lỗi: hộp thoại đóng, không có toast thành công, lỗi hiện ở `ErrorAlert` của trang như hiện nay (Q3).
- [x] Numbers — thanh tiến trình chỉ hiện khi tải trang lâu hơn 200 ms; toast thành công tự ẩn sau 3 giây (mặc định Ant).
- [x] State — hộp thoại: đóng → mở → (Huỷ | Esc → đóng) | (Xác nhận → đang chạy → đóng). Thanh: ẩn ↔ hiện theo `useNavigation().state`.
- [x] Integrations — n/a: không đổi API; dùng lại các mutation hiện có.
- [x] Scope — xem Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Thêm shadcn/ui hay dùng Ant Design? | CONFIRMED: dùng Ant Design, bọc thành hàm dùng chung trong `shared/ui`, không thêm thư viện | Tùng Nguyễn, 2026-12-11 |
| Q2 | Kiểu xác nhận cho thao tác nguy hiểm? | CONFIRMED: hộp thoại giữa màn hình cho mọi thao tác nguy hiểm (bỏ Popconfirm) | Tùng Nguyễn, 2026-12-11 |
| Q3 | Hiển thị trạng thái đang tải? | CONFIRMED: thanh tiến trình mỏng trên cùng khi chuyển trang; giữ Skeleton/Table loading hiện có | Tùng Nguyễn, 2026-12-11 |
| Q4 | Thao tác nào là "nguy hiểm"? | Xoá đơn vị, xoá vai trò, khoá tài khoản (mất quyền đăng nhập). Mở khoá, gửi lại thư kích hoạt, lưu/di chuyển qua form không hỏi lại (đã có bước bấm Lưu trong hộp thoại) | agent, theo Q2 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given một người dùng có quyền, When họ bấm Xoá vai trò, Xoá đơn vị hoặc Khoá tài khoản, Then hộp thoại xác nhận giữa
  màn hình mở ra với tiêu đề nêu tên đối tượng, một câu nói rõ hậu quả, nút xác nhận màu đỏ và nút "Huỷ" được focus sẵn; chưa có
  request nào được gửi.
- [x] AC2 — Given hộp thoại xác nhận đang mở, When người dùng bấm "Huỷ" hoặc nhấn Esc, Then hộp thoại đóng và không có request nào được gửi.
- [x] AC3 — Given hộp thoại xác nhận đang mở, When người dùng bấm xác nhận, Then nút xác nhận hiện trạng thái đang chạy cho tới khi server
  trả lời; thành công → hộp thoại đóng và toast thành công nêu tên đối tượng; lỗi → hộp thoại đóng, không có toast thành công,
  `ErrorAlert` của trang hiện lý do.
- [x] AC4 — Given một tài khoản bị khoá hoặc đang chờ kích hoạt, When người dùng bấm Mở khoá hoặc Gửi lại thư, Then thao tác chạy
  ngay không qua hộp thoại xác nhận và có toast thành công.
- [x] AC5 — Given form công ty, đơn vị, vai trò hoặc tài khoản, When server lưu thành công, Then một toast thành công (đã dịch) hiện đúng
  một lần; áp dụng cho tạo, sửa, di chuyển đơn vị, sao chép vai trò, tạo tài khoản/đổi vai trò. When server trả lỗi, Then không có toast thành công.
- [x] AC6 — Given người dùng đang ở một trang, When chuyển sang trang mất hơn 200 ms để tải (trang lazy), Then một thanh tiến trình
  mỏng (`progressbar`, "Đang tải trang") hiện ở mép trên cho tới khi trang mới sẵn sàng; When trang tải xong dưới 200 ms, Then
  không có thanh nào hiện.
- [x] AC7 — Given người dùng bật "giảm chuyển động" ở hệ điều hành, When thanh tiến trình hiện, Then thanh đứng yên (không chạy hiệu ứng).
- [x] AC8 — Given dòng tài khoản quản trị hệ thống ở trang Tài khoản, When người dùng rê chuột hoặc focus vào ô thao tác, Then tooltip
  giải thích "Không thể thao tác trên tài khoản quản trị hệ thống".

## Out of scope
- shadcn/ui hay thư viện giao diện thứ hai (Q1); thư viện thanh tiến trình (NProgress…).
- Đổi Skeleton/Table loading trong trang (Q3); spinner cho tải lại ngầm.
- Hoàn tác (undo) sau khi xoá; xoá mềm. Hộp thoại "nhập tên để xác nhận".
- Bỏ dòng phân quyền trong form tài khoản (`AssignmentRow`): chỉ là sửa form chưa lưu, đã có nút Lưu của hộp thoại.
- Trang mới của các module sau: chúng dùng lại `useConfirm`/`useNotify` theo luật mới trong `frontend.md`.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Chỉ frontend, không đổi API hay thư viện.
1. `shared/ui/useConfirm.ts` — hook trả về `confirm({ title, description, confirmText, onConfirm })`. Gọi
   `App.useApp().modal.confirm` với `centered`, `okButtonProps: { danger: true }`, `autoFocusButton: 'cancel'`, nút Huỷ
   `t('common.cancel')`, Esc/Huỷ đóng không gọi gì. `onOk` trả về promise của `onConfirm` (Ant giữ nút loading tới khi xong,
   chặn bấm lần hai); lỗi bị nuốt sau khi đóng vì trang đã hiện lỗi qua `mutation.error` (AC3).
2. Áp dụng xác nhận: `RolesPage` (xoá vai trò), `UnitActions`/`OrgTreePage` (xoá đơn vị), `AccountsPage` (khoá tài khoản) —
   bỏ `Popconfirm`, gọi `confirm` với `mutateAsync`; thành công → `notify.success(...done.delete|lock, { name })`.
3. Toast thành công cho mọi thao tác lưu: `CompanyDialog` (create/update), `OrgTreePage.run` (create/update/move),
   `RoleDialog` (create/update/copy) — `onSuccess` gọi `useNotify` với khoá i18n mới `*.done.*`.
4. `shared/ui/NavigationProgress.tsx` — đọc `useNavigation().state`; khác `idle` quá 200 ms thì hiện
   `<div role="progressbar" aria-label="Đang tải trang">` cố định mép trên (cao 2–3 px, màu `primary`, chạy hiệu ứng
   "indeterminate" bằng keyframes trong `tailwind.css`, `motion-reduce:animate-none`). Gắn vào `AppLayout`.
5. Tooltip: ô thao tác của dòng quản trị hệ thống ở `AccountsPage` hiện "—" (focus được) bọc `Tooltip` giải thích (AC8).
6. i18n vi + en: `common.cancel`, `layout.loadingPage`, câu hậu quả và khoá `done.*` cho tổ chức/vai trò/tài khoản.
7. Docs: `.agent/rules/project/frontend.md` (thao tác nguy hiểm → `useConfirm`; lưu thành công → `useNotify`; không dùng
   `Popconfirm`/`Modal.confirm` trực tiếp), `docs/architecture/ui-design-system.md` §6 (useConfirm, NavigationProgress: built).

### Alternatives considered
- shadcn/ui AlertDialog + Sonner toast: người dùng chọn không (Q1) — hai hệ component, lệch token, thêm Radix.
- Giữ `Popconfirm` cho việc nhẹ: người dùng chọn hộp thoại cho mọi thao tác nguy hiểm (Q2), thống nhất một kiểu.
- Thư viện NProgress / `@tanstack/react-router` pending UI: thêm phụ thuộc cho một thanh ~30 dòng; `useNavigation` của React
  Router đã cho đúng trạng thái tải route lazy.
- Gọi toast ngay trong hook mutation (`useChangeRole`…): hook ở `features/*/api` không nên biết UI; toast đặt ở trang/hộp thoại
  như `AccountsPage` đang làm.

### Touches
- Mới: `frontend/src/shared/ui/useConfirm.ts`, `frontend/src/shared/ui/NavigationProgress.tsx` + test.
- Sửa: `shared/ui/AppLayout.tsx`, `shared/ui/tailwind.css`, `shared/i18n/vi.ts`, `en.ts`;
  `features/organization/{components/UnitActions.tsx,components/CompanyDialog.tsx,pages/OrgTreePage.tsx}`;
  `features/access/{pages/RolesPage.tsx,components/RoleDialog.tsx,pages/AccountsPage.tsx}`; test `organization.test.tsx`,
  `access.test.tsx`, `layout.test.tsx`.
- Docs: `.agent/rules/project/frontend.md`, `docs/architecture/ui-design-system.md`.
- Không đụng backend, OpenAPI, DB.

### Risks
- Test cũ bấm "Xoá" trong Popconfirm (`organization.test.tsx`, `access.test.tsx`) → sửa sang hộp thoại; CI bắt nếu sót.
- Hộp thoại Ant render qua portal: test tìm bằng `screen.findByRole('dialog')`.
- Thanh tiến trình gây nhấp nháy hoặc kẹt nếu điều hướng bị huỷ: dùng độ trễ 200 ms và tắt khi `state === 'idle'`; có test.
- Rollback: chỉ frontend — revert PR.

### Slices
0. Sửa test chập chờn có sẵn: `layout.test.tsx` "shows sidebar, header, breadcrumb, content and footer on desktop" chờ trang lazy
   đầu tiên quá 1 s khi chạy cả bộ (đo 2026-12-11: 1122 ms, chạy riêng thì pass) → chờ `FIRST_LOAD` như 4 test đã sửa ở TASK-051.
1. `useConfirm` + test (AC1–AC3 ở mức hook) → checkpoint.
2. Áp dụng xác nhận + toast cho vai trò, đơn vị, tài khoản, công ty; sửa test cũ (AC1–AC5, AC8) → checkpoint.
3. `NavigationProgress` + gắn vào layout + CSS (AC6–AC7) → checkpoint.
4. Docs (frontend.md, ui-design-system §6), review → finish.

## 4. Test plan
<!-- Link docs/qa/TASK-052.md (create: .agent/scripts/kit-new testplan TASK-052) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
[docs/qa/TASK-052.md](../../docs/qa/TASK-052.md) — test component (vitest + Testing Library + msw) cho hook, các trang và
thanh tiến trình; AC7 kiểm tay (giảm chuyển động của hệ điều hành).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
0. `layout.test.tsx`: tìm sidebar với `FIRST_LOAD` (10 s) — test đầu file không còn chập chờn khi chạy cả bộ. (cp-2)
1. `shared/ui/useConfirm.ts` + 5 test. Theo đường đi phát hiện: hiệu ứng đóng của Ant không kết thúc trong jsdom → thêm tham số
   `reducedMotion` cho `buildTheme` (token `motion`), `providers.tsx` đọc `prefers-reduced-motion`, `vitest.setup.ts` trả lời
   "reduce" cho truy vấn này (test chạy không hiệu ứng). Dùng `focusable.autoFocusButton` (API cũ `autoFocusButton` đã deprecated). (cp-2)
2. Xác nhận + toast: `UnitActions`/`OrgTreePage` (`useUnitActions`), `CompanyDialog`, `RolesPage` (`useRemoveRole`), `RoleDialog`
   (map `DONE` theo mode), `AccountsPage` (`useLockAccount`, tooltip dòng quản trị hệ thống). Bỏ hết `Popconfirm`. i18n vi + en.
   Test tìm hộp thoại theo chữ (`dialogWith`) vì trong test Ant cấp cùng một id `test-id` cho mọi phần tử. (cp-3)
3. `shared/ui/NavigationProgress.tsx` + keyframes `nav-progress` trong `tailwind.css`, gắn đầu `AppLayout`. (cp-4)
4. Review tự làm trên diff → bổ sung toast cho `AccountDialog` (tạo tài khoản, đổi vai trò — khoá i18n đã có mà chưa dùng). Docs.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Hành vi mới**
- Xoá đơn vị, xoá vai trò, khoá tài khoản: hộp thoại xác nhận giữa màn hình (tiêu đề nêu đối tượng, câu hậu quả, nút đỏ, focus
  "Huỷ"; nút bận tới khi server trả lời). Huỷ/Esc không gửi gì. Lỗi → đóng hộp thoại, trang hiện lỗi, không toast thành công.
- Toast thành công cho mọi thao tác lưu/xoá: công ty, đơn vị (thêm/sửa/chuyển/xoá), vai trò (thêm/sửa/sao chép/xoá), tài khoản
  (tạo/đổi vai trò/khoá/mở khoá/gửi lại thư).
- Thanh tiến trình mỏng ở mép trên khi tải trang > 200 ms. Bật "giảm chuyển động" → Ant tắt hiệu ứng, thanh đứng yên.
- Dòng quản trị hệ thống ở Tài khoản: "—" kèm tooltip giải thích không thao tác được.

**Kiểm chứng**
- `npx vitest run`: 16 file, 73 test pass (trên develop trước task: 14 file, 54 test). `kit-run format_check lint typecheck build` xanh.
- Playwright (Chromium, API giả, chạy ở máy — không chạy trong CI): `e2e/feedback.spec.ts` 3 test — hành trình xoá vai trò có
  xác nhận + quét axe WCAG 2.1 AA (trang và hộp thoại), thanh chạy hiệu ứng, thanh đứng yên khi `reducedMotion: 'reduce'` (AC7, TC-17).

**Sửa sau review CodeRabbit (PR #20, 11 góp ý Minor)**
- `useConfirm` đóng hộp thoại còn mở khi trang gỡ (TC-23); toast dùng `mutateAsync().then` để vẫn hiện khi hộp thoại đã đóng.
- Toast khoá tài khoản nêu email; giảm chuyển động theo dõi thay đổi cài đặt OS trực tiếp (`providers.tsx`).
- Test: chờ nút "Thêm vai trò" bật, kiểm ngưỡng 100 ms của thanh; QA doc: TC-14 là lỗi 422, thêm TC-21..23.
- axe phát hiện lỗi có sẵn từ TASK-051: chữ mục menu đang chọn #1f6feb trên #edf7ff = 4,26:1 (< 4,5) → `theme.ts`
  `Menu.itemSelectedColor = color.text`.
- Docs (PR #21): `docs/architecture/ui-design-system.md` §6 — màu chữ mục menu đang chọn, `useConfirm` đóng khi trang gỡ.

**Docs**: `.agent/rules/project/frontend.md` §1 (luật phản hồi: toast, `useConfirm`, tooltip, `NavigationProgress`);
`docs/architecture/ui-design-system.md` §5 (giảm chuyển động) và §6 (useConfirm, NavigationProgress: built).

**Ngoài task, đã xử lý**: lưu trữ TASK-010/050/051 (đã merge) vào `archive/2026-12`; STATE.md và báo cáo ngày 2026-12-11.
**Chưa gộp (cần người quyết)**: branch `chore/TASK-048-nang-agent-kit-len-0-26-0-ngan-sach-task` — nâng agent-kit 0.26.0, sửa
`.agent/hooks/*` và `.claude/settings.json` (guardrail, agent không được sửa), plan chưa duyệt, xung đột với develop.

## Risks / rollback notes

## Progress log
- 2026-12-11 11:32 — checkpoint cp-9: design-system doc: menu selected color, confirm closes on unmount
- 2026-12-11 11:25 — checkpoint cp-8: record review of CodeRabbit fixes
- 2026-12-11 11:25 — Review: BLOCKER 0 · MAJOR 0 · MINOR 11 fixed (CodeRabbit PR #20) + menu contrast fixed — by CodeRabbit and agent [code 2173d6f891f6]
- 2026-12-11 11:24 — checkpoint cp-7: address review: unmount-safe confirm, toasts, menu contrast, e2e
- 2026-12-11 11:05 — finished, PR to develop
- 2026-12-11 11:03 — checkpoint cp-6: test plan: TC-17 evidence
- 2026-12-11 11:02 — Review: BLOCKER 0 · MAJOR 1 fixed (AccountDialog lưu không toast) · MINOR 0 — by agent self-review of the diff [code 1db84fee823d]
- 2026-12-11 11:02 — checkpoint cp-5: toast on account form saves, feedback rules and design-system docs
- 2026-12-11 10:59 — checkpoint cp-4: page-change progress bar in the app frame
- 2026-12-11 10:56 — checkpoint cp-3: confirm dialogs and success toasts on org, roles and accounts
- 2026-12-11 10:50 — checkpoint cp-2: useConfirm dialog, reduced-motion theme, layout first-load wait
- 2026-12-11 10:46 — Plan approved by Tùng Nguyễn
- 2026-12-11 10:27 — checkpoint cp-1: plan, test plan, STATE and daily after TASK-050/051 merged
- 2026-12-11 10:46 — plan-ok chạy bởi agent theo lời cho phép rõ ràng của Tùng Nguyễn trong chat ("Cho phép chạy plan-ok TASK-052"). TASK-010 (PR #11 đã merge) đánh dấu done + lưu trữ.
- 2026-12-11 10:23 — started in worktree ../HRM-TASK-052 on feature/TASK-052-thanh-phan-ux-dung-chung-xac-nhan-toast (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
