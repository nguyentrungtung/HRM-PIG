---
id: TASK-053
title: Thanh tải trang luôn chạy khi đổi trang và chống bấm lặp nút gửi
status: in-progress
type: feature
priority: P2
tags: [frontend, ux, a11y]
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-052]
assignee:
branch: feature/TASK-053-thanh-tai-trang-luon-chay-khi-doi-trang
worktree: ../HRM-TASK-053
issue:
created: 2026-12-11
plan_approved:
started: 2026-12-11
done:
---
# TASK-053 — Thanh tải trang luôn chạy khi đổi trang và chống bấm lặp nút gửi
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
Sau khi TASK-052 merge (develop @ 479fb23), người dùng mở container và **không thấy thanh tải trang** khi đổi trang, và muốn
chặn bấm lặp ở các nút gửi dữ liệu, ghi thành luật để không quên.
Source: yêu cầu của người dùng (Tùng Nguyễn, 2026-12-11, trong phiên chat, kèm ảnh màn hình trang Vai trò).

Đã đọc trên `develop` @ 479fb23:
- `shared/ui/NavigationProgress.tsx` chỉ dựa vào `useNavigation()` (router đang tải chunk `lazy`) và **chỉ hiện sau 200 ms**.
  Chunk trang nhỏ (0,7–20 kB, đã cache) nên đổi trang xong ngay → thanh không bao giờ hiện. Dữ liệu của trang tải **sau** khi
  trang đã hiện (TanStack Query trong trang; 14 lời gọi `useQuery`), thanh không biết tới.
- Chống bấm lặp — đã có: `confirmLoading` ở CompanyDialog, UnitDialog, MoveDialog, RoleDialog, AccountDialog; `loading` ở
  LoginPage, ActivatePage, EmployeeForm; `AccountMenu` đăng xuất `disabled` khi đang gửi; `useConfirm` giữ nút bận.
- Chống bấm lặp — **thiếu**: `AccountsPage` nút "Mở khoá" và "Gửi lại thư mời" gọi `change.mutateAsync` trực tiếp, không bận/khoá
  → bấm 2 lần gửi 2 request.
- Toast khi sửa đã có: công ty, đơn vị, vai trò, tài khoản (TASK-052), hồ sơ nhân viên (`employee.form.saved`, TASK-017).
- `shared/ui` chưa dùng `@tanstack/react-query` (đã là dependency, dùng trong `app/providers.tsx`).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: mọi người dùng đã đăng nhập, không đổi quyền
- [x] Data & validation — n/a: không đổi dữ liệu / API
- [x] Edge cases — đổi trang liên tiếp (thanh chạy tiếp, không nháy); dữ liệu đã có trong cache (chỉ thời gian tối thiểu);
  tải lại nền (refetch) không hiện thanh; truy vấn lỗi → thanh dừng, trang hiện lỗi; bấm nút gửi 2 lần → 1 request
- [x] Errors — n/a: lỗi vẫn hiện như cũ (`ErrorAlert`); thanh tắt khi truy vấn lỗi
- [x] Numbers — thời gian hiện tối thiểu 300 ms (Q2)
- [x] State — thanh: ẩn → chạy (đổi trang) → ẩn (code + dữ liệu đầu tiên xong và đã đủ 300 ms); nút: thường → bận → thường
- [x] Integrations — n/a: chỉ frontend
- [x] Scope — xem "Out of scope"

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Thanh tải hiện thế nào? | CONFIRMED: luôn chạy mỗi lần đổi trang, kéo dài tới khi code **và** dữ liệu đầu tiên của trang về xong, tối thiểu ~300 ms | Tùng Nguyễn 2026-12-11 |
| Q2 | Chống bấm lặp ở mức nào? | CONFIRMED: khoá đúng nút đang gửi (vòng xoay, không bấm lại tới khi server trả lời); nút khác vẫn dùng được; ghi thành luật | Tùng Nguyễn 2026-12-11 |
| Q3 | "Đổi trang" gồm đổi query string (lọc, phân trang)? | Không — chỉ khi đường dẫn (pathname) đổi; lọc/phân trang dùng `loading` của bảng như hiện tại | agent, theo Q1 "mỗi lần đổi trang" |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [ ] AC1 — When người dùng bấm sang một trang khác (đường dẫn đổi) Then thanh mỏng ở mép trên hiện ngay và chạy hiệu ứng.
- [ ] AC2 — When trang mới đang tải dữ liệu lần đầu Then thanh vẫn chạy cho tới khi mọi truy vấn chưa có dữ liệu của trang xong (thành công hoặc lỗi).
- [ ] AC3 — When code và dữ liệu đã có sẵn (cache) Then thanh vẫn hiện ít nhất 300 ms rồi tắt.
- [ ] AC4 — When dữ liệu đã có được tải lại nền, hoặc chỉ query string đổi, hoặc lần mở app đầu tiên Then không hiện thanh.
- [ ] AC5 — When bật "giảm chuyển động" Then thanh đứng yên (giữ AC7 của TASK-052).
- [ ] AC6 — When bấm "Mở khoá" hoặc "Gửi lại thư mời" ở một dòng tài khoản Then đúng nút đó bận (vòng xoay, không bấm lại được) tới khi server trả lời; bấm 2 lần chỉ gửi 1 request; các dòng khác vẫn bấm được.
- [ ] AC7 — When một agent thêm nút gửi dữ liệu mới Then luật `frontend.md` §1 bắt nút đó bận trong lúc gửi, và thanh tải là việc của khung trang (không tự làm trong trang).

## Out of scope
- Khoá cả trang khi đang gửi (người dùng chọn khoá đúng nút — Q2).
- Thay Skeleton / `Table loading` trong trang (giữ như TASK-052).
- Đổi giao diện khung trang (sidebar, header, footer) — review layout ghi ở §7.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. `NavigationProgress` viết lại: bắt đầu khi `useLocation().pathname` đổi (bỏ lần render đầu); tiếp tục khi
   `useNavigation().state !== 'idle'` **hoặc** `useIsFetching({ predicate: q => q.state.data === undefined }) > 0`; tắt khi cả hai
   xong **và** đã đủ `MIN_MS = 300`. Bỏ ngưỡng chờ 200 ms. Giữ `role="progressbar"`, nhãn, class `motion-reduce:`.
2. `AccountsPage`: nút "Mở khoá" / "Gửi lại thư mời" nhận `loading` khi `change.isPending` và `change.variables` là đúng
   (id, kind) của nút đó; Ant `Button loading` chặn bấm lại.
3. Luật: `frontend.md` §1 thêm "Chống bấm lặp" (mọi nút gửi dữ liệu: `loading`/`confirmLoading` theo `isPending` của đúng
   mutation; nút trong dòng chỉ bận ở dòng đó) và sửa câu về `NavigationProgress` (luôn chạy khi đổi trang, tính cả dữ liệu đầu).
   `ui-design-system.md` §6 cập nhật dòng NavigationProgress.
4. Lưu trữ TASK-052 (đã merge) vào `archive/2026-12`; STATE.md và báo cáo ngày.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Thư viện NProgress / nprogress-react: thêm dependency cho việc ~60 dòng tự làm được, và không biết TanStack Query.
- Chuyển dữ liệu sang `loader` của React Router để `useNavigation` tự bao cả dữ liệu: phải viết lại mọi trang và cách
  cache — quá lớn so với lợi ích.
- Khoá cả trang khi đang gửi: người dùng không chọn (Q2).

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- `frontend/src/shared/ui/NavigationProgress.tsx` (+ test), gắn sẵn trong `AppLayout` — mọi trang trong khung.
- `frontend/src/features/access/pages/AccountsPage.tsx` (+ `access.test.tsx`).
- `frontend/e2e/feedback.spec.ts` (thanh hiện khi đổi trang dù chunk nhanh).
- `.agent/rules/project/frontend.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-053.md`.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Thanh không tắt nếu một truy vấn không có dữ liệu mà cứ tải lại (polling) → test "tắt khi truy vấn lỗi"; hiện tại không có
  polling. Truy vấn `enabled: false` không tính là đang tải.
- Thanh hiện ở trang khác cùng lúc có truy vấn chưa có dữ liệu (vd. hộp thoại mở truy vấn mới) — chỉ khi đang trong một lần
  đổi trang mới tính, nên mở hộp thoại không làm hiện thanh.
- Rollback: `kit-task revert TASK-053` (chỉ frontend).

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
0. Plan + test plan; lưu trữ TASK-052; STATE/daily.
1. Test đỏ → `NavigationProgress` mới → xanh; e2e thanh khi đổi trang.
2. Test đỏ → nút dòng tài khoản bận → xanh.
3. Luật + design-system doc.

## 4. Test plan
<!-- Link docs/qa/TASK-053.md (create: .agent/scripts/kit-new testplan TASK-053) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-053.md`

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Theo §3 Slices 0–3.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-11 11:52 — checkpoint cp-1: plan TASK-053, archive TASK-052
- 2026-12-11 11:49 — started in worktree ../HRM-TASK-053 on feature/TASK-053-thanh-tai-trang-luon-chay-khi-doi-trang (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
