---
task: TASK-018
title: Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm
change: 
updated: 2026-12-13
---
# Test cases — TASK-018 Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm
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
| TC-01 | AC1: HR công ty A thêm trường "Size áo" kiểu danh sách (S, M, L) → định nghĩa trường của A có "Size áo"; lưu hồ sơ với "M" thì đọc lại được | positive | integration | HR có EMPLOYEES:UPDATE ở A | POST /employees/custom-fields; PUT /employees/{id} customValues | 201; hồ sơ trả customValues có "M" | backend/src/test/java/vn/hrmpig/employee/CustomFieldIntegrationTest.java::definesSelectFieldAndStoresValue | pass |
| TC-02 | AC2: trường bắt buộc bỏ trống → 422, lỗi tại customValues.<id>; giá trị ngoài danh sách / sai kiểu số, ngày → 422 tại trường | negative | integration | Trường "Size áo" bắt buộc | PUT hồ sơ không có giá trị; giá trị "XL"; số "abc" | 422 EMPLOYEE_CUSTOM_VALUE, errors[].field = customValues.<id> | backend/src/test/java/vn/hrmpig/employee/CustomFieldIntegrationTest.java::requiredAndTypedValuesAreChecked | pass |
| TC-03 | AC3: công ty B không khai báo → danh sách trường của B không có "Size áo"; gửi id trường của A vào hồ sơ B bị từ chối | negative | integration | Trường chỉ ở A | GET /employees/custom-fields?companyId=B; PUT hồ sơ B với id trường A | không có trường; 422 | backend/src/test/java/vn/hrmpig/employee/CustomFieldIntegrationTest.java::otherCompanyDoesNotSeeField | pass |
| TC-04 | Định nghĩa: trùng tên trong công ty → 409; đổi kiểu → 422; ẩn trường giữ giá trị cũ và không còn bắt buộc; quá 30 trường → 422 | negative | integration |  | POST trùng tên; PUT đổi type; DELETE | 409/422; giá trị cũ còn trong DB | backend/src/test/java/vn/hrmpig/employee/CustomFieldIntegrationTest.java::definitionRules | pass |
| TC-05 | Quyền: không có EMPLOYEES:UPDATE ở công ty → 403 khi khai báo; người xem (VIEW) đọc được định nghĩa | security | integration | Tài khoản chỉ VIEW | POST/GET custom-fields | 403 / 200 | backend/src/test/java/vn/hrmpig/employee/CustomFieldIntegrationTest.java::needsUpdateRightToDefine | pass |
| TC-06 | AC4: X ở Kế toán, điều chuyển sang Kinh doanh hiệu lực tương lai → trước ngày X vẫn ở Kế toán; job ngày hiệu lực áp dụng → X thuộc Kinh doanh; quá trình công tác có 2 dòng, dòng Kế toán có đến ngày = hiệu lực − 1 | positive | integration | Đồng hồ cố định | POST /employees/{id}/transfers; chạy applyDueTransfers(ngày) | unitId đổi đúng ngày; lịch sử giữ dòng cũ | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::futureTransferAppliesOnEffectiveDateAndKeepsHistory | pass |
| TC-07 | Điều chuyển ngày quá khứ (> ngày bắt đầu dòng chính hiện tại) áp dụng ngay; ngày trước đó → 422; đã có 1 điều chuyển chờ → 409; huỷ điều chuyển chờ → dòng cũ mở lại | negative | integration |  | POST transfers các ngày; DELETE /assignments/{id} | 201/422/409; huỷ khôi phục | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::transferDateRulesAndCancel | pass |
| TC-08 | AC5: kiêm nhiệm ở đơn vị công ty B cho X thuộc A → 422 EMPLOYEE_ASSIGNMENT_COMPANY; kiêm nhiệm trong A được ghi, không đổi đơn vị chính | negative | integration | 2 công ty | POST /employees/{id}/concurrent-posts | 422; 201 và unitId giữ nguyên | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::concurrentPostOnlyInSameCompany | pass |
| TC-09 | Sửa hồ sơ không đổi được đơn vị/chức danh/quản lý trực tiếp (phải qua điều chuyển) → 422 EMPLOYEE_TRANSFER_REQUIRED; hồ sơ cũ có dòng công tác từ migration | negative | integration |  | PUT hồ sơ đổi unitId | 422 | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::profileEditCannotMoveEmployee | pass |
| TC-10 | Quyền: điều chuyển cần EMPLOYEES:UPDATE và với tới cả đơn vị cũ lẫn đơn vị mới; nhân viên xem quá trình công tác của mình qua /employees/me/assignments (FR-06) | security | integration | Tài khoản phạm vi đơn vị | POST transfers sang đơn vị ngoài phạm vi; GET /employees/me/assignments | 403; 200 chỉ của mình | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::rightsAndOwnHistory | pass |
| TC-11 | UI: form hồ sơ hiện các trường tuỳ chỉnh của công ty; trường bắt buộc bỏ trống báo lỗi tại trường | positive | component | MSW | mở form, lưu | có ô "Size áo"; lỗi tại ô | frontend/src/features/employee/__tests__/customFields.test.tsx::shows company custom fields and checks required ones | pass |
| TC-12 | UI: trang khai báo trường — thêm trường danh sách chọn với các lựa chọn | positive | component | MSW | Thêm trường | gửi đúng body, danh sách cập nhật | frontend/src/features/employee/__tests__/customFields.test.tsx::adds a select field | pass |
| TC-13 | UI: tab Quá trình công tác — điều chuyển, danh sách có dòng cũ và mới, nhãn "Chờ hiệu lực" | positive | component | MSW | Điều chuyển | gửi đúng body; hiện lịch sử | frontend/src/features/employee/__tests__/assignments.test.tsx::transfers an employee and shows the history | pass |
| TC-14 | Hồ sơ có ngày vào làm tương lai: không huỷ được dòng chính đầu (422); điều chuyển vẫn được (không bị coi là "đang chờ"); đơn vị còn trong quá trình công tác không xoá được (409 UNIT_HAS_EMPLOYEES); "hôm nay" theo giờ Việt Nam | negative | integration | | DELETE dòng đầu; POST transfers; DELETE /units/{id}; WorkDay.today lúc 23:30 UTC | 422 / 201 / 409; ngày hôm sau | backend/src/test/java/vn/hrmpig/employee/AssignmentIntegrationTest.java::futureHireKeepsItsFirstPost | pass |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
backend: `mvn verify -Dtest='CustomField*,Assignment*' -Dit.test='CustomField*,Assignment*'`; frontend: `npm test -- customFields assignments`
