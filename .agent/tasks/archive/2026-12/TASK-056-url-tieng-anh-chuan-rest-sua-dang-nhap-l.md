---
id: TASK-056
title: URL tiếng Anh chuẩn REST, sửa đăng nhập lần đầu, menu mở đúng nhóm, phản hồi kéo-thả cây
status: done
type: bugfix
priority: P1
tags: [frontend, ux, routing]
size: M
template: 4
goal_ref: G1
change: 
depends_on: [TASK-053]
assignee:
branch: bugfix/TASK-056-url-tieng-anh-chuan-rest-sua-dang-nhap-l
worktree: ../HRM-TASK-056
issue:
created: 2026-12-11
plan_approved: Tùng Nguyễn 2026-12-11 14:00
started: 2026-12-11
done: 2026-12-11
---
# TASK-056 — URL tiếng Anh chuẩn REST, sửa đăng nhập lần đầu, menu mở đúng nhóm, phản hồi kéo-thả cây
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

Source: yêu cầu của Tùng Nguyễn trong chat, 2026-12-11, sau khi xem bản build từ `develop` @ aaa0854 (3 ảnh chụp màn hình).

Bốn việc:
1. **URL trang đang là tiếng Việt** (`/dang-nhap`, `/ho-so-cua-toi`, `/nhan-su`, `/to-chuc/cong-ty`, `/phan-quyen/vai-tro`, …).
   Muốn tiếng Anh, theo chuẩn REST, và ghi thành luật dự án để không lệch nữa. API backend đã đúng (`docs/api/openapi.yaml`:
   `/employees`, `/companies`, `/units`, `/roles`, `/accounts`, `/auth/*`) — chỉ URL trang của SPA và link kích hoạt trong thư mời
   (`InvitationMailer`: `/kich-hoat?token=`) là tiếng Việt.
2. **Đăng nhập lần đầu không vào được, lần hai mới vào.** Đo trong log nginx của container frontend: lần 1 `POST /auth/login` 204 và
   `GET /auth/me` 200 nhưng trang vẫn ở `/dang-nhap`; lần 2 mới sang `/`. Lặp lại 2 lần, mỗi lần sau khi đăng xuất. Nguyên nhân (đọc
   code): cache TanStack có `me = null` (từ lần đăng xuất / lần `RequireAuth` gặp 401). `useLogin` gọi `invalidateQueries(me)` — ở trang
   đăng nhập không ai theo dõi `me` nên **không tải lại**; `navigate('/')` → `RequireAuth` đọc `null` cũ → quay về `/dang-nhap`. Lần tải
   lại nền xong thì cache mới có tài khoản, nên lần 2 vào được. Không phải lỗi CSRF: curl và trình duyệt với cookie mới/cũ đều trả 401
   đúng ở lần 1 khi sai mật khẩu.
3. **Menu mở hết khi vào app.** `SideMenu` đặt `defaultOpenKeys` = mọi nhóm: khi thanh bên mở rộng thì mọi nhóm xổ xuống; khi thu gọn
   (64 px) thì mọi popup con hiện cùng lúc chồng lên trang (tái hiện được ở `/to-chuc`). Muốn: mặc định chọn "Trang chủ"; chỉ nhóm chứa
   trang đang mở mới xổ xuống.
4. **"Cây tổ chức kéo-thả không chạy."** Thử trong Chrome trên container: kéo "Phòng Kế toán" thả **lên** "Phòng Kinh doanh" → hỏi xác
   nhận → `POST /units/{id}/move` 200, toast, cây cập nhật (đã chuyển lại chỗ cũ). Vậy kéo-thả chạy, nhưng thả **cạnh** một đơn vị cùng
   cha (hoặc lệch sang trái một chút) thì `dropParent` trả "không đổi gì" và trang **im lặng** — không hỏi, không báo, hàng đích không
   được tô rõ khi đang kéo. Người dùng thấy như không chạy.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->

- [x] Actor & permission — mọi người dùng đã đăng nhập (menu, URL); trang Tổ chức chỉ quản trị hệ thống (không đổi). Quyền giữ nguyên.
- [x] Data & validation — n/a: không thêm dữ liệu; chỉ đổi đường dẫn. Đoạn đường dẫn: chữ thường, ASCII, kebab-case.
- [x] Edge cases — URL tiếng Việt cũ: không chuyển hướng, hiện trang 404 (Q2). Thả cạnh đơn vị cùng cha = không đổi → báo (Q1).
  Đăng nhập khi `/auth/me` lỗi mạng: hiện lỗi đăng nhập chung, ở lại trang.
- [x] Errors — đăng nhập sai: giữ thông báo cũ. Thả không đổi gì: thông báo info. URL cũ: trang 404 sẵn có.
- [x] Numbers — n/a: không có số liệu mới.
- [x] State — menu: nhóm mở = nhóm chứa trang hiện tại (một nhóm), người dùng vẫn tự mở/đóng nhóm khác; thu gọn: không mở popup nào.
- [x] Integrations — link trong thư mời (backend `InvitationMailer`) đổi sang `/activate?token=`; API không đổi.
- [x] Scope — xem Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Cây tổ chức "chưa sửa" là gì: kéo-thả không chạy / nút trên từng dòng / thêm thông tin / công ty làm gốc? | Kéo-thả không chạy | Tùng Nguyễn 2026-12-11 |
| Q2 | URL tiếng Việt cũ có chuyển hướng sang URL mới không? | Không chuyển hướng (app chưa chạy thật) | Tùng Nguyễn 2026-12-11 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->

- [x] AC1 — Given mọi route của SPA, When đọc cấu hình router, Then mỗi đoạn tĩnh của đường dẫn là chữ thường ASCII kebab-case và là
  tên tài nguyên có trong `docs/api/openapi.yaml` hoặc trong danh sách từ giao diện được phép (`login`, `activate`, `me`, `new`,
  `system-status`) — test bắt mọi URL tiếng Việt / sai chuẩn.
- [x] AC2 — Given bảng đổi URL ở §3, When mở từng URL mới, Then đúng trang + breadcrumb hiện; When mở URL tiếng Việt cũ, Then trang 404.
- [x] AC3 — Given thư mời kích hoạt, When backend gửi thư, Then link là `<app>/activate?token=…`.
- [x] AC4 — Given chưa đăng nhập (cache `me` = null sau 401 hoặc sau đăng xuất), When đăng nhập đúng **một lần**, Then vào ngay trang
  chủ (không quay lại trang đăng nhập).
- [x] AC5 — Given vào app ở "/", When thanh bên mở rộng, Then "Trang chủ" được chọn và không nhóm nào xổ xuống; When ở một trang con
  (vd. Tài khoản), Then chỉ nhóm của nó (Phân quyền) xổ xuống.
- [x] AC6 — Given thanh bên thu gọn, When vào app hoặc đổi trang, Then không popup menu con nào hiện tới khi người dùng rê chuột / bấm
  vào biểu tượng nhóm.
- [x] AC7 — Given cây tổ chức, When thả một đơn vị vào chỗ nó đang ở (cạnh đơn vị cùng cha), Then hiện thông báo hướng dẫn "thả lên
  giữa một đơn vị để chuyển vào trong", không gửi request.
- [x] AC8 — Given đang kéo, When rê lên một đơn vị nhận được, Then hàng đó được tô nền rõ (đủ tương phản cả sáng/tối); trình duyệt thật
  (Playwright, chuột thật) kéo-thả → hỏi → `POST /units/{id}/move`.
- [x] AC9 — Given luật dự án, When đọc `.agent/rules/project/frontend.md` và `backend.md`, Then có luật URL (tiếng Anh, REST, khai
  báo một chỗ trong `shared/paths.ts`, test chặn) và tài liệu (README, `docs/modules/employee.md`, `ui-design-system.md`) dùng URL mới.

## Out of scope

- Đổi tên API backend (đã đúng chuẩn). Chuyển hướng URL cũ (Q2). Sắp xếp thứ tự anh em trong cây (chưa có trường thứ tự).
- Sửa tài liệu lịch sử (`docs/qa/TASK-0xx.md` cũ, báo cáo ngày) — chúng ghi lại URL của thời điểm đó.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
**URL mới (tiếng Anh, tài nguyên số nhiều như API, kebab-case):**

| Trang | Cũ | Mới |
|---|---|---|
| Đăng nhập / Kích hoạt | `/dang-nhap`, `/kich-hoat` | `/login`, `/activate` |
| Hồ sơ của tôi | `/ho-so-cua-toi` | `/me` (như `/auth/me`, `/employees/me`) |
| Nhân sự: danh sách / thêm / chi tiết | `/nhan-su`, `/nhan-su/moi`, `/nhan-su/:id` | `/employees`, `/employees/new`, `/employees/:id` |
| Cơ cấu tổ chức / Công ty | `/to-chuc`, `/to-chuc/cong-ty` | `/units`, `/companies` |
| Vai trò / Tài khoản | `/phan-quyen/vai-tro`, `/phan-quyen/tai-khoan` | `/roles`, `/accounts` |
| Trạng thái hệ thống | `/he-thong` | `/system-status` |

Nhãn menu và breadcrumb vẫn tiếng Việt qua i18n — chỉ URL đổi. Breadcrumb theo URL nên "Tổ chức ›" và "Phân quyền ›" (cha không
có trang riêng) không còn ở breadcrumb; nhóm menu giữ nguyên.

1. **Một chỗ khai báo:** `frontend/src/shared/paths.ts` (ở `shared` vì các feature không được import `app`) — hằng `paths` (`paths.login`, `paths.employee(id)`, …). Router, menu,
   `navigate`, `<Link>`, test dùng hằng này; không gõ chuỗi URL rải rác.
2. **Test chặn lệch chuẩn** (`app/__tests__/paths.test.ts`): duyệt cây route, mỗi đoạn tĩnh phải khớp `^[a-z0-9]+(-[a-z0-9]+)*$` và
   nằm trong tập đoạn đường dẫn của `docs/api/openapi.yaml` ∪ {`login`, `activate`, `me`, `new`, `system-status`}. Thêm trang mới
   có tên tiếng Việt → test đỏ.
3. **Backend:** `InvitationMailer` link `/activate?token=`; sửa regex trong `AccountIntegrationTest`.
4. **Đăng nhập:** `useLogin` sau khi 204 thì **tải `me` và ghi vào cache** (`queryClient.query` với `staleTime: 0` — `fetchQuery`
   đã deprecated trong TanStack v5, ESLint chặn) rồi mới xong, nên
   `RequireAuth` thấy tài khoản ngay; hàm tải `me` dùng chung với `useMe`.
5. **Menu:** `SideMenu` điều khiển `openKeys`: mở rộng → `[nhóm chứa trang hiện tại]` (đổi trang sang nhóm khác thì nhóm đó mở, nhóm
   cũ đóng; người dùng vẫn tự bấm mở/đóng); thu gọn → `[]` (popup chỉ hiện khi rê/bấm). `AppLayout` truyền `collapsed` vào `renderMenu`.
   "/" → chọn "Trang chủ" (đã đúng, thêm test).
6. **Cây tổ chức:** thả không đổi gì → `notify.info` hướng dẫn; hàng đích khi kéo tô nền primary chữ trắng
   (`--ant-color-text-light-solid`) trong `tailwind.css` (đủ tương phản hai chế độ); thêm Playwright kéo bằng chuột thật.
   **Lệch so với plan (phát hiện khi chạy Playwright):** Ant Tree (rc-tree) quyết "thả vào trong" hay "thả cạnh" theo độ lệch
   **ngang** của chuột so với lúc bắt đầu kéo, không theo vị trí trên hàng — kéo thẳng lên một hàng là "thả cạnh" (cùng cha → không
   đổi gì), đúng như người dùng gặp; `.drag-over` của Ant cũng không khớp khi đó. Nên vùng thả do mình tính theo **chiều cao con
   trỏ** trên hàng (`dropZone` trong `unitTree.ts`: ¼ trên = trước, ½ giữa = vào trong, ¼ dưới = sau), ghi vào `data-drop` của hàng
   để tô (CSS `:has([data-drop=…])`, ngoài `@layer` vì style của Ant không nằm trong layer); `allowDrop` luôn true, chỉ chặn ở
   lúc thả khi thả vào chính nó / nhánh con (`dropRefused`); ẩn vạch của Ant (`dropIndicatorRender`). Lúc thả đọc từ sự kiện
   `drop` gốc của trình duyệt (`onDropCapture` trên khung cây), không qua `onDrop` của Ant: Ant nhắm nửa trên của một hàng vào
   hàng phía trên và bỏ qua khi đó là chính đơn vị đang kéo (review). Mép dưới của đơn vị đang mở có con = vào trong (ngay dưới
   là con đầu của nó); rê ra ngoài cây thì bỏ tô. Cây tách ra
   `features/organization/components/UnitTree.tsx` cho trang gọn.
7. **Luật + tài liệu:** `frontend.md` mục "URLs (TASK-056)", `backend.md` dòng "đường dẫn API = tài nguyên tiếng Anh số nhiều, SPA dùng
   cùng tên"; README, `docs/modules/employee.md`, `ui-design-system.md` (bảng route).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- **Giữ nhóm trong URL** (`/organization/units`, `/access/roles`): breadcrumb giữ cấp nhóm, nhưng URL dài hơn và lệch tên với API
  (`/units`, `/roles`). Chọn URL trùng tài nguyên API — một quy tắc dễ kiểm bằng test.
- **`/employees/me` cho hồ sơ của tôi** (trùng API): breadcrumb sẽ có "Nhân sự ›" dẫn tới danh sách mà người không có quyền xem
  danh sách không mở được. Chọn `/me`.
- **Đăng nhập: `invalidateQueries(…, { refetchType: 'all' })`**: cũng tải lại, nhưng không đảm bảo xong trước `navigate` nếu có lỗi
  mạng; `fetchQuery` trả về tài khoản hoặc ném lỗi rõ ràng.
- **Menu: `accordion` tự viết bằng `onOpenChange` chỉ giữ 1 nhóm**: chọn cách này cho mở rộng; Ant không tự đóng popup khi thu gọn
  với `defaultOpenKeys` nên phải điều khiển `openKeys`.
- **Thư viện kéo-thả khác**: không cần — Ant Tree chạy đúng (đã thử); thiếu là phản hồi.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- Frontend: `app/router.tsx`, `app/navigation.ts`, `app/SideMenu.tsx`, `shared/ui/AppLayout.tsx`,
  `shared/ui/tailwind.css`, `features/identity` (`useAuth.ts`, `RequireAuth.tsx`, `AccountMenu.tsx`, `ActivatePage.tsx`),
  `features/employee` (link tới hồ sơ), `features/organization` (`pages/OrgTreePage.tsx`, `components/UnitTree.tsx` mới,
  `api/unitTree.ts`), `shared/paths.ts` (mới), `shared/ui/NotFoundPage.tsx`, i18n vi/en (1 khoá thông báo thả).
- Test: các test có URL cũ (`router`, `layout`, `access`, `employee`, `organization`, `LoginPage`, `RequireAuth`, `SystemStatusPage`),
  e2e `login`/`layout`/`feedback` + e2e mới kéo-thả.
- Backend: `identity/internal/service/InvitationMailer.java`, `AccountIntegrationTest.java`. API không đổi.
- Docs/luật: `.agent/rules/project/frontend.md`, `backend.md`, README, `docs/modules/employee.md`, `docs/architecture/ui-design-system.md`.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Sót một link cũ → trang 404. Phát hiện: test router + `grep` các slug tiếng Việt trong `frontend/src`, `backend/src/main` trước finish;
  e2e đi qua menu.
- Thư mời đã gửi trong môi trường dev (link `/kich-hoat`) hỏng — chấp nhận (Q2); mời lại là xong.
- Đổi `openKeys` có thể làm menu mobile (Drawer) khác đi — test layout mobile sẵn có chạy lại.
- Rollback: `kit-task rollback` / revert PR; không có migration.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
0. Test đỏ: `paths.test.ts`, đăng nhập một lần vào trang chủ, menu mở đúng nhóm / thu gọn không popup, thả không đổi → thông báo.
1. `paths.ts` + router/menu/link + test cũ đổi URL + backend thư mời → xanh → checkpoint.
2. Đăng nhập (`fetchQuery`) → checkpoint.
3. Menu `openKeys` + `collapsed` → checkpoint.
4. Cây: thông báo + tô hàng đích + Playwright kéo-thả → checkpoint.
5. Luật + tài liệu + QA → `kit-run check`, Playwright, review → finish.

## 4. Test plan
<!-- Link docs/qa/TASK-056.md (create: .agent/scripts/kit-new testplan TASK-056) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-056.md` — TC-01…TC-16.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 0 — test đỏ.
2. Slice 1 — URL.
3. Slice 2 — đăng nhập.
4. Slice 3 — menu.
5. Slice 4 — cây tổ chức.
6. Slice 5 — luật, tài liệu, verify, finish.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

**Đã đổi:**
- URL trang tiếng Anh chuẩn REST (bảng §3), khai báo một chỗ ở `frontend/src/shared/paths.ts`; URL cũ ra trang 404; link thư mời
  `/activate?token=`. Luật mới: `.agent/rules/project/frontend.md` ("URLs (TASK-056)", "Side menu"), `backend.md` §4; test
  `paths.test.ts` đỏ khi có đoạn URL tiếng Việt / không kebab / không phải tài nguyên trong `openapi.yaml`.
- Đăng nhập một lần là vào: `useLogin` tải `me` vào cache trước khi điều hướng; được nhận mà vẫn không có phiên (cookie bị bỏ)
  hoặc không tải được tài khoản → báo "Không đăng nhập được", không lặng lẽ quay lại trang đăng nhập.
- Menu: ở `/` chọn "Trang chủ", không nhóm nào mở; ở trang con chỉ nhóm của trang đó mở; thu gọn không tự mở popup.
- Cây tổ chức: vùng thả theo chiều cao con trỏ (giữa = vào trong, mép = cùng cấp), hàng đích tô nền primary chữ trắng / vạch ở
  mép, thả không đổi gì → thông báo hướng dẫn (xem lệch plan ở §3 bước 6).

PR #24 (TASK-055) đã vào `develop` trước: đã merge `develop` vào nhánh, đổi URL trong `docs/modules/identity.md`,
`organization.md` và thêm điểm dễ sai về đăng nhập vào `identity.md`.

**Kiểm chứng:**
- `npx eslint . --max-warnings=0` sạch; `npx vitest run` pass.
- `npx playwright test` pass (kéo-thả bằng chuột thật, menu thu gọn, thanh tải trang — e2e `feedback` mở nhóm "Hệ thống"
  trước vì nhóm giờ đóng sẵn).
- `mvn -B -q -Dtest=AccountIntegrationTest test` pass.
- Chưa thử tay trên container với nhánh này (container đang chạy `develop`): xem bằng mắt sau khi merge và build lại.
  Lúc chẩn đoán đã thử trên container: log nginx khi đăng nhập, menu mở hết, kéo-thả (dữ liệu dev đã trả lại như cũ).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/employee.md`, `docs/modules/identity.md`, `docs/modules/organization.md` (URL trang mới; điểm dễ sai đăng nhập) |
| Data model (migrations → data-model doc) | n/a — không có migration |
| API contract | n/a — API không đổi; chỉ URL trang của SPA và link trong thư mời |
| Security / personal data | n/a — quyền và dữ liệu không đổi |
| Glossary (`docs/GLOSSARY.md`) | n/a — không có thuật ngữ mới |
| Architecture / module boundaries | `docs/architecture/ui-design-system.md` (bảng URL, hành vi menu, UnitTree) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — sửa lỗi giao diện, không đổi yêu cầu |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` (2 dòng: đăng nhập cache `me`, kéo-thả Ant Tree) |
| ADR | n/a — luật URL ghi ở `.agent/rules/project/`, không phải lựa chọn công nghệ |

## Risks / rollback notes

## Progress log
- 2026-12-11 14:39 — finished, PR to develop
- 2026-12-11 14:37 — checkpoint cp-4: Record code review and verify
- 2026-12-11 14:36 — Review: BLOCKER 0 · MAJOR 1 fixed (Ant onDrop ignored upper half of the row below the dragged unit → native drop) · MINOR 7 fixed/noted (stale highlight, open-parent bottom edge, login without session, edit word, QA wording, sibling e2e, PR #24 URLs → §7) · NIT 2 (1 fixed) — by code-reviewer [code dbb3dc81b56c]
- 2026-12-11 14:35 — checkpoint cp-3: Native drop on the tree, login fails loudly without a session, review fixes
- 2026-12-11 14:24 — checkpoint cp-2: English REST URLs, one-step login, menu opens current group, pointer-based tree drop
- 2026-12-11 14:00 — Plan approved by Tùng Nguyễn
- 2026-12-11 13:56 — checkpoint cp-1: plan TASK-056: English REST URLs, one-step login, menu groups, drop feedback
- 2026-12-11 13:54 — started in worktree ../HRM-TASK-056 on bugfix/TASK-056-url-tieng-anh-chuan-rest-sua-dang-nhap-l (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
