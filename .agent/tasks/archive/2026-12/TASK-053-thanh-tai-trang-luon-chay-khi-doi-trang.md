---
id: TASK-053
title: Thanh tải trang, chống bấm lặp, kéo-thả cây tổ chức, chế độ sáng/tối và màu menu
status: done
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
plan_approved: Tùng Nguyễn 2026-12-11 12:04
started: 2026-12-11
done: 2026-12-11
---
# TASK-053 — Thanh tải trang, chống bấm lặp, kéo-thả cây tổ chức, chế độ sáng/tối và màu menu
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

Yêu cầu thêm cùng phiên (Tùng Nguyễn, 2026-12-11, kèm ảnh trang Tổ chức và Hồ sơ nhân viên):
- Cây tổ chức (`OrgTreePage.tsx`, Ant `Tree`): chọn đơn vị rồi bấm nút ở khung phải mới thêm/sửa/chuyển; chuyển đơn vị chỉ
  qua `MoveDialog` (TreeSelect). API `POST /units/{id}/move` chỉ đổi `parentId` (null = cấp cao nhất; con đi theo; cha là
  chính nó/con của nó → 422 `ORG_UNIT_INVALID_PARENT`). Danh sách đơn vị **sắp theo tên**, không có thứ tự tự đặt giữa anh em.
- Hồ sơ nhân viên (`EmployeePage.tsx:55`): link "Danh sách nhân sự" (`employee.view.back`) trùng với breadcrumb.
- Chế độ tối: `ui-design-system.md` §2 **đã có** bảng màu tối (bg #0D1117, surface #161B22, border #30363D, text #E6EDF3,
  primary #4C8DFF…), nhưng code chỉ có `tokens` sáng; chưa có nút đổi, chưa dùng `theme.darkAlgorithm`.
- Menu: mục đang chọn hiện chỉ có nền xanh rất nhạt (Ant mặc định) + chữ thường (`theme.ts` Menu) → khó thấy.
  Đo: chữ trắng trên #1F6FEB = 4,6:1 (đạt AA); trên #4C8DFF (primary tối) = 3,2:1 (không đạt).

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
| Q4 | Thư viện cho cây kéo-thả? | CONFIRMED: Ant Design `Tree` có sẵn (`draggable`, `onDrop`), không thêm dependency; nút "+" trên mỗi dòng; giữ nút "Chuyển đơn vị" cho bàn phím | Tùng Nguyễn 2026-12-11 |
| Q5 | Thả xong có hỏi lại? | CONFIRMED: hỏi lại "Chuyển … vào …?" (nút xanh, không phải đỏ), xong có toast | Tùng Nguyễn 2026-12-11 |
| Q6 | Màu menu trái? | CONFIRMED: menu sáng; mục đang chọn nền xanh đậm chữ trắng + vạch 3 px bên trái; hover nền xám nhạt | Tùng Nguyễn 2026-12-11 |
| Q7 | Sáng/tối mặc định? | CONFIRMED: theo hệ điều hành; nút mặt trời/mặt trăng trên header đổi và nhớ lựa chọn | Tùng Nguyễn 2026-12-11 |
| Q8 | Thả "giữa hai đơn vị" nghĩa là gì khi anh em sắp theo tên? | Thành đơn vị cùng cấp (cùng cha với đơn vị bên cạnh); vị trí trong cấp vẫn theo tên | agent, theo API (không có thứ tự tự đặt) |
| Q9 | Người "chỉ xem" cây tổ chức? | Không có: trang Tổ chức chỉ quản trị hệ thống thấy (`navigation.ts` authority `ROLE_SYSTEM_ADMIN`), các nút sửa hiện cho mọi người vào trang; kéo-thả và "+" theo đúng quy tắc đó, backend vẫn kiểm quyền. AC10 bỏ vế "không quyền" | agent, đọc code khi làm (2026-12-11) |
| Q10 | Tên khoá localStorage | `layout:color-mode`, theo quy ước có sẵn (`layout:sider-collapsed`), thay cho `hrm.colorMode` ghi trong plan | agent 2026-12-11 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — When người dùng bấm sang một trang khác (đường dẫn đổi) Then thanh mỏng ở mép trên hiện ngay và chạy hiệu ứng.
- [x] AC2 — When trang mới đang tải dữ liệu lần đầu Then thanh vẫn chạy cho tới khi mọi truy vấn chưa có dữ liệu của trang xong (thành công hoặc lỗi).
- [x] AC3 — When code và dữ liệu đã có sẵn (cache) Then thanh vẫn hiện ít nhất 300 ms rồi tắt.
- [x] AC4 — When dữ liệu đã có được tải lại nền, hoặc chỉ query string đổi, hoặc lần mở app đầu tiên Then không hiện thanh.
- [x] AC5 — When bật "giảm chuyển động" Then thanh đứng yên (giữ AC7 của TASK-052).
- [x] AC6 — When bấm "Mở khoá" hoặc "Gửi lại thư mời" ở một dòng tài khoản Then đúng nút đó bận (vòng xoay, không bấm lại được) tới khi server trả lời; bấm 2 lần chỉ gửi 1 request; các dòng khác vẫn bấm được.
- [x] AC7 — When một agent thêm nút gửi dữ liệu mới Then luật `frontend.md` §1 bắt nút đó bận trong lúc gửi, và thanh tải là việc của khung trang (không tự làm trong trang).
- [x] AC8 — When người có quyền sửa kéo một đơn vị thả lên đơn vị khác (hoặc vào giữa hai đơn vị cùng cấp) Then hiện hộp thoại "Chuyển … vào …?"; xác nhận → gọi move với cha mới, toast "Đã chuyển …"; huỷ → không gửi gì, cây giữ nguyên.
- [x] AC9 — When thả vào chính nó hoặc vào nhánh con của nó Then không cho thả (không hỏi, không gửi); nếu server vẫn trả 422 thì hiện lỗi, không toast.
- [x] AC10 — When bấm "+" trên một dòng của cây Then mở hộp thoại thêm đơn vị con của đúng đơn vị đó (kéo-thả và "+" có cùng chỗ với các nút sửa hiện có — Q9).
- [x] AC11 — When xem hồ sơ nhân viên Then không còn link "Danh sách nhân sự" trên đầu trang (breadcrumb "Nhân sự" đã dẫn về danh sách).
- [x] AC12 — When lần đầu mở app Then chế độ sáng/tối theo cài đặt của máy; When bấm nút đổi trên header Then đổi ngay toàn app (Ant + Tailwind) và lần sau mở vẫn giữ lựa chọn.
- [x] AC13 — When ở chế độ tối Then chữ thường và chữ phụ đạt tương phản ≥ 4,5:1 (quét axe WCAG 2.1 AA ở cả hai chế độ).
- [x] AC14 — When một mục menu đang được chọn Then mục đó có nền xanh đậm, chữ trắng (≥ 4,5:1) và vạch 3 px bên trái, ở cả chế độ sáng và tối.

## Out of scope
- Khoá cả trang khi đang gửi (người dùng chọn khoá đúng nút — Q2).
- Thay Skeleton / `Table loading` trong trang (giữ như TASK-052).
- Sắp thứ tự tự đặt giữa các đơn vị cùng cấp (API không có; vẫn theo tên).
- Sơ đồ tổ chức dạng hình (org chart) — TASK-042.
- Đổi tên đơn vị ngay trên cây (vẫn qua hộp thoại Sửa).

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
5. Cây tổ chức: `Tree draggable` (chỉ khi có quyền sửa) với `allowDrop` chặn thả vào chính nó / nhánh con (dùng `subtreeIds`
   có sẵn); `onDrop` → cha mới = đơn vị đích (thả lên) hoặc cha của đơn vị đích (thả giữa) → `useConfirm` (thêm tuỳ chọn
   `tone: 'primary'`, mặc định vẫn đỏ) → `change.mutateAsync({ kind: 'move' … })` → toast `organization.tree.done.move` có sẵn.
   `titleRender` thêm nút "+" (`IconButton`, nhãn "Thêm đơn vị con của …") mở `UnitDialog` thêm con.
6. `EmployeePage`: bỏ link `employee.view.back` (và khoá i18n).
7. Sáng/tối: `tokens.ts` thêm `darkTokens` theo bảng §2; `buildTheme(t, { dark, reducedMotion })` dùng
   `theme.darkAlgorithm` khi tối; `app/providers.tsx` thêm `useColorMode()` (localStorage `hrm.colorMode` = light|dark, chưa
   chọn → `prefers-color-scheme`, theo dõi thay đổi của OS khi chưa chọn) và đặt `color-scheme` trên `<html>`. Nút đổi
   (`IconButton`, mặt trời/mặt trăng, `aria-pressed`) trên header qua prop `actions` của `AppLayout` (shared không biết app).
8. Menu: `theme.ts` Menu `itemSelectedBg = #1F6FEB` (cả hai chế độ — primary tối chỉ 3,2:1 với chữ trắng),
   `itemSelectedColor = #FFFFFF`, `itemHoverBg` xám nhạt; vạch trái bằng class Tailwind trên mục chọn
   (`.ant-menu-item-selected` `box-shadow: inset 3px 0 …`) trong `tailwind.css`. Bỏ ghi chú 4,26:1 cũ.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Thư viện NProgress / nprogress-react: thêm dependency cho việc ~60 dòng tự làm được, và không biết TanStack Query.
- Chuyển dữ liệu sang `loader` của React Router để `useNavigation` tự bao cả dữ liệu: phải viết lại mọi trang và cách
  cache — quá lớn so với lợi ích.
- Khoá cả trang khi đang gửi: người dùng không chọn (Q2).
- react-arborist / dnd-kit cho cây: thêm dependency, phải tự làm giao diện; cây ≤ 500 đơn vị nên Ant Tree đủ (Q4).
- Sidebar tối: người dùng chọn menu sáng (Q6).
- Chỉ chế độ sáng mặc định: người dùng chọn theo OS (Q7).

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- `frontend/src/shared/ui/NavigationProgress.tsx` (+ test), gắn sẵn trong `AppLayout` — mọi trang trong khung.
- `frontend/src/features/access/pages/AccountsPage.tsx` (+ `access.test.tsx`).
- `frontend/e2e/feedback.spec.ts` (thanh hiện khi đổi trang dù chunk nhanh).
- `frontend/src/features/organization/pages/OrgTreePage.tsx` (+ `organization.test.tsx`); `MoveDialog` giữ nguyên.
- `frontend/src/shared/ui/useConfirm.ts` (tuỳ chọn `tone`), `tokens.ts`, `theme.ts`, `tailwind.css`, `AppLayout.tsx` (prop `actions`).
- `frontend/src/app/providers.tsx` (chế độ màu), `app/` nút đổi chế độ; `features/employee/pages/EmployeePage.tsx`; i18n vi/en.
- `frontend/e2e/layout.spec.ts` (axe ở chế độ tối, menu chọn).
- `.agent/rules/project/frontend.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-053.md`.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Thanh không tắt nếu một truy vấn không có dữ liệu mà cứ tải lại (polling) → test "tắt khi truy vấn lỗi"; hiện tại không có
  polling. Truy vấn `enabled: false` không tính là đang tải.
- Thanh hiện ở trang khác cùng lúc có truy vấn chưa có dữ liệu (vd. hộp thoại mở truy vấn mới) — chỉ khi đang trong một lần
  đổi trang mới tính, nên mở hộp thoại không làm hiện thanh.
- Kéo-thả không dùng được bằng bàn phím / màn hình cảm ứng nhỏ → giữ nút "Chuyển đơn vị" (WCAG 2.5.7).
- Chế độ tối: màu Ant sinh bởi `darkAlgorithm` có thể lệch token → axe quét cả hai chế độ (AC13); Tailwind đọc `--ant-*` nên
  tự đổi theo; màu cứng trong code sẽ lộ → grep `#` trong `features/`.
- Rollback: `kit-task revert TASK-053` (chỉ frontend).

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
0. Plan + test plan; lưu trữ TASK-052; STATE/daily.
1. Test đỏ → `NavigationProgress` mới → xanh; e2e thanh khi đổi trang.
2. Test đỏ → nút dòng tài khoản bận → xanh.
3. Test đỏ → kéo-thả + nút "+" trên cây → xanh; bỏ link "Danh sách nhân sự".
4. Test đỏ → chế độ sáng/tối + nút đổi → xanh; màu menu chọn; e2e axe hai chế độ.
5. Luật + design-system doc.

## 4. Test plan
<!-- Link docs/qa/TASK-053.md (create: .agent/scripts/kit-new testplan TASK-053) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-053.md`

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Theo §3 Slices 0–5.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
**Hành vi mới**
- Thanh tải mép trên chạy **mỗi lần đổi trang**, tới khi code và dữ liệu đầu tiên của trang về (hoặc lỗi), tối thiểu 300 ms
  (chọn trang khác giữa chừng thì tính lại; truy vấn của trang đã rời không giữ thanh);
  không chạy khi tải lại nền, đổi query string, lần mở app đầu (`NavigationProgress` + `useIsFetching`).
- Tài khoản: "Mở khoá" / "Gửi lại email" bận đúng nút được bấm tới khi server trả lời, bấm 2 lần chỉ 1 request.
- Cây tổ chức: kéo-thả (thả lên = thành con, thả vào khe = cùng cấp), không thả được vào chính nó / nhánh con / chỗ cũ;
  hỏi "Chuyển … vào …?" (nút xanh), xong có toast, lỗi 422 hiện ở trang. Nút "+" trên mỗi dòng thêm đơn vị con.
  Giữ nút "Chuyển đơn vị" cho bàn phím.
- Hồ sơ nhân viên: bỏ link "Danh sách nhân sự" (breadcrumb "Nhân sự" đã dẫn về).
- Chế độ sáng/tối: theo OS lần đầu, nút mặt trời/mặt trăng trên header đổi và nhớ (`layout:color-mode`); `color-scheme` trên `<html>`.
- Menu: mục đang chọn nền #1F6FEB chữ trắng (4,6:1) + vạch 3 px bên trái, ở cả hai chế độ.
- Số trang đang chọn và tab đang chọn dùng màu `link` (đọc được ở chế độ tối). Nút "+" giữ phím của nó, cây không nuốt Space/mũi tên.
- Màu tối đo lại theo thuật toán tối của Ant (nó dịch màu gốc): primary #2F81F7 (→ #2B71D5, chữ trắng 4,75:1), thêm token
  `link` cho chữ màu thương hiệu (tên app dùng `text-link`), nút đỏ chữ tối ở chế độ tối (chữ trắng chỉ 3,6:1).

**Kiểm chứng**
- `npx vitest run`: 17 file, 91 test pass (develop trước task: 16 file, 73). `kit-run format_check lint typecheck build` xanh.
- `npx playwright test` (Chromium, API giả, chạy ở máy): 9 pass — thanh chạy/đứng yên, axe WCAG 2.1 AA chế độ tối cho khung
  và cho trang Vai trò + hộp thoại, mục menu chọn ở hai chế độ, hành trình xoá có xác nhận.
- Sau góp ý CodeRabbit trên PR #22: `npx vitest run` thêm 5 test (đồng hồ giả cho mốc 300 ms, đích mới giữa chừng, truy vấn
  của trang đã rời, nút "+" bằng bàn phím, thả vào nhánh con trên trang, số trang/tab đọc được ở chế độ tối); test bận nút giữ
  câu trả lời tới khi test thả thay vì chờ 300 ms.
- Chưa kiểm bằng mắt trong container — làm sau khi merge và build lại.

**Docs**: `.agent/rules/project/frontend.md` §1 (Page loading, No double submits, kéo-thả có lối thay thế) và §2 (sáng/tối, `text-link`);
`docs/architecture/ui-design-system.md` §2 (token tối đo lại, `link`, `selected`, `onDanger`), §5 (sáng/tối), §6 (NavigationProgress,
ColorModeButton, useConfirm `tone`, menu).

**Lệch so với plan**: AC10 bỏ vế "người không có quyền" (Q9); khoá localStorage `layout:color-mode` (Q10); thêm token `link`, `onDanger`
và đổi primary tối (axe phát hiện #4C8DFF trong bảng §2 không đạt sau thuật toán tối).

## Risks / rollback notes

## Progress log
- 2026-12-11 12:56 — checkpoint cp-9: split TC-15 test reference; record review of PR fixes
- 2026-12-11 12:56 — Review: BLOCKER 0 · MAJOR 0 · MINOR 8 fixed (CodeRabbit on PR #22: bar per target, left-behind queries, keyboard plus, tab/page colours, held answers, fake clock, docs) — by agent self-review of the diff [code 992eaca812d3]
- 2026-12-11 12:53 — checkpoint cp-8: fix PR review: bar per target, keyboard plus, tab colours
- 2026-12-11 12:53 — checkpoint cp-8: address PR review: bar per target, left-behind queries, keyboard plus, tab colours
- 2026-12-11 12:28 — finished, PR to develop
- 2026-12-11 12:24 — checkpoint cp-7: record review
- 2026-12-11 12:24 — Review: BLOCKER 0 · MAJOR 1 fixed (colour mode crashed the app when storage is blocked) · MINOR 1 fixed (memoised context value) — by agent self-review of the diff [code f4f53aaea28a]
- 2026-12-11 12:23 — checkpoint cp-6: guard colour-mode storage; rules and design-system docs
- 2026-12-11 12:20 — checkpoint cp-5: dark mode, link and danger colours, selected menu bar
- 2026-12-11 12:13 — checkpoint cp-4: org tree drag-drop and plus button; no back link
- 2026-12-11 12:13 — checkpoint cp-4: org tree drag-drop with confirm, plus button; drop duplicate back link
- 2026-12-11 12:09 — checkpoint cp-3: bar on every page change until first data; busy row buttons
- 2026-12-11 — plan-ok chạy bởi agent theo lời cho phép rõ ràng của Tùng Nguyễn trong chat ("Cho phép chạy plan-ok TASK-053 và tiếp tục").
- 2026-12-11 12:04 — Plan approved by Tùng Nguyễn
- 2026-12-11 12:03 — checkpoint cp-2: plan: org tree drag-drop, colour mode, menu colours
- 2026-12-11 11:52 — checkpoint cp-1: plan TASK-053, archive TASK-052
- 2026-12-11 11:49 — started in worktree ../HRM-TASK-053 on feature/TASK-053-thanh-tai-trang-luon-chay-khi-doi-trang (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
