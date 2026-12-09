---
task: TASK-010
title: Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động)
change: 
updated: 2026-12-09
---
# Test cases — TASK-010 Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động)
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — cổng chất lượng frontend chạy thật | positive | static | có `frontend/src` | `kit-run format_check lint typecheck arch test` | Prettier, ESLint `--max-warnings=0`, `tsc --noEmit` strict, depcruise, Vitest đều pass | manual — lệnh kit-run trong `kit-task verify`/CI, không phải test đơn vị | manual — pass 2026-12-09 |
| TC-02 | AC1 — luật ranh giới feature hoạt động | negative | static | file thử `src/shared/x.ts` import `src/features/y` | chạy depcruise | báo vi phạm `shared-not-to-features` (thử tay rồi xoá file) | manual — kiểm cấu hình một lần, ghi kết quả ở §7 | manual — pass 2026-12-09 |
| TC-03 | AC2 — theme Ant lấy màu từ token | positive | unit | `tokens.color.primary` | `buildTheme(tokens)` | `token.colorPrimary` = `tokens.color.primary`; `cssVar` bật prefix `ant` | `frontend/src/shared/ui/__tests__/theme.test.ts::uses token colours` | pass |
| TC-04 | AC2 — Tailwind đọc biến CSS của Ant, không có màu viết cứng | positive | unit | nội dung `tailwind.css` | đọc file | có `--color-primary: var(--ant-color-primary)`; không có mã màu `#…` nào; có `@layer theme, base, antd, components, utilities` | `frontend/src/shared/ui/__tests__/tailwind-css.test.ts::maps colours to ant variables` | pass |
| TC-05 | AC4 — đường dẫn không tồn tại → 404 tiếng Việt | negative | component | router bộ nhớ tại `/khong-ton-tai` | render `AppRoutes` | heading "Không tìm thấy trang" + nút "Về trang chủ" | `frontend/src/app/__tests__/router.test.tsx::shows Vietnamese 404 for unknown path` | pass |
| TC-06 | AC4 — trang chủ hiển thị trong layout | positive | component | router tại `/` | render `AppRoutes` | thấy tên hệ thống ở header (`banner`) và vùng `main` | `frontend/src/app/__tests__/router.test.tsx::renders home inside layout` | pass |
| TC-07 | AC2 — Ant phát biến CSS từ token, phủ toàn trang | positive | component | `AppProviders` + nút Ant | render | thẻ gốc có class `css-var-…`; CSS có `--ant-color-primary:<tokens.color.primary>` | `frontend/src/shared/ui/__tests__/css-vars.test.tsx::emits ant css variables from tokens` | pass |
## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (Vitest) · `.agent/scripts/kit-run format_check lint typecheck arch`. Kiểm tay AC2 trên `npm run dev`: đổi `tokens.color.primary` → nút Ant và class `bg-primary` cùng đổi.
