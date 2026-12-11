---
id: TASK-051
title: Master layout frontend (sidebar, header, breadcrumb, footer) + Swagger UI
status: done
type: feature
priority: P1
tags: [frontend, layout, a11y, devx]
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-010]
assignee:
branch: feature/TASK-051-master-layout-frontend-sidebar-header-br
worktree: ../HRM-TASK-051
issue:
created: 2026-12-10
plan_approved: Tùng Nguyễn 2026-12-10 22:35
started: 2026-12-10
done: 2026-12-11
---
# TASK-051 — Master layout frontend (sidebar, header, breadcrumb, footer) + Swagger UI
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
Frontend chưa có khung trang chuẩn: chỉ có header (tên app, menu **ngang** 6 link lọc theo quyền, menu tài khoản) và nội dung qua
`<Outlet/>`. Chưa có sidebar, footer, breadcrumb, menu cho điện thoại, toast dùng chung, tooltip. Menu ngang không đủ chỗ cho 6–8 module
M1 sắp làm. API chỉ có file contract `docs/api/openapi.yaml`, chưa có trang Swagger để đọc.
Source: yêu cầu của người dùng (Tùng Nguyễn, 2026-12-10, trong phiên chat): master layout chuẩn (header, footer, sidebar, content động,
breadcrumb), Swagger, toast, tooltip. Liên quan NFR-05 (responsive, dùng được ở ≥ 360 px) và `docs/architecture/ui-design-system.md` §3.
Đã đọc (develop @ ddfab07):
- `frontend/src/shared/ui/AppLayout.tsx`: header + `<main>` Tailwind, nhận `headerExtra`, `nav` từ tầng app (shared/ không import feature).
- `frontend/src/app/MainNav.tsx`: 6 mục, lọc bằng `can(me, authority)` (`ROLE_SYSTEM_ADMIN`, `EMPLOYEES:VIEW`, `USERS:VIEW`).
  `/he-thong` (trạng thái hệ thống) có route nhưng không có trong menu.
- `frontend/src/app/router.tsx`: route lazy theo feature, `RequireAuth` bọc layout, `errorElement: <RouteError/>`, 404 trong layout.
- `features/identity/components/AccountMenu.tsx`: email + nút "Đăng xuất" (`LoginPage.test.tsx` bấm nút theo role/tên).
- Toast: `App.useApp().message.success` gọi rời ở `AccountsPage.tsx`, `EmployeePage.tsx` (3 chỗ). Tooltip: không dùng chỗ nào.
- Không có `@ant-design/icons` trong `frontend/package.json`. `vitest.setup.ts` giả `matchMedia` luôn `matches: false`.
- `ui-design-system.md` §3: mobile < 640 px menu dạng Drawer · tablet < 1024 px menu thu gọn · desktop ≥ 1024 px menu trái + nội dung.
  §6: AppLayout (menu theo quyền, chuông thông báo) `planned`.
- Swagger: backend không có springdoc; có mẫu `.agent/docker/catalog/swagger-ui.yml` (swaggerapi/swagger-ui v5.18.2 đọc `./docs/api`,
  cổng 8081 — trùng cổng frontend dev `FRONTEND_PORT:-8081` trong `compose/compose.dev.yaml`).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — mọi người đã đăng nhập thấy layout; mục menu lọc theo quyền như `MainNav` hiện tại (chỉ ẩn, backend vẫn
  kiểm); nhóm menu không còn mục nào thì ẩn cả nhóm; quản trị hệ thống thấy hết. Swagger UI chỉ chạy ở dev, bind 127.0.0.1 (SEC-16).
- [x] Data & validation — n/a: không có dữ liệu nhập; trạng thái thu gọn sidebar lưu `localStorage` khoá `layout:sider-collapsed`
  (giá trị lạ → coi như mở rộng).
- [x] Edge cases — `/me` đang tải: sidebar hiện khung chờ, không nháy menu sai; route không có nhãn breadcrumb thì bỏ qua cấp đó;
  404 vẫn trong layout (breadcrumb "Trang chủ / Không tìm thấy trang"); màn hình 360 px không cuộn ngang.
- [x] Errors — giữ `RouteError` (kể cả tải lại khi thiếu chunk) và hành vi 401 → `/dang-nhap`; toast lỗi dùng thông điệp i18n chung.
- [x] Numbers — breakpoints theo ui-design-system §3: < 640 px Drawer, 640–1023 px thu gọn mặc định, ≥ 1024 px mở rộng; sidebar
  240 px / thu gọn 64 px; toast tự tắt sau 3 s (mặc định Ant Design).
- [x] State — sidebar: mở rộng ↔ thu gọn (desktop/tablet); Drawer: đóng ↔ mở (mobile, tự đóng khi chọn mục hoặc đổi route).
- [x] Integrations — Swagger UI đọc file `docs/api/openapi.yaml` gắn read-only, không gọi backend (Q3).
- [x] Scope — xem Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Thêm thư viện icon `@ant-design/icons`? | Cần cho sidebar thu gọn (chỉ còn icon) và nút icon; cùng nhà Ant Design, import từng icon (tree-shake), deps hiện có không có gì tương đương. CONFIRMED: thêm `@ant-design/icons` bản khớp antd 6 (Tùng Nguyễn, 2026-12-10, trả lời trong chat). | Tùng Nguyễn, 2026-12-10 |
| Q2 | Swagger UI: springdoc trong backend hay container đọc contract? | CONFIRMED: container `swaggerapi/swagger-ui` chỉ trong `compose/compose.dev.yaml`, cổng `127.0.0.1:${SWAGGER_UI_PORT:-8082}`; không thêm dependency backend (Tùng Nguyễn, 2026-12-10, trả lời trong chat). | Tùng Nguyễn, 2026-12-10 |
| Q3 | Swagger "Try it out" gọi thẳng backend? | Không: khác origin (8082 → 8080) cần CORS + cookie + CSRF; tắt bằng `SUPPORTED_SUBMIT_METHODS=[]`, chỉ đọc tài liệu. | agent, 2026-12-10 |
| Q4 | Menu tài khoản | Avatar chữ cái đầu + email, `Dropdown` gồm "Hồ sơ của tôi", "Đăng xuất". | agent, 2026-12-10 |
| Q5 | Breadcrumb trang chi tiết nhân sự | Nhãn tĩnh "Hồ sơ nhân viên" (không gọi API lấy tên chỉ để làm breadcrumb). | agent, 2026-12-10 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Cho người dùng đã đăng nhập, màn hình ≥ 1024 px, Khi mở bất kỳ trang nào trong ứng dụng, Thì thấy sidebar trái (menu nhóm
  theo module, mục đang mở được tô sáng, nhóm chứa nó mở sẵn), header, breadcrumb, nội dung trang và footer.
- [x] AC2 — Cho sidebar đang mở rộng, Khi bấm nút thu gọn (tooltip "Thu gọn menu"), Thì sidebar chỉ còn icon và rê chuột vào icon hiện
  tên mục; Khi tải lại trang, Thì vẫn ở trạng thái thu gọn.
- [x] AC3 — Cho màn hình 640–1023 px, Khi mở ứng dụng lần đầu, Thì sidebar ở trạng thái thu gọn.
- [x] AC4 — Cho màn hình < 640 px, Khi bấm nút menu ở header (tooltip "Mở menu"), Thì menu mở dạng Drawer; Khi chọn một mục, Thì chuyển
  trang và Drawer đóng; trang không cuộn ngang ở 360 px.
- [x] AC5 — Cho đang ở `/nhan-su/:id`, Khi trang hiển thị, Thì breadcrumb là "Trang chủ / Nhân sự / Hồ sơ nhân viên", các cấp trên là
  link, cấp cuối là trang hiện tại (`aria-current="page"`); Khi ở đường dẫn không tồn tại, Thì breadcrumb là "Trang chủ / Không tìm thấy
  trang".
- [x] AC6 — Cho người dùng không có `EMPLOYEES:VIEW` và không phải quản trị hệ thống, Khi xem sidebar, Thì không thấy mục "Danh sách
  nhân sự" và nhóm không còn mục nào bị ẩn; Khi là quản trị hệ thống, Thì thấy mọi mục kể cả "Trạng thái hệ thống".
- [x] AC7 — Cho người dùng đã đăng nhập, Khi mở menu tài khoản ở header, Thì thấy email, "Hồ sơ của tôi" và "Đăng xuất"; Khi bấm
  "Đăng xuất", Thì về `/dang-nhap`.
- [x] AC8 — Khi xem footer, Thì thấy "© <năm hiện tại> HRM-PIG" và phiên bản ứng dụng lấy từ `frontend/package.json`.
- [x] AC9 — Cho thao tác lưu thành công ở trang Tài khoản / Hồ sơ nhân viên, Khi lưu xong, Thì toast thành công hiện qua helper dùng
  chung `useNotify` (feature không còn gọi `message.*` trực tiếp).
- [x] AC10 — Khi xem layout, Thì mọi nút chỉ có icon đều có `aria-label` và tooltip cùng nội dung.
- [x] AC11 — Cho môi trường dev chạy bằng `kit-run up`, Khi mở `http://127.0.0.1:8082`, Thì Swagger UI hiển thị `docs/api/openapi.yaml`
  và không có nút "Try it out"; Khi xem cấu hình staging/prod, Thì không có service swagger-ui.
- [x] AC12 — Cho layout đã đăng nhập ở 1280 px và 360 px, Khi quét axe (Playwright), Thì không có vi phạm WCAG 2.1 AA.

## Out of scope
Chuông thông báo (TASK-030) · chuyển giao diện sáng/tối · chọn công ty đang làm việc · breadcrumb có tên nhân viên · Swagger
"Try it out" và springdoc · trang tổng quan (dashboard) thay HomePage.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. **Điều hướng khai báo một chỗ** — `app/navigation.ts`: mảng nhóm `{ key, label, icon, items: [{ to, label, icon, authority? }] }`
   (Trang chủ · Cá nhân: Hồ sơ của tôi · Nhân sự: Danh sách nhân sự · Tổ chức: Cơ cấu tổ chức, Công ty · Phân quyền: Vai trò, Tài khoản
   · Hệ thống: Trạng thái hệ thống). Hàm thuần `visibleMenu(me)` lọc theo `can()` và bỏ nhóm rỗng (dễ test đơn vị). `SideMenu.tsx`
   (Ant `Menu` inline, `selectedKeys` theo route khớp dài nhất, `openKeys` mặc định là nhóm chứa route) thay `MainNav.tsx`.
2. **`shared/ui/AppLayout.tsx`** dựng lại bằng Ant `Layout` (`Sider` collapsible, `Header`, `Content`, `Footer`); menu và menu tài khoản
   vẫn truyền qua props từ tầng app (shared/ không import feature). Responsive bằng `Grid.useBreakpoint()`: `md` = false → mobile (ẩn
   Sider, nút ☰ ở header mở `Drawer` chứa cùng menu, đóng khi đổi route); `lg` = false → thu gọn mặc định; còn lại mở rộng. Lựa chọn
   thu gọn của người dùng lưu `localStorage` (`shared/ui/useSiderCollapsed.ts`).
3. **Breadcrumb**: route khai báo `handle: { crumb: '<i18n key>' }` trong `router.tsx`; `shared/ui/AppBreadcrumb.tsx` đọc `useMatches()`
   và dựng Ant `Breadcrumb` (cấp trên là `Link`, cấp cuối `aria-current="page"`). Cây route đổi sang lồng nhau (`nhan-su` → index, `moi`,
   `:id`; `to-chuc` → index, `cong-ty`; `phan-quyen` → `vai-tro`, `tai-khoan`) để có cấp cha; URL giữ nguyên.
4. **Header**: nút thu gọn / ☰ (icon + Tooltip + `aria-label`), breadcrumb, bên phải `AccountMenu` mới (Avatar + email, `Dropdown` với
   "Hồ sơ của tôi", "Đăng xuất"). **Footer**: "© {năm} HRM-PIG · v{version}"; version qua `define: { __APP_VERSION__ }` trong
   `vite.config.ts` đọc `package.json` (khai báo kiểu trong `src/vite-env.d.ts`).
5. **Toast**: `shared/ui/useNotify.ts` bọc `App.useApp()` → `success(key)`, `error(key)`, `info(key)` nhận khoá i18n; thay 3 chỗ
   `message.success` ở AccountsPage, EmployeePage. **Tooltip**: `shared/ui/IconButton.tsx` (Button icon + Tooltip, `label` bắt buộc
   theo kiểu, dùng làm `aria-label`) cho mọi nút chỉ có icon.
6. **Swagger UI**: thêm service `swagger-ui` vào `compose/compose.dev.yaml` (image `swaggerapi/swagger-ui:v5.18.2` như catalog,
   `SWAGGER_JSON=/api/openapi.yaml`, `SUPPORTED_SUBMIT_METHODS=[]`, mount `../docs/api:/api:ro`, cổng
   `127.0.0.1:${SWAGGER_UI_PORT:-8082}:8080`); thêm tên biến `SWAGGER_UI_PORT` vào file env mẫu; README ghi đường dẫn.
7. i18n vi/en cho nhãn nhóm menu, breadcrumb, tooltip, footer. Không đổi API, OpenAPI, DB.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- **ProLayout (`@ant-design/pro-components`)**: có sẵn sidebar/breadcrumb nhưng nặng, phong cách riêng chồng với Tailwind (ADR-0012),
  chưa chắc theo kịp antd 6 → loại.
- **Giữ menu ngang, thêm dropdown**: không theo ui-design-system §3, không mở rộng được cho 6–8 module → loại.
- **springdoc-openapi trong backend**: thêm dependency, sinh tài liệu từ code (code-first) có thể lệch contract `openapi.yaml` mà
  frontend và CI dùng; phải mở `/swagger-ui` qua Spring Security → loại, dùng container đọc contract.
- **Breadcrumb từ bảng ánh xạ path → nhãn**: trùng thông tin với router, dễ lệch khi thêm route → loại, dùng `handle.crumb`.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- Mới: `frontend/src/app/navigation.ts`, `app/SideMenu.tsx`, `shared/ui/{AppBreadcrumb,IconButton}.tsx`,
  `shared/ui/{useNotify,useSiderCollapsed}.ts`, test `app/__tests__/layout.test.tsx`, `e2e/layout.spec.ts`.
- Sửa: `shared/ui/AppLayout.tsx`, `app/router.tsx` (lồng route + `handle`), xoá `app/MainNav.tsx`,
  `features/identity/components/AccountMenu.tsx`, `features/access/pages/AccountsPage.tsx`, `features/employee/pages/EmployeePage.tsx`,
  `shared/i18n/{vi,en}.ts`, `vite.config.ts`, `src/vite-env.d.ts`, `package.json` + lockfile (`@ant-design/icons`), `vitest.setup.ts`
  (mặc định desktop), test bị ảnh hưởng (`router.test.tsx`, `LoginPage.test.tsx`).
- Hạ tầng local: `compose/compose.dev.yaml` (+ swagger-ui), file env mẫu (`SWAGGER_UI_PORT`), `README.md`.
- Docs: `docs/architecture/ui-design-system.md` §6 (AppLayout, AppBreadcrumb, IconButton, useNotify → built), `docs/qa/TASK-051.md`.
- Không đụng backend, OpenAPI, DB. Các feature sau chỉ thêm mục vào `navigation.ts` + `handle.crumb`.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- jsdom `matchMedia` luôn `false` → `useBreakpoint` coi là mobile, test cũ có thể không thấy menu: `vitest.setup.ts` mặc định giả màn
  hình 1280 px, thêm helper `setViewport(px)` phân tích `min-width`/`max-width`. Phát hiện bằng toàn bộ vitest.
- Lồng route có thể đổi thứ tự khớp (`nhan-su/moi` và `nhan-su/:id`): React Router xếp route tĩnh trước — test AC5 + test employee cũ kiểm.
- Chuyển "Đăng xuất" vào Dropdown làm hỏng test cũ: sửa test theo hành vi mới (mở menu rồi bấm), không xoá test.
- Bundle tăng do icon: import từng icon; xem kích thước build trong CI.
- Cổng 8082 trùng dịch vụ khác trên máy dev: đổi bằng `SWAGGER_UI_PORT`. Rollback: `kit-task rollback`, không có migration.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. Swagger UI dev (compose dev + file env mẫu + README) → `kit-run up` thử cổng 8082 → checkpoint.
2. `@ant-design/icons`, `navigation.ts` + `visibleMenu` + `SideMenu`, `AppLayout` (Sider/Header/Content/Footer, thu gọn, responsive,
   Drawer), helper viewport cho test → test AC1–AC4, AC6, AC8 → checkpoint.
3. Lồng route + `handle.crumb` + `AppBreadcrumb` → test AC5 + test cũ xanh → checkpoint.
4. `AccountMenu` Dropdown, `useNotify`, `IconButton`, thay `message.success` → test AC7, AC9, AC10 → checkpoint.
5. `e2e/layout.spec.ts` quét axe 1280/360 px (AC12), docs ui-design-system §6 → checkpoint.

## 4. Test plan
<!-- Link docs/qa/TASK-051.md (create: .agent/scripts/kit-new testplan TASK-051) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-051.md` — vitest + Testing Library (layout, menu theo quyền, thu gọn và lưu trạng thái, Drawer, breadcrumb, menu tài khoản,
toast, tooltip), Playwright + axe (1280 px, 360 px), kiểm tay Swagger UI.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Swagger UI: service `swagger-ui` trong `compose/compose.dev.yaml` (127.0.0.1:${SWAGGER_UI_PORT:-8082}, chỉ đọc, tắt "Try it out"),
   tên biến trong `compose/.env.dev.example`, README; `deploy/check-ports.sh` OK, staging/prod không có service này.
2. Layout (cp-1): `navigation.ts` + `visibleMenu`/`selectedLink`, `SideMenu`, `AppLayout` (Sider/Header/Content/Footer, `MenuButton`,
   Drawer cho mobile), `useViewport` (matchMedia 639/1023 px), `useSiderCollapsed`, `AppBreadcrumb`, route lồng + `handle.crumb`,
   `AccountMenu` dạng Dropdown, `IconButton`, `useNotify` thay 3 chỗ `message.success`, i18n vi/en, version qua
   `import.meta.env.VITE_APP_VERSION` (Vite `define`, package.json 0.1.0). Test cũ sửa theo hành vi mới (thu phạm vi truy vấn vào
   "Menu chính"/`main`, đăng xuất qua menu tài khoản).
3. Trợ năng (cp-2): `e2e/layout.spec.ts` — axe tìm ra 2 lỗi thật và đã sửa: màu breadcrumb mặc định của Ant (tương phản 3.33) →
   token component Breadcrumb dùng `textMuted`/`text`; nút tài khoản có `aria-label` khác chữ hiển thị → bỏ `aria-label`, email là tên
   nút (ẩn bằng `sr-only` trên màn hình nhỏ).
Lệch so với §3: dùng hook `useViewport` theo đúng breakpoint 640/1024 của ui-design-system thay vì `Grid.useBreakpoint` của Ant (Ant
dùng 576/768/992); breadcrumb đặt đầu vùng nội dung thay vì trong header (header trên 360 px không đủ chỗ); không thêm vào `vitest.setup`
helper riêng — `matchMedia` giả trả lời theo `window.innerWidth`, test đặt `innerWidth`. `@ant-design/icons` vốn đã là dependency của
antd (^6.3.4), nay khai báo trực tiếp nên không thêm mã mới vào bundle ngoài các icon dùng.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
- Hành vi: mọi trang sau đăng nhập có sidebar trái nhóm theo module (lọc theo quyền, thu gọn được và nhớ lựa chọn; tablet thu gọn sẵn;
  mobile mở bằng Drawer), header (nút menu có tooltip, tên app, menu tài khoản: Hồ sơ của tôi / Đăng xuất), breadcrumb tự động, nội dung
  trang, footer "© năm HRM-PIG · v0.1.0". Toast dùng chung `useNotify`, nút icon dùng `IconButton`. Swagger UI dev tại
  http://127.0.0.1:8082. `/phan-quyen` chuyển về `/phan-quyen/vai-tro`; "Trạng thái hệ thống" có trong menu của quản trị hệ thống.
- Kiểm chứng: vitest 54 test (14 file, trong đó `app/__tests__/layout.test.tsx` 19 test, `shared/ui/__tests__/use-notify.test.tsx`),
  Playwright 3 test (axe WCAG 2.1 AA ở 1280 px, 1280 px thu gọn, 360 px + Drawer, không cuộn ngang), `kit-run format_check lint
  typecheck` OK, `deploy/check-ports.sh` OK; ảnh chụp desktop / thu gọn / Drawer mobile đã xem.
- AC11 kiểm tay (2026-12-10): chạy image `swaggerapi/swagger-ui:v5.18.2` với đúng biến/mount của compose dev → trang "HRM-PIG API"
  0.1.0 (OAS 3.1) đọc `./openapi.yaml`, 30 thao tác, 0 nút "Try it out" (`supportedSubmitMethods: []`); `kit-compose --env staging|prod
  config` không có swagger-ui. Lưu ý: `docker pull` treo qua credential helper của Docker Desktop — kéo ẩn danh (`DOCKER_CONFIG` trống) thì được.
- Docs: `docs/architecture/ui-design-system.md` §6 (AppLayout, AppBreadcrumb, IconButton, useNotify → built),
  `.agent/rules/project/frontend.md` §1 (cách thêm trang: route + `handle.crumb` + `navigation.ts`; toast/nút icon), README (Swagger UI),
  `docs/qa/TASK-051.md`.
- Review (code-reviewer): BLOCKER 0 · MAJOR 0 · MINOR 5 → 4 sửa (breadcrumb một landmark `<nav>` duy nhất; Drawer đóng khi đổi route
  bằng cách khác như Back hoặc rời kích thước mobile; test mốc 639/640/1023/1024 px; test tooltip khi menu thu gọn), 1 là AC11 kiểm tay ·
  NIT 3 → 2 sửa (tooltip email cho nút tài khoản; `aria-expanded` cho nút menu/Drawer), 1 bỏ qua (khoá `handle.crumb` chưa kiểm kiểu theo
  `Messages` — test breadcrumb bắt lỗi gõ sai ở các route hiện có).
- CI trên PR #18 (sửa sau finish): (1) env parity — thêm `SWAGGER_UI_PORT` vào file env mẫu staging/prod như `MAILPIT_UI_PORT`;
  (2) test trang lazy (cây tổ chức, trạng thái hệ thống, vai trò, nhân sự): lần render đầu (tải chunk + khung layout) quá 1 s trên CI có
  coverage → `FIRST_LOAD` chờ 10 s riêng truy vấn đầu tiên của trang;
  (3) `AccountIntegrationTest.tokenSentTo` chập chờn có sẵn từ TASK-015: `await().until(...)` không thử lại khi `verify` ném lỗi nên hỏng
  ngay nếu email bất đồng bộ chưa gửi → thêm `.ignoreExceptions()` (chạy lại 6/6 test của lớp OK).
- Follow-up: chuông thông báo ở header khi làm TASK-030.

## Risks / rollback notes

## Progress log
- 2026-12-10 23:07 — finished, PR to develop
- 2026-12-10 23:05 — Review: re-review after cp-3: one test + QA/task docs only, no new findings; earlier: BLOCKER 0 · MAJOR 0 · MINOR 5 (4 fixed, AC11 checked by hand) · NIT 3 (2 fixed) — by code-reviewer + agent [code bd5c7dc05634]
- 2026-12-10 23:05 — checkpoint cp-5: docs(TASK-051): record the Swagger UI check
- 2026-12-10 22:58 — checkpoint cp-4: test(frontend): menu waits for the session; one test per QA row
- 2026-12-10 22:57 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 (4 fixed, 1 = AC11 manual check) · NIT 3 (2 fixed) — by code-reviewer [code 4d5feeb22f6c]
- 2026-12-10 22:56 — checkpoint cp-3: fix(frontend): review fixes for drawer, breadcrumb, tooltips
- 2026-12-10 22:51 — checkpoint cp-2: test(frontend): axe scan of layout, fix contrast; docs
- 2026-12-10 22:47 — checkpoint cp-1: feat(frontend): master layout and Swagger UI for dev
- 2026-12-10 22:47 — checkpoint cp-1: master layout: sidebar, header, breadcrumb, footer, toast, tooltip; Swagger UI dev
- 2026-12-10 22:47 — checkpoint cp-1: Swagger UI in dev compose; master layout with sidebar, header, breadcrumb, footer, account menu, useNotify, IconButton
- 2026-12-10 22:35 — plan-ok: Tùng Nguyễn duyệt trong chat (đang dùng remote trên điện thoại, không có terminal) và yêu cầu agent chạy `kit-task plan-ok TASK-051` thay.
- 2026-12-10 22:35 — Plan approved by Tùng Nguyễn
- 2026-12-10 22:28 — started in worktree ../HRM-TASK-051 on feature/TASK-051-master-layout-frontend-sidebar-header-br (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-10 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
