---
task: TASK-026
title: Cấu hình loại đơn + Luồng phê duyệt có điều kiện
change: 
updated: 2026-12-11
---
# Test cases — TASK-026 Cấu hình loại đơn + Luồng phê duyệt có điều kiện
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
| TC-01 | AC1 — công ty mới có bộ 7 loại đơn mẫu | positive | integration | HR công ty | tạo công ty mới; `GET /companies/{id}/request-types` | 7 loại mẫu, ACTIVE, mỗi loại 1 bước "quản lý trực tiếp" | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::newCompanyGetsTemplateTypes | pass |
| TC-02 | AC1 — công ty đã có trước module được bổ sung bộ mẫu khi khởi động, không tạo trùng | regression | integration | công ty chưa có loại đơn | chạy lại runner 2 lần | đúng 7 loại, không trùng | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::startupBackfillIsIdempotent | pass |
| TC-03 | AC2 — tạo loại đơn tự định nghĩa rồi kích hoạt; nhân viên thấy | positive | integration | HR; nhân viên cùng công ty | POST "Đề nghị cấp thiết bị" (Mô tả: chữ, bắt buộc; Đính kèm: file) → activate → nhân viên `GET ?status=ACTIVE` | tạo ở INACTIVE, nhân viên chưa thấy; sau activate nhân viên thấy | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::employeeSeesTypeOnlyAfterActivation | pass |
| TC-04 | AC2 — kích hoạt loại đơn chưa có bước duyệt | negative | integration | loại đơn không có bước | POST activate | 422 `WORKFLOW_ROUTE_REQUIRED` | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::activationNeedsOneStep | pass |
| TC-05 | AC3 — xoá loại đơn mẫu "Công tác" | negative | integration | loại mẫu BUSINESS_TRIP | DELETE /request-types/{id} | 409 `WORKFLOW_TEMPLATE_NOT_DELETABLE`; deactivate thì INACTIVE | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::templateTypeCanOnlyBeDeactivated | pass |
| TC-06 | AC3 — xoá loại đơn tự tạo chưa có đơn | positive | integration | loại tự tạo | DELETE | 204, không còn trong danh sách | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::deletesUnusedCustomType | pass |
| TC-07 | AC4 — đơn 2 ngày chỉ qua bước 1 | positive | unit | bước 1 DIRECT_MANAGER; bước 2 PARENT_UNIT_HEAD khi Số ngày > 3 | giá trị Số ngày = 2 | 1 bước, bước 2 ghi "bỏ qua: điều kiện không thoả" | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::skipsStepWhenConditionFails | pass |
| TC-08 | AC5 — đơn 5 ngày qua bước 1 rồi bước 2 | positive | unit | như TC-07 | Số ngày = 5 | 2 bước: quản lý trực tiếp, trưởng đơn vị cha | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::takesConditionalStepWhenConditionHolds | pass |
| TC-09 | AC4/AC5 — biên điều kiện (= 3) và bỏ trống trường | boundary | unit | như TC-07 | Số ngày = 3; Số ngày trống | bỏ qua bước 2 cả hai trường hợp | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::conditionBoundaryAndMissingValue | pass |
| TC-10 | AC6 — người gửi là trưởng đơn vị của bước → lên cấp kế | negative | unit | cây 3 cấp; người gửi là trưởng đơn vị cha | Số ngày = 5 | bước 2 giao trưởng đơn vị cấp trên nữa, không phải người gửi | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::escalatesWhenApproverIsSubmitter | pass |
| TC-11 | AC6 — lên tới gốc vẫn là người gửi → HR công ty | boundary | unit | người gửi là trưởng đơn vị gốc | Số ngày = 5 | bước giao HR công ty (không gồm người gửi) | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::fallsBackToHrAtTreeRoot | pass |
| TC-12 | AC7 — không có quản lý, đơn vị không có trưởng → HR công ty | negative | unit | managerId trống; đơn vị không có trưởng | gửi | bước 1 = HR công ty, lý do "không tìm được người duyệt" | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::fallsBackToCompanyHr | pass |
| TC-13 | AC7 — quản lý đã nghỉ việc hoặc chưa có tài khoản coi như không có | negative | unit | managerId trỏ nhân viên TERMINATED / không account | gửi | dùng trưởng đơn vị, không có thì HR | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::ignoresInactiveOrAccountlessApprover | pass |
| TC-14 | AC8 — không có quản lý trực tiếp nhưng có trưởng đơn vị | positive | unit | managerId trống; đơn vị có trưởng | gửi | bước 1 = trưởng đơn vị | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::directManagerFallsBackToUnitHead | pass |
| TC-15 | AC4–AC8 — API xem trước luồng chạy end-to-end trên DB | positive | integration | dữ liệu cây + trưởng đơn vị + quản lý thật | POST /request-types/{id}/route-preview | danh sách bước + tên người duyệt khớp resolver | backend/src/test/java/vn/hrmpig/workflow/RoutePreviewIntegrationTest.java::previewsRouteForEmployee | pass |
| TC-16 | AC9 — đặt trưởng đơn vị hợp lệ | positive | integration | nhân viên đang làm cùng công ty | PUT /units/{id} headEmployeeId | 200, UnitResponse có headEmployeeId | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::setsUnitHead | pass |
| TC-17 | AC9 — trưởng đơn vị công ty khác / đã nghỉ việc | negative | integration | nhân viên công ty FEED; nhân viên TERMINATED | PUT /units/{id} | 422 `ORG_UNIT_INVALID_HEAD` | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::refusesInvalidUnitHead | pass |
| TC-18 | AC10 — đặt quản lý trực tiếp hợp lệ | positive | integration | 2 nhân viên cùng công ty | PUT /employees/{id} managerId | 200, có managerId + managerName | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::setsDirectManager | pass |
| TC-19 | AC10 — quản lý là chính mình / công ty khác | negative | integration | — | PUT managerId = id; = nhân viên FEED | 422 `EMPLOYEE_INVALID_MANAGER` | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::refusesInvalidManager | pass |
| TC-20 | AC11 — Nhân viên không tạo/sửa/xoá được; chỉ đọc loại ACTIVE | security | integration | tài khoản vai trò Nhân viên | POST, PUT, DELETE; GET không status; GET ?status=ACTIVE | 403 cho 4 lệnh đầu; GET ACTIVE 200 | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::employeeCannotConfigure | pass |
| TC-21 | AC11 — HR công ty A không thấy/sửa loại đơn công ty B | security | integration | HR chỉ có vai trò ở PIG | GET/PUT /request-types/{id của FEED} | 404 (RLS) | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::otherCompanyCannotSeeTypes | pass |
| TC-22 | AC11 — vai trò HR/Quản trị đã có được thêm quyền REQUEST_TYPES, Quản lý thì không | regression | integration | vai trò mẫu sau migration | đọc quyền vai trò | HR, ADMIN có REQUEST_TYPES:*; MANAGER không | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::templateRolesHoldRequestTypePermission | pass |
| TC-23 | AC12 — xoá / đổi kiểu trường hệ thống loại mẫu | negative | integration | "Nghỉ phép năm" | PUT bỏ "Số ngày nghỉ"; PUT đổi kiểu sang chữ | 422 `WORKFLOW_SYSTEM_FIELD_LOCKED` | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::systemFieldsAreLocked | pass |
| TC-24 | AC12 — thêm trường mới vào loại mẫu | positive | integration | "Nghỉ phép năm" | PUT thêm "Người bàn giao" (chữ) | 200, có trường mới | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::addsFieldToTemplateType | pass |
| TC-25 | AC13 — điều kiện trên trường chữ / giá trị không phải số | negative | integration | loại có trường chữ và số | PUT điều kiện trên trường chữ; "abc" cho trường số | 422 `WORKFLOW_INVALID_CONDITION` chỉ ra bước | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::refusesInvalidCondition | pass |
| TC-26 | Giới hạn: tên trống/101 ký tự, 31 trường, 11 bước, danh sách chọn không có lựa chọn | boundary | integration | — | POST/PUT | 422 theo trường; 100 ký tự, 30 trường, 10 bước thì được | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::enforcesLimits | pass |
| TC-27 | Trùng tên loại đơn trong công ty (không phân biệt hoa thường) | negative | integration | đã có "Công tác" | POST "công tác" | 409 `WORKFLOW_DUPLICATE_NAME` | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::refusesDuplicateName | pass |
| TC-28 | Sửa đồng thời: version cũ | negative | integration | 2 lần PUT cùng version | PUT lần 2 | 409 `CONFLICT` | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::rejectsStaleVersion | pass |
| TC-29 | UI: danh sách loại đơn có nhãn Mẫu (mẫu không có nút Xoá), kích hoạt, tạo mới rồi mở trang cấu hình | positive | component | MSW: loại mẫu + loại tự tạo | mở /request-types, kích hoạt, tạo | toast thành công; gọi đúng API (ngừng dùng làm lại được nên không hỏi; xoá hỏi qua `useConfirm`) | frontend/src/features/workflow/__tests__/workflow.test.tsx::lists templates and activates a new type | pass |
| TC-30 | UI: tab Luồng phê duyệt thêm bước có điều kiện; tab Xem trước hiển thị người duyệt | positive | component | MSW | thêm bước 2 PARENT_UNIT_HEAD, Số ngày > 3; xem trước 5 ngày | gửi PUT đúng body; hiển thị 2 bước + tên | frontend/src/features/workflow/__tests__/workflow.test.tsx::edits route and previews approvers | pass |
| TC-31 | UI: Nhân viên không thấy menu Loại đơn | security | component | quyền chỉ REQUESTS:CREATE | mở layout | không có mục "Loại đơn" | frontend/src/features/workflow/__tests__/workflow.test.tsx::hides menu without request type right | pass |
| TC-32 | UI: chọn trưởng đơn vị | positive | component | MSW | chọn ở hộp đơn vị, Lưu | gửi headEmployeeId | frontend/src/features/organization/__tests__/organization.test.tsx::sets the unit head | pass |
| TC-32b | UI: chọn quản lý trực tiếp | positive | component | MSW | chọn ở form hồ sơ, Lưu | gửi managerId | frontend/src/features/employee/__tests__/employee.test.tsx::sets the direct manager | pass |
| TC-33 | AC6 — người gửi là trưởng chính đơn vị mình → lên cấp kế | negative | unit | người gửi là trưởng đơn vị, không có quản lý | gửi | bước giao trưởng đơn vị cha, ghi "lên cấp" | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::escalatesWhenSubmitterHeadsOwnUnit | pass |
| TC-34 | AC8/Q1 — có quản lý trực tiếp thì ưu tiên hơn trưởng đơn vị | positive | unit | managerId đặt; đơn vị có trưởng | gửi | bước 1 = quản lý trực tiếp | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::directManagerWinsOverUnitHead | pass |
| TC-35 | BR-10/Q3 — người được chỉ định và HR công ty | security | unit | bước EMPLOYEE + COMPANY_HR | gửi | đúng người chỉ định; danh sách HR công ty | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::namedEmployeeAndCompanyHr | pass |
| TC-35b | BR-10/Q3 — HR không tự duyệt đơn của mình | security | unit | bước COMPANY_HR; người gửi là HR | gửi | danh sách HR không có người gửi, rỗng → chưa có người duyệt | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::hrNeverApprovesOwnRequest | pass |
| TC-36 | AC4/Q4 — điều kiện trên trường lựa chọn (= / ≠) | positive | unit | bước có điều kiện Loại = "Ốm" | chọn "Ốm" / "Khác" | đi qua / bỏ qua bước | backend/src/test/java/vn/hrmpig/workflow/internal/service/ApproverResolverTest.java::selectConditionComparesChoice | pass |
| TC-37 | Xem trước: nhân viên công ty khác → 422; thiếu employeeId → 400; Nhân viên không có quyền → 403 | negative | integration | 2 công ty | POST /request-types/{id}/route-preview | 422 WORKFLOW_INVALID_EMPLOYEE, 400, 403 | backend/src/test/java/vn/hrmpig/workflow/RoutePreviewIntegrationTest.java::previewRefusesOutsidersAndEmployees | pass |
| TC-38 | Bước "người được chỉ định" trả kèm tên người duyệt | positive | integration | nhân viên đang làm của công ty | POST loại đơn có bước EMPLOYEE | `steps[].approverName` = họ tên | backend/src/test/java/vn/hrmpig/workflow/RequestTypeIntegrationTest.java::namedApproverComesWithName | pass |
| TC-39 | Dữ liệu mẫu dev có trưởng đơn vị và quản lý trực tiếp | positive | integration | DB trống, seed bật | chạy seed | "quanly" là trưởng đơn vị mình và quản lý nhân viên cùng đơn vị; "admin" là trưởng đơn vị gốc | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::seededApproversResolveRoutes | pass |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
`.agent/scripts/kit-run test` (backend: `RequestTypeIntegrationTest`, `RoutePreviewIntegrationTest`, `ApproverResolverTest`, `OrganizationApiIntegrationTest`, `EmployeeIntegrationTest`, `TenantIsolationIntegrationTest`; frontend: `workflow.test.tsx`, `organization.test.tsx`, `employee.test.tsx`).
