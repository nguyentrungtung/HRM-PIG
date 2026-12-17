---
task: TASK-089
title: Tối ưu hiệu năng Frontend: QueryClient defaults, lazy chunking và gộp shared query hooks
change: 
updated: 2026-12-17
---
# Test cases — TASK-089 Tối ưu hiệu năng Frontend: QueryClient defaults, lazy chunking và gộp shared query hooks

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — QueryClient defaults (`staleTime`, `gcTime`, `refetchOnWindowFocus`) | positive | unit | `createAppQueryClient()` | Đọc `getDefaultOptions().queries` | `staleTime === 30_000`, `gcTime === 300_000`, `refetchOnWindowFocus === false` | `frontend/src/shared/api/__tests__/query-defaults.test.ts::configures default staleTime, gcTime and disables window focus refetch` | pass |
| TC-02 | AC1 — Không retry lỗi `ApiError` 4xx (400/401/403/404/409/422) | negative / security | unit | `new ApiError(401/403/404/422)` | Gọi `shouldRetryQuery(0, err)` | Trả về `false` với mọi 4xx | `frontend/src/shared/api/__tests__/query-defaults.test.ts::never retries 4xx ApiError responses` | pass |
| TC-03 | AC1 — Retry tối đa 1 lần cho lỗi mạng / 5xx | resilience | unit | `new ApiError(503)` hoặc `new TypeError('Failed to fetch')` | Gọi `shouldRetryQuery(0, err)` và `shouldRetryQuery(1, err)` | Lần 0 trả `true`, lần 1 trở đi trả `false` | `frontend/src/shared/api/__tests__/query-defaults.test.ts::retries transient 5xx and network errors at most once` | pass |
| TC-04 | AC2 — i18n khởi động đồng bộ với `'vi'` và nạp động `'en'` khi đổi ngôn ngữ | positive / boundary | unit | Khởi tạo mặc định `'vi'` | Kiểm tra `hasResourceBundle('en', 'translation')` ban đầu `false`; gọi `setLanguage('en')`, kiểm tra bản dịch tiếng Anh + `dayjs.locale()`; chuyển lại `'vi'` | `'vi'` có sẵn đồng bộ; `'en'` chỉ nạp sau khi gọi `setLanguage('en')`, trả chuỗi tiếng Anh đúng; ngôn ngữ lạ fallback `'vi'` | `frontend/src/shared/i18n/__tests__/i18n.test.ts::loads English translations lazily on language switch and keeps Vietnamese synchronous` | pass |
| TC-05 | AC3 — Shell entrypoints chỉ xuất thành phần nhẹ và không kéo trang lazy; `depcruise` + `vite build` sạch | architecture / boundary | unit | `features/notification/shell.ts`, `features/identity/shell.ts`, `.dependency-cruiser.cjs` | Kiểm tra tập export của 2 file `shell.ts` và chạy `depcruise` + `vite build` | `notification/shell` chỉ xuất `NotificationBell`, `identity/shell` không xuất `SecurityPage`; `depcruise` pass 0 lỗi, `vite build` không còn `[INEFFECTIVE_DYNAMIC_IMPORT]` và entry `index-*.js` giảm kích thước | `frontend/src/app/__tests__/performance.test.tsx::shell entrypoints expose only lightweight shell symbols without lazy pages` | pass |
| TC-06 | AC4 — `useCompanyUnitsForAcl` / `useCompanyRolesForAcl` dùng chung cache với `useUnits` / `useRoles`, cùng `REFERENCE_STALE_TIME` và fetcher `employees` | positive / concurrency | integration | Seed sẵn cache `organizationKeys.units(cid)` & `accessKeys.roles(cid)` hoặc mở đồng thời | Render hook `useUnits` + `useCompanyUnitsForAcl` và `useRoles` + `useCompanyRolesForAcl`, kiểm tra nhánh `children` lồng sẵn và `EmployeeSelect` không cache `[]` khi `/employees` lỗi 503 | Chỉ phát 1 request `GET /companies/{id}/units` và 1 request `GET /companies/{id}/roles` cho cùng `companyId`; làm phẳng đúng cả cây `parentId` lẫn `children`; `EmployeeSelect` retry và phục hồi khi lỗi tạm thời | `frontend/src/features/document/__tests__/shared-queries.test.tsx::shares units and roles cache between organization, access and document library` | pass |
| TC-07 | AC5 — `useWorkingCompany()` giữ nguyên tham chiếu `companies`, `setCompanyId` và object kết quả khi re-render | state / performance | unit | Provider có `me` và `companies` ổn định | Re-render hook 2 lần không đổi dữ liệu | `first.companies === second.companies`, `first.setCompanyId === second.setCompanyId`, `first === second` | `frontend/src/app/__tests__/performance.test.tsx::useWorkingCompany preserves referential stability across re-renders` | pass |
| TC-08 | AC6 — `HomePage` prefetch chunk `reporting` sớm cho người có quyền `REPORTS:VIEW` và không prefetch cho nhân viên thường | positive / security | unit | Tài khoản có `REPORTS:VIEW` (trong khi `/companies` chưa trả) vs tài khoản không có quyền | Render `HomePage` với 2 loại tài khoản | Tài khoản HR kích hoạt prefetch ngay khi có `me`; nhân viên thường không gọi prefetch và hiện lối tắt cá nhân | `frontend/src/app/__tests__/performance.test.tsx::HomePage prefetches reporting chunk only when caller has REPORTS:VIEW` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** `failureCount = 0, 1, 2`; HTTP status `399, 400, 499, 500`; `companyId = undefined`; danh sách unit rỗng / phẳng có `parentId` / lồng sẵn `children`.
- [x] **Validation (Negative):** Ngôn ngữ không hợp lệ (`'fr'`) fallback an toàn về `'vi'`.
- [x] **Security & Authorization:** Lỗi `401`/`403` không bị retry lặp lại; nhân viên thường không có `REPORTS:VIEW` không kích hoạt tải chunk `reporting`.
- [x] **State & Business Rules:** Chuyển công ty vẫn cập nhật `companyId` đúng; đổi đơn vị/vai trò vẫn invalidate đúng `organizationKeys.units` / `accessKeys.roles` và phản ánh ngay ở `FolderPermissionsModal`.
- [x] **Concurrency & Idempotency:** Gọi song song `useUnits` + `useCompanyUnitsForAcl` hoặc `useRoles` + `useCompanyRolesForAcl` gộp thành 1 HTTP request duy nhất; gọi `setLanguage('en')` nhiều lần không lỗi.
- [x] **External Failures:** Lỗi mạng / 5xx được retry 1 lần; lỗi `EmployeeSelect` không làm crash form.

## Run
```bash
cd frontend && npx vitest run src/shared/api/__tests__/query-defaults.test.ts src/shared/i18n/__tests__/i18n.test.ts src/app/__tests__/performance.test.tsx src/features/document/__tests__/shared-queries.test.tsx
cd frontend && npx depcruise src --config .dependency-cruiser.cjs && npm run build
.agent/scripts/kit-run testcov
```
