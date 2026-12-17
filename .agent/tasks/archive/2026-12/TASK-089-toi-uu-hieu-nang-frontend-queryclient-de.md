---
id: TASK-089
title: Tối ưu hiệu năng Frontend: QueryClient defaults, lazy chunking và gộp shared query hooks
status: done
type: perf
priority: P1
tags: [frontend, perf, caching, bundling]
size: M
template: 4
goal_ref: G1
change: 
depends_on: []
assignee:
branch: perf/TASK-089-toi-uu-hieu-nang-frontend-queryclient-de
worktree: ../HRM-TASK-089
issue:
created: 2026-12-17
plan_approved: Tùng Nguyễn 2026-12-17 11:50
started: 2026-12-17
done: 2026-12-17
---
# TASK-089 — Tối ưu hiệu năng Frontend: QueryClient defaults, lazy chunking và gộp shared query hooks

## 1. Understand
Source: Yêu cầu tối ưu hiệu năng Frontend từ phân tích kiến trúc & hiệu năng (Tùng Nguyễn, 2026-12-17).

Đo đạc thực tế trên nhánh `develop` (baseline `cd frontend && npm run build` trước khi sửa):
- `dist/assets/index-CZDRoFNi.js`: **1,594.27 kB** (gzip **504.01 kB**) — gom toàn bộ React, Ant Design, i18next, cả hai tệp ngôn ngữ `vi.ts` (120.88 kB) và `en.ts` (103.03 kB), cộng các trang bị phá lazy-load vào một entry chunk duy nhất.
- Hai cảnh báo `[INEFFECTIVE_DYNAMIC_IMPORT]` từ Vite 8.4.2 / Rolldown 1.4.0:
  1. `src/features/identity/pages/SecurityPage.tsx` bị import tĩnh qua barrel `src/features/identity/index.ts`.
  2. `src/features/notification/index.ts` bị import tĩnh tại `src/app/router.tsx:4` (`NotificationBell`), kéo cả `NotificationsPage`, `AnnouncementsPage`, `AnnouncementDetailPage` vào entry chunk.
- `frontend/src/app/providers.tsx:25` khởi tạo `new QueryClient()` không cấu hình `defaultOptions` → 95/98 query chạy với `staleTime: 0`, `refetchOnWindowFocus: true`, `retry: 3` (kể cả lỗi 4xx).
- `GET /companies/{companyId}/units` và `GET /companies/{companyId}/roles` bị trùng lặp trong `document/api/useLibrary.ts` với `queryKey` tách biệt (`libraryKeys.units`, `libraryKeys.roles`), không dùng chung cache hay invalidation với `organization` / `access`. `GET /employees` bị lặp logic gọi API giữa `EmployeeSelect.tsx` và `useEmployees.ts`.
- `useWorkingCompany()` (`frontend/src/features/workspace/api/workingCompany.ts`) tạo mảng `companies`, hàm `setCompanyId` và object kết quả mới ở mỗi lần render.
- `HomePage.tsx` chờ xong `useMe()` và `useWorkingCompany()` mới bắt đầu tải chunk `../features/reporting` (waterfall nối tiếp).

Mục tiêu: giảm kích thước entry chunk ban đầu, xoá sạch `[INEFFECTIVE_DYNAMIC_IMPORT]`, tách vendor & lazy-load `en.ts`, đặt cấu hình `QueryClient` hợp lý, gộp shared query hooks và tránh render thừa mà không thay đổi hành vi nghiệp vụ hay API backend.

## 2. Clarifications
- [x] Actor & permission — Áp dụng cho mọi người dùng SPA; không đổi quyền hay guard. `HomePage` chỉ prefetch chunk `reporting` khi `me.data` có quyền `REPORTS:VIEW` hoặc `systemAdmin` (người dùng thường không tải 0 KB chunk dashboard).
- [x] Data & validation — Không đổi schema API hay validation form; `useUnits` / `useRoles` giữ nguyên kiểu trả về `Unit[]` / `Role[]` trong TanStack Query cache, `useLibrary.ts` chỉ chuyển đổi view option ở tầng đọc (`useMemo`).
- [x] Edge cases — Không tải `en.ts` khi dùng tiếng Việt mặc định; khi gọi `changeLanguage('en')` / `setLanguage('en')` tải động một lần và chuyển `dayjs.locale`; ngôn ngữ không hỗ trợ fallback an toàn về `vi`; `useCompanyUnitsForAcl` hỗ trợ cả danh sách phẳng `Unit[]` (dùng `buildTree`) lẫn dạng có sẵn `children` (tương thích mock test cũ).
- [x] Errors — `QueryClient` không retry các `ApiError` mã `400..499` (tránh lặp vô ích 400/401/403/404/409/422), chỉ retry tối đa 1 lần với lỗi mạng/5xx; giữ nguyên cơ chế `onUnauthorized` 401 → `/login`.
- [x] Numbers — `DEFAULT_STALE_TIME = 30_000` ms (30s), `DEFAULT_GC_TIME = 300_000` ms (5 phút), `REFERENCE_STALE_TIME = 300_000` ms (5 phút cho `useCompanies`, `useUnits`, `useRoles`, `EmployeeSelect`), `retry` tối đa 1 lần cho lỗi tạm thời.
- [x] State — `useWorkingCompany()` giữ ổn định tham chiếu `companies`, `setCompanyId` và object trả về khi dữ liệu không đổi.
- [x] Integrations — Không đổi backend, `openapi.yaml`, `schema.d.ts`, `package.json`. Tôn trọng ranh giới sở hữu song song: không chạm `features/calendar/**`, `features/notification/{api,components,index.ts}`, `features/reporting/**`, `features/employee/pages/**`, `app/navigation.ts`.
- [x] Scope — Chỉ tối ưu frontend runtime/bundle/query cache trong phạm vi file được giao. Không nâng cấp dependency, không thay đổi giao diện người dùng.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Phạm vi tối ưu frontend (`QueryClient` defaults, Vite 8 chunking, lazy `en.ts`, `shell.ts`, gộp `useUnits`/`useRoles`/`employees`, memoize `useWorkingCompany`, prefetch `HomePage`) đã được duyệt chưa? | CONFIRMED: Đã duyệt toàn bộ phạm vi TASK-089 trong kế hoạch tổng thể Wave 1. | Tùng Nguyễn, 2026-12-17 |

## Acceptance criteria
- [x] AC1 — Given `createAppQueryClient()` (dùng bởi `AppProviders`), When một query gặp `ApiError` mã `400..499` hoặc lỗi mạng/5xx, Then `staleTime` mặc định là `30_000`, `refetchOnWindowFocus` là `false`, lỗi `4xx` không retry (`false`), còn lỗi mạng/5xx retry đúng 1 lần (`failureCount < 1`).
- [x] AC2 — Given ứng dụng khởi động với ngôn ngữ mặc định `'vi'`, When kiểm tra i18n và build production, Then `'vi'` sẵn sàng đồng bộ ngay không cần tải `'en'`, và When gọi `setLanguage('en')` / `i18n.changeLanguage('en')`, Then bản dịch `'en'` được nạp động qua dynamic `import('./en')`, `i18n.t(...)` trả chuỗi tiếng Anh và `dayjs.locale()` đổi sang `'en'` (còn build phát sinh chunk riêng cho `en.ts`).
- [x] AC3 — Given các entrypoint nhẹ `features/notification/shell.ts` và `features/identity/shell.ts` cùng cấu hình `.dependency-cruiser.cjs` và `vite.config.ts`, When chạy `depcruise` và `npm run build`, Then `depcruise` pass 0 lỗi, build không còn cảnh báo `[INEFFECTIVE_DYNAMIC_IMPORT]`, `SecurityPage` và các trang `notification` nằm ở chunk lazy riêng, vendor (`vendor-react`, `vendor-i18n`, `vendor-antd-rc`, `vendor-antd` initial, `vendor-tiptap` lazy) tách rõ và entry chunk `index-*.js` giảm mạnh so với baseline `1,594.27 kB`.
- [x] AC4 — Given người dùng mở `FolderPermissionsModal` (hoặc gọi `useCompanyUnitsForAcl` / `useCompanyRolesForAcl`) sau khi `useUnits` / `useRoles` đã nạp cùng `companyId`, When đọc danh sách đơn vị/vai trò, Then dùng chung cache `organizationKeys.units` / `accessKeys.roles` (không gọi lại `GET /companies/{id}/units` hay `/roles` trong thời hạn `staleTime` 5 phút), đồng thời `useCompanies`, `useUnits`, `useRoles`, `EmployeeSelect` đều áp `REFERENCE_STALE_TIME` (5 phút) và dùng chung fetcher `shared/api/employees.ts` cho `GET /employees`.
- [x] AC5 — Given component gọi `useWorkingCompany()`, When re-render mà dữ liệu `me`, `companies` và `localStorage` không đổi, Then tham chiếu `companies`, `setCompanyId` và object kết quả giữ nguyên (`===`).
- [x] AC6 — Given người dùng vào `HomePage`, When `me.data` có quyền `REPORTS:VIEW` (hoặc `systemAdmin`), Then chunk `../features/reporting` được prefetch sớm ngay khi có `me.data` (không đợi `/companies`), còn When người dùng không có quyền `REPORTS:VIEW`, Then không gọi prefetch và chỉ hiển thị lối tắt cá nhân.

## Out of scope
- Không sửa `features/calendar/**` (thuộc TASK-086), `features/reporting/**` (thuộc TASK-087), `features/notification/{api,components,index.ts}` (thuộc TASK-088).
- Không sửa backend Java, `docs/api/openapi.yaml`, `frontend/package.json`, `frontend/package-lock.json`, `app/navigation.ts`.

## 3. Solution
### Approach
1. **Query defaults & shared employee fetcher (`frontend/src/shared/api/`):**
   - Tạo `queryDefaults.ts` chứa `DEFAULT_STALE_TIME = 30_000`, `DEFAULT_GC_TIME = 300_000`, `REFERENCE_STALE_TIME = 300_000`, `shouldRetryQuery(failureCount, error)`, và `createAppQueryClient()`. Cập nhật `frontend/src/app/providers.tsx` dùng `createAppQueryClient()`.
   - Tạo `employees.ts` chứa `employeeBaseKey = ['employee'] as const` và `fetchEmployeesPage(query)` dùng chung bởi `shared/ui/EmployeeSelect.tsx` và `features/employee/api/useEmployees.ts` (tuân thủ `shared-not-to-features` trong `.dependency-cruiser.cjs`). Áp `staleTime: REFERENCE_STALE_TIME` cho `EmployeeSelect`.
2. **Lazy i18n (`frontend/src/shared/i18n/index.ts`):**
   - Bỏ import tĩnh `en.ts`; cài một `BackendModule` nhỏ (~15 dòng, không thêm thư viện) với `partialBundledLanguages: true` chỉ nạp `./en` qua `import('./en')` khi chuyển sang `'en'`, đồng bộ `dayjs.locale` qua sự kiện `languageChanged`, xuất `setLanguage(lng)`.
3. **Shell entrypoints & Vite 8 / Rolldown chunking:**
   - Tạo `features/notification/shell.ts` (chỉ xuất `NotificationBell`) và `features/identity/shell.ts` (xuất `can`, `useMe`, `type CurrentAccount`, `AccountMenu`, `ActivatePage`, `LoginPage`, `RequireAuth` — không xuất `SecurityPage`).
   - Gỡ re-export thừa `SecurityPage` khỏi `features/identity/index.ts` (chưa có nơi nào import `SecurityPage` từ `identity/index.ts`; `router.tsx:166` đã import trực tiếp trang lazy) để các file import `useMe`/`can` từ `identity` không vô tình kéo `SecurityPage` vào entry chunk mà không phải chạm `app/navigation.ts`.
   - Cập nhật `router.tsx`, `HomePage.tsx`, `workingCompany.ts` dùng `/shell`; cập nhật `.dependency-cruiser.cjs` cho phép `src/features/<name>/shell.ts` bên cạnh `index.ts`.
   - Cấu hình `build.rolldownOptions.output.codeSplitting.groups` trong `vite.config.ts` với `tags: ['$initial']` cho `vendor-react`, `vendor-i18n`, `vendor-antd` (để các module lazy của `antd` như `date-picker`, `upload`, `timeline` tiếp tục nằm ở chunk lazy!), và các nhóm lazy `vendor-tiptap`, `vendor-echarts`.
4. **Dedupe reference queries & memoize `useWorkingCompany` & prefetch `HomePage`:**
   - Thêm `staleTime: REFERENCE_STALE_TIME` cho `useCompanies`, `useUnits`, `useRoles`; tách `unitsQueryOptions(companyId)` và `rolesQueryOptions(companyId)` (TanStack Query v5 `queryOptions`) và xuất `unitsQueryOptions` từ `features/organization/index.ts`, `rolesQueryOptions`, `useRoles`, `type Role` từ `features/access/index.ts`.
   - Sửa `document/api/useLibrary.ts` để `useCompanyRolesForAcl` và `useCompanyUnitsForAcl` dùng trực tiếp `useQuery({ ...rolesQueryOptions(companyId), enabled, select })` và `useQuery({ ...unitsQueryOptions(companyId), enabled, select })` (chuyển cả `Unit[]` phẳng qua `buildTree` lẫn cây lồng sẵn `children` về `UnitOption[]`, giữ nguyên cache `Unit[]` / `Role[]`).
   - Memoize `companies`, `setCompanyId` và object kết quả trong `features/workspace/api/workingCompany.ts`.
   - Trong `HomePage.tsx`, thêm `useEffect` gọi `prefetchHrDashboard()` khi `me.data` có quyền `REPORTS:VIEW` hoặc `systemAdmin`.

### Alternatives considered
- Dùng `rollupOptions.output.manualChunks` (cũ) thay cho `rolldownOptions.output.codeSplitting`: bị loại vì Vite 8.4.2 dùng Rolldown 1.4.0 đã deprecate `manualChunks` và không có `tags: ['$initial']` — dùng `manualChunks` gom `antd` sẽ vô tình kéo cả `date-picker`/`upload`/`timeline` vào bundle đầu trang.
- Chuyển `NotificationBell` sang `shared/ui/`: bị loại vì vi phạm `shared-not-to-features` và tạo xung đột trực tiếp với TASK-088 (`useNotificationStream` trong `features/notification/`). Dùng `shell.ts` giữ nguyên sở hữu module và 0 xung đột.
- Bọc toàn bộ `useQuery` trong một wrapper custom: bị loại vì dư thừa và tăng indirection; cấu hình `QueryClient` + hằng `REFERENCE_STALE_TIME` gọn và chuẩn TanStack Query v5.

### Touches
- `frontend/vite.config.ts`, `frontend/.dependency-cruiser.cjs`
- `frontend/src/shared/api/queryDefaults.ts` (mới), `frontend/src/shared/api/employees.ts` (mới), `frontend/src/shared/ui/EmployeeSelect.tsx`
- `frontend/src/shared/i18n/index.ts`
- `frontend/src/app/{providers.tsx,router.tsx,HomePage.tsx}`
- `frontend/src/features/notification/shell.ts` (mới), `frontend/src/features/identity/{shell.ts,index.ts}`
- `frontend/src/features/workspace/api/{companies.ts,workingCompany.ts}`
- `frontend/src/features/organization/api/useOrganization.ts`
- `frontend/src/features/access/{index.ts,api/useAccess.ts}`
- `frontend/src/features/document/api/useLibrary.ts`
- `frontend/src/features/employee/api/useEmployees.ts`
- Tests mới & cập nhật trong `frontend/src/app/__tests__/`, `frontend/src/shared/api/__tests__/`, `frontend/src/shared/i18n/__tests__/`, `frontend/src/features/document/__tests__/`
- Docs: `docs/modules/shared.md`, `docs/qa/TASK-089.md`, `.agent/tasks/TASK-089-*.md`

### Risks
- Rủi ro 1: `vendor-antd` có thể gom nhầm module lazy (`date-picker`, `timeline`, `upload`) làm tăng JS nạp ban đầu → giảm thiểu bằng `tags: ['$initial']` và kiểm tra trực tiếp `dist/index.html` + `ls -lhS dist/assets/` sau khi build.
- Rủi ro 2: Test hiện tại giả định `QueryClient` hoặc `i18n` khởi tạo đồng bộ → giảm thiểu bằng giữ `'vi'` đồng bộ trong `resources`, chạy toàn bộ bộ test Vitest + c8 coverage 70%.
- Rủi ro 3: `useCompanyUnitsForAcl` nhận mock có sẵn `children: []` trong `library.test.tsx` trong khi API thật trả `Unit[]` phẳng → xử lý cả hai dạng trong helper chuyển đổi và viết test cho cả hai.
- Rollback: toàn bộ nằm trên nhánh riêng `perf/TASK-089-...`, có thể rollback theo từng checkpoint bằng `kit-task rollback`.

### Slices
1. **Slice 1 (TDD + QueryClient, lazy i18n, memoized `useWorkingCompany`, HomePage prefetch):** viết test đỏ cho `queryDefaults`, lazy `i18n`, `useWorkingCompany` referential stability và `HomePage` prefetch → triển khai `queryDefaults.ts`, `providers.tsx`, `i18n/index.ts`, `workingCompany.ts`, `HomePage.tsx` → `format_check`, `lint`, `typecheck`, `test` xanh → checkpoint.
2. **Slice 2 (Shell entrypoints, `depcruise`, shared hooks dedupe & Vite 8 chunking):** viết test đỏ cho shared cache `useUnits`/`useRoles`/`EmployeeSelect` & shell exports → tạo `shell.ts`, cập nhật `router.tsx`, `.dependency-cruiser.cjs`, `vite.config.ts`, `companies.ts`, `useOrganization.ts`, `useAccess.ts`, `access/index.ts`, `useLibrary.ts`, `shared/api/employees.ts`, `EmployeeSelect.tsx`, `useEmployees.ts` → xác minh `npm run build` & `depcruise` & full `testcov` → checkpoint.
3. **Slice 3 (Docs, QA & review):** cập nhật `docs/modules/shared.md`, `docs/qa/TASK-089.md`, §7 Result kèm bảng đo bundle trước/sau, chạy review độc lập (`@verifier`) và hoàn tất `kit-task verify` → `kit-task finish`.

## 4. Test plan
Xem chi tiết ca kiểm thử (TC-01…TC-08) trong [docs/qa/TASK-089.md](../../docs/qa/TASK-089.md).

## 5. Implementation steps
1. Viết test đỏ và triển khai Slice 1 (`queryDefaults`, `providers`, `i18n`, `workingCompany`, `HomePage`).
2. Viết test đỏ và triển khai Slice 2 (`shell.ts`, `router`, `.dependency-cruiser.cjs`, `vite.config.ts`, gộp `useUnits`/`useRoles`/`employees`).
3. Cập nhật tài liệu sống, chạy `kit-run testcov`, gửi `@verifier` review và chạy `kit-task verify` → `kit-task finish`.

## 7. Result
Đã hoàn tất tối ưu hiệu năng frontend (sau khi đồng bộ `origin/develop` có `TASK-075` PR #74):
- **QueryClient & Reference Caching:** Tạo `frontend/src/shared/api/queryDefaults.ts` (`staleTime = 30s`, `gcTime = 5m`, `refetchOnWindowFocus = false`, bỏ retry 4xx, retry 1 lần với lỗi mạng/5xx) nối vào `AppProviders`; áp `REFERENCE_STALE_TIME = 5m` cho `useCompanies`, `useUnits`, `useRoles`, `EmployeeSelect`.
- **Lazy i18n (`en.ts`):** `frontend/src/shared/i18n/index.ts` dùng `BackendModule` (`partialBundledLanguages: true`) nạp động `en.ts` qua `import('./en')` khi đổi ngôn ngữ và đồng bộ `dayjs.locale`.
- **Shell Entrypoints & Vite 8 / Rolldown Chunking:** Thêm `features/notification/shell.ts`, `features/identity/shell.ts`, gỡ export thừa `SecurityPage` ở `features/identity/index.ts`, mở rộng `.dependency-cruiser.cjs` cho `shell.ts`, cấu hình `rolldownOptions.output.codeSplitting.groups` trong `vite.config.ts` (`tags: ['$initial']` giữ các module lazy `date-picker`/`upload`/`timeline`/`vendor-tiptap`/`vendor-echarts` ngoài initial bundle).
- **Gộp Shared Queries & Tránh Render/Waterfall Thừa:** Gộp `useCompanyRolesForAcl`/`useCompanyUnitsForAcl` dùng `rolesQueryOptions`/`unitsQueryOptions` (`access`, `organization`), gộp `GET /employees` qua `shared/api/employees.ts`, memoize `useWorkingCompany()`, prefetch chunk `reporting` sớm trên `HomePage` chỉ khi người dùng có `REPORTS:VIEW`.

### Đo đạc kích thước bundle (`npm run build`, Vite 8.4.2 / Rolldown 1.4.0)
| Chỉ số | Trước (baseline `develop`) | Sau (TASK-089 + sync `TASK-075`) | Thay đổi |
|---|---|---|---|
| Entry chunk `index-*.js` | `1,594.27 kB` (gzip `504.01 kB`) | `163.41 kB` (gzip `46.68 kB`) | **-89.7% raw / -90.7% gzip** |
| Tổng JS nạp ban đầu (`index.html`) | `1,595.04 kB` (gzip `504.45 kB`) | `1,333.61 kB` (gzip `419.16 kB`) | **-261.43 kB raw (-16.4%) / -85.29 kB gzip (-16.9%)** |
| Vendor chunks ban đầu (cache dài hạn) | Không tách (gộp vào `index`) | `vendor-antd` `424.37 kB`, `vendor-react` `350.61 kB`, `vendor-antd-rc` `329.50 kB`, `vendor-i18n` `63.99 kB` | Mọi chunk < `425 kB`, **0 cảnh báo > 500 kB** |
| Lazy chunks mới tách ra khỏi entry | 0 (`en`, `SecurityPage`, `notification` gộp trong `index`) | `en` `82.84 kB`, `notification` `9.00 kB`, `SecurityPage` `5.25 kB`, `useNotify` `163.15 kB` | **0 `[INEFFECTIVE_DYNAMIC_IMPORT]`** (trước: 2) |

### Xác minh
- Frontend full check: `prettier --check .`, `eslint . --max-warnings=0`, `tsc --noEmit`, `depcruise src --config .dependency-cruiser.cjs` (0 lỗi / 394+ modules), `npm run build` (0 cảnh báo).
- Frontend tests & coverage: `npx c8 --check-coverage --lines 70 npm test` — **71/71 test files, 411/411 tests pass**.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/shared.md` — bổ sung mục quy ước `QueryClient` defaults, i18n lazy `en.ts`, shell entrypoints và Vite 8 chunking |
| Data model (migrations → data-model doc) | n/a — không thay đổi DB hay migration |
| API contract | n/a — không thay đổi `docs/api/openapi.yaml` hay `schema.d.ts` |
| Security / personal data | n/a — giữ nguyên auth/RBAC và `onUnauthorized` 401; không retry 4xx |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | `frontend/.dependency-cruiser.cjs`, `docs/modules/shared.md` — mở rộng rule `feature-public-api-only` cho phép `features/<name>/shell.ts` nhẹ |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — task tối ưu hiệu năng nội bộ (`type: perf`), không đổi yêu cầu BA |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` — ghi 1 bài học từ review MAJOR (không nuốt lỗi trong `queryFn` kèm `staleTime` dài) |
| ADR | n/a — dùng sẵn công cụ đã chọn (Vite 8 Rolldown, TanStack Query v5, i18next, dependency-cruiser), không thêm thư viện mới |

## Risks / rollback notes
- Nếu cần hoàn tác nhanh, revert merge commit của PR TASK-089 trên `develop` (không có migration DB hay thay đổi hợp đồng API).

## Progress log
- 2026-12-17 13:13 — finished, PR to develop
- 2026-12-17 12:59 — Review: BLOCKER 0 · MAJOR 1 fixed (EmployeeSelect error propagation/cache poisoning) · MINOR 2 fixed (nested units test, §3 wording) · NIT 1 — by verifier [code 4960f34fe747]
- 2026-12-17 12:14 — checkpoint cp-4: Slice 4: fix review MAJOR (EmployeeSelect error propagation), MINOR (nested unit test + §3 wording), and LESSONS.md
- 2026-12-17 12:10 — checkpoint cp-3: Slice 3: update docs/modules/shared.md, QA testplan pass, and bundle metrics
- 2026-12-17 11:58 — checkpoint cp-2: Slice 2: shell entrypoints, Vite 8 vendor chunking, depcruise, shared queryOptions
- 2026-12-17 11:55 — checkpoint cp-1: Slice 1: QueryClient defaults, lazy i18n, memoized workingCompany, HomePage prefetch
- 2026-12-17 11:50 — Plan approved by Tùng Nguyễn
- 2026-12-17 11:41 — started in worktree ../HRM-TASK-089 on perf/TASK-089-toi-uu-hieu-nang-frontend-queryclient-de (base: origin/develop)
- 2026-12-17 — created

## Handoff notes
