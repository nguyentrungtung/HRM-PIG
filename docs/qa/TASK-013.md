---
task: TASK-013
title: Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức
change: 
updated: 2026-12-09
---
# Test cases — TASK-013 Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức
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
| TC-01 | AC1 — công ty A không thấy đơn vị công ty B (lọc ứng dụng) | security | integration | 2 công ty A, B có đơn vị; ngữ cảnh chỉ A | liệt kê đơn vị qua repository | chỉ đơn vị A | backend/src/test/java/vn/hrmpig/organization/TenantIsolationIntegrationTest.java::firstCompanyContextSeesOnlyItsUnits | pass |
| TC-02 | AC2 — bỏ qua lọc ứng dụng, RLS vẫn chặn | security | integration | kết nối JDBC bằng `hrm_app`, đặt app.company_ids = A | `select * from org_unit` không điều kiện; `insert` đơn vị cho B | chỉ dòng A; insert B bị từ chối | backend/src/test/java/vn/hrmpig/organization/TenantIsolationIntegrationTest.java::rlsBlocksOtherCompanyEvenWithoutAppFilter | pass |
| TC-03 | AC2 — không có ngữ cảnh → không thấy gì | security | integration | `hrm_app`, không đặt biến | `select count(*) from org_company` | 0 | backend/src/test/java/vn/hrmpig/organization/TenantIsolationIntegrationTest.java::noTenantContextSeesNothing | pass |
| TC-04 | AC3 — tạo công ty có cài đặt mặc định | positive | integration | quản trị hệ thống | POST /companies {mã, tên, tiền tố} | 201; GET /companies có công ty; ngày nghỉ [6,7], nhắc 24h | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::createsCompanyWithDefaults | pass |
| TC-05 | AC3 — trùng mã/tiền tố công ty | negative | integration | đã có công ty mã "PIG" | POST cùng mã; cùng tiền tố | 409 ORG_COMPANY_CODE_EXISTS / ORG_COMPANY_PREFIX_EXISTS | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::rejectsDuplicateCompanyCodeAndPrefix | pass |
| TC-06 | AC4 — thêm "Kế toán" dưới "Hà Nội" | positive | integration | công ty có chi nhánh "Hà Nội" | POST /companies/{id}/units {parentId: Hà Nội} | 201; danh sách có Kế toán với parentId = Hà Nội | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::addsDepartmentUnderBranch | pass |
| TC-07 | AC5 — trùng mã "KT" trong công ty (kể cả "kt") | negative | integration | đã có "KT" | POST đơn vị mã "kt" | 409 ORG_UNIT_CODE_EXISTS "Mã đơn vị đã tồn tại"; cùng mã ở công ty khác vẫn được | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::rejectsDuplicateUnitCodeWithinCompany | pass |
| TC-08 | AC6 — xoá đơn vị còn 3 nhân viên / còn con | negative | integration | `UnitMembershipCounter` giả trả 3 | DELETE /units/{id} | 409 ORG_UNIT_HAS_EMPLOYEES (employeeCount 3); có con → ORG_UNIT_HAS_CHILDREN; trống → 204 | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::refusesToDeleteUnitWithEmployeesOrChildren | pass |
| TC-09 | AC7 — chuyển nhánh, con đi theo; cấm vào nhánh con | positive | integration | Miền Bắc, Hà Nội > Kế toán | POST /units/{HàNội}/move {Miền Bắc}; rồi move Miền Bắc → Kế toán | path Kế toán = /{id MB}/{id HN}/{id KT}/ (path ghép từ id, không phải mã); lần 2 → 422 ORG_UNIT_INVALID_PARENT | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::movesSubtreeAndRejectsCycles, ::movedSubtreeKeepsItsPathUnderTheNewParent (TASK-049) | pass |
| TC-10 | AC7 — tính path, phát hiện chu trình (BVA: gốc, chính nó, con sâu) | boundary | unit | — | UnitPaths.child / isSelfOrDescendant (dời cây con do câu UPDATE native `rebaseSubtree` trong UnitRepository, kiểm ở TC-09) | đúng | backend/src/test/java/vn/hrmpig/organization/internal/service/tree/UnitPathsTest.java::computesPathsAndDetectsDescendants | pass |
| TC-11 | AC8 — tài khoản thường gọi API tổ chức | security | integration | tài khoản không system_admin | GET /companies, POST /companies | 403 COMMON_FORBIDDEN | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::nonAdminGets403 | pass |
| TC-12 | AC4/AC5 — giao diện cây: thêm đơn vị, báo trùng mã | positive | component | MSW | chọn Hà Nội → Thêm → nhập Kế toán | cây hiện Kế toán dưới Hà Nội; trùng mã → "Mã đơn vị đã tồn tại" | frontend/src/features/organization/__tests__/organization.test.tsx::adds a unit under the selected parent and shows duplicate code error | pass |
| TC-13 | AC6 — giao diện xoá bị từ chối | negative | component | MSW 409 employeeCount 3 | Xoá → Xác nhận | thông báo "còn 3 nhân viên" | frontend/src/features/organization/__tests__/organization.test.tsx::shows employee count when delete is refused | pass |
| TC-14 | AC3 — giao diện tạo công ty | positive | component | MSW | Thêm công ty → nhập → Lưu | công ty mới trong bảng | frontend/src/features/organization/__tests__/organization.test.tsx::creates a company | pass |
| TC-15 | AC7 — hai lần chuyển chéo đồng thời (A→B, B→A) không sinh vòng | concurrency | integration | 2 đơn vị cấp cao nhất, 5 lượt | gửi đồng thời hai lệnh move | đúng một 200 + một 422; luôn còn đơn vị cấp cao nhất | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::concurrentCrossMovesNeverBuildCycles | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd backend && mvn -B verify` (gồm `*IntegrationTest`; `kit-run test` = `mvn test` bỏ qua chúng) · `cd frontend && npx vitest run`
