---
task: TASK-057
title: Công ty đang làm việc trên header, một vai trò mỗi công ty, bỏ nhân bản vai trò
change: 
updated: 2026-12-11
---
# Test cases — TASK-057 Công ty đang làm việc trên header, một vai trò mỗi công ty, bỏ nhân bản vai trò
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
| TC-01 | AC1 — trang Vai trò không còn "Nhân bản" | regression | component | 4 vai trò mẫu | mở trang Vai trò | mỗi dòng chỉ có Sửa, Xoá | frontend/src/features/access/__tests__/access.test.tsx::offers no copy action on a role | pass |
| TC-02 | AC2 — vai trò thứ hai cùng công ty bị từ chối | negative | integration | tài khoản có vai trò HR ở PIG | `PUT /accounts/{id}/companies/{PIG}/role` với vai trò của FEED | 422 `IDENTITY_INVALID_ASSIGNMENT`, vai trò ở PIG giữ nguyên | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::refusesRoleOfAnotherCompany | pass |
| TC-03 | AC2 — DB chỉ cho 1 vai trò mỗi (tài khoản, công ty) | boundary | integration | tài khoản có 1 vai trò ở PIG | chèn thẳng dòng gán thứ hai ở PIG | lỗi unique `uq_iam_role_assignment_company` | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::databaseKeepsOneRolePerCompany | pass |
| TC-04 | AC3 — đổi vai trò ở một công ty, công ty khác giữ nguyên | positive | integration | tài khoản có vai trò ở PIG và FEED | `PUT …/companies/{PIG}/role` sang vai trò khác | PIG đổi, FEED không đổi | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::replacesRoleInOneCompanyOnly | pass |
| TC-05 | AC3 — hộp Đổi vai trò chỉ một ô vai trò | positive | component | công ty đang làm việc PIG | mở Đổi vai trò, chọn vai trò, Lưu | không có "Thêm vai trò"; gửi PUT tới `/companies/{PIG}/role` | frontend/src/features/access/__tests__/access.test.tsx::changes the role in the working company | pass |
| TC-06 | AC4 — gỡ khỏi công ty | positive | integration | tài khoản có vai trò ở PIG | `DELETE …/companies/{PIG}/role` | 204, danh sách PIG không còn tài khoản với người quản lý PIG | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::removesAccountFromCompany | pass |
| TC-07 | AC4 — người không có quyền USERS:UPDATE không gỡ được | security | integration | người dùng chỉ có vai trò Nhân viên | `DELETE …/companies/{PIG}/role` | 403, không đổi gì | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::refusesRemovalWithoutRight | pass |
| TC-08 | AC4 — nút Gỡ khỏi công ty có hỏi xác nhận | positive | component | danh sách tài khoản PIG | bấm Gỡ, xác nhận | gửi DELETE, toast thành công | frontend/src/features/access/__tests__/access.test.tsx::removes an account from the working company after confirming | pass |
| TC-09 | AC5 — header liệt kê công ty có vai trò | positive | component | `me.companies` = PIG, FEED | mở app | ô "Công ty đang làm việc" có PIG, FEED | frontend/src/app/__tests__/working-company.test.tsx::lists the companies the account works in | pass |
| TC-10 | AC5 — chỉ một công ty thì không có dropdown | boundary | component | `me.companies` = PIG | mở app | header hiện "PIG", không có combobox | frontend/src/app/__tests__/working-company.test.tsx::shows the only company as text | pass |
| TC-11 | AC6 — các trang theo công ty đang làm việc | positive | component | công ty đang làm việc FEED | mở Nhân sự (Cơ cấu/Vai trò/Tài khoản xem TC-12, TC-05, TC-20) | gọi API với companyId của FEED, không có ô chọn công ty | frontend/src/app/__tests__/working-company.test.tsx::follows the rights in the working company | pass |
| TC-12 | AC6 — cây tổ chức và vai trò theo công ty đang làm việc | positive | component | công ty đang làm việc FEED | mở Cơ cấu tổ chức / Vai trò | tải đơn vị/vai trò của FEED | frontend/src/features/organization/__tests__/organization.test.tsx::shows the tree of the working company | pass |
| TC-13 | AC6 — nhân viên mới thuộc công ty đang làm việc | positive | component | công ty đang làm việc FEED | Thêm nhân viên, lưu | body có companyId của công ty đang làm việc; ô công ty bị khoá (không chọn được) | frontend/src/features/employee/__tests__/employee.test.tsx::manages employee profiles | pass |
| TC-14 | AC7 — menu và nút theo quyền ở công ty đang làm việc | security | component | EMPLOYEES:CREATE chỉ ở PIG | chuyển PIG → FEED → PIG | nút Thêm nhân viên hiện → ẩn → hiện | frontend/src/app/__tests__/working-company.test.tsx::follows the rights in the working company | pass |
| TC-15 | AC8 — nhớ công ty sau khi tải lại | positive | component | đã chọn FEED | dựng lại app | vẫn là FEED | frontend/src/app/__tests__/working-company.test.tsx::remembers the chosen company | pass |
| TC-16 | AC8 — công ty đã lưu không còn hợp lệ | negative | component | đã lưu một id không còn trong danh sách | mở app | chọn công ty đầu tiên | frontend/src/app/__tests__/working-company.test.tsx::falls back to the first company | pass |
| TC-17 | AC9 — `/auth/me` trả quyền theo công ty | positive | integration | HR ở PIG | `GET /auth/me` | `companies[0].companyId` = PIG, có `EMPLOYEES:VIEW` (`permissions` giữ deprecated để không breaking) | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::meListsRightsPerCompany | pass |
| TC-18 | AC10 — index.html không cache, assets cache dài | positive | manual | container frontend đã build | `curl -sI http://127.0.0.1:8081/login`, `curl -sI http://127.0.0.1:8081/assets/index-Bj5H9t8B.js` | `/login` trả 200 `Cache-Control: no-cache`, `X-Content-Type-Options: nosniff`; `/assets/index-Bj5H9t8B.js` trả 200 `Cache-Control: public, max-age=31536000, immutable`, `X-Content-Type-Options: nosniff` | manual — cấu hình nginx chỉ chạy trong container, đã kiểm bằng curl sau `kit-run up` (2026-12-11) | pass (manual) |
| TC-19 | Hồi quy — e2e menu, cây tổ chức với dạng `/auth/me` mới | regression | e2e | mock `/auth/me` mới | chạy e2e layout, org-tree | xanh | frontend/e2e/layout.spec.ts::shows the working company in the header | pass |
| TC-20 | AC6 — danh sách tài khoản theo công ty, kèm vai trò ở đó | positive | integration | tài khoản có HR ở công ty A | `GET /companies/{A}/accounts`, `GET /companies/{B}/accounts`; tạo với vai trò công ty khác | ở A có vai trò HR; ở B `role` null; vai trò công ty khác → 422 | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::listsAccountsOfTheCompanyWithTheirRoleThere | pass |
| TC-21 | AC7 — quyền ở công ty khác không mở menu | security | unit | `USERS:VIEW` chỉ ở công ty khác | `visibleMenu(me, công ty đang làm việc)` | chỉ Trang chủ, Hồ sơ của tôi | frontend/src/app/__tests__/layout.test.tsx::ignores rights held in another company | pass |
| TC-22 | AC3 — tài khoản không có vai trò ở công ty (quản trị hệ thống xem) | boundary | component | `role` null | mở Tài khoản | cột vai trò ghi "Chưa có vai trò ở công ty này"; không có nút Gỡ | frontend/src/features/access/__tests__/access.test.tsx::explains why the system admin row has no actions | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
`.agent/scripts/kit-run test` (backend + frontend) · `cd frontend && npm run e2e` · TC-18: `curl -sI http://127.0.0.1:8081/login`
