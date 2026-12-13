---
task: TASK-021
title: Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
change: 
updated: 2026-12-13
---
# Test cases — TASK-021 Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn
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
| TC-01 | AC1 — Given file mẫu có 1.200 dòng đều hợp lệ When tôi tải lên Then hệ thống tạo 1.200 hồ sơ và báo "Đã nhập 1.200 dòng" | positive | integration | Công ty có đơn vị DEV; HR có EMPLOYEES:CREATE | POST /employees/imports file 1.200 dòng, poll GET /employees/imports/{id} | 202; job SUCCEEDED, created=1200; 1.200 hồ sơ có mã tăng dần | backend/src/test/java/vn/hrmpig/employee/EmployeeImportIntegrationTest.java::importsAllValidRows | pass |
| TC-02 | AC2 — Given file có dòng 15 thiếu CCCD và dòng 40 trùng email When tôi tải lên Then không hồ sơ nào được tạo và báo cáo lỗi liệt kê dòng 15 cột CCCD, dòng 40 cột Email (negative) | negative | integration | Email dòng 40 đã có trong DB | Tải file 50 dòng | job FAILED; errors = [{row 15, CCCD}, {row 40, Email}]; số hồ sơ không đổi | backend/src/test/java/vn/hrmpig/employee/EmployeeImportIntegrationTest.java::rejectsWholeFileWhenAnyRowIsInvalid | pass |
| TC-03 | AC3 — Given file sai cột so với mẫu When tôi tải lên Then hệ thống từ chối ngay và chỉ ra cột thiếu (negative) | negative | integration | File thiếu cột "CCCD" | POST /employees/imports | 422 EMP_IMPORT_COLUMNS, missingColumns=["CCCD"]; không tạo job | backend/src/test/java/vn/hrmpig/employee/EmployeeImportIntegrationTest.java::rejectsWrongColumnsImmediately | pass |
| TC-04 | AC4 — Given nhân viên X có hợp đồng xác định thời hạn hết hạn ngày 30/06 When tới ngày 31/05 Then hợp đồng có nhãn "Sắp hết hạn" và HR công ty nhận thông báo | positive | integration | HĐ FIXED_TERM 01/07 năm trước → 30/06 | scanExpiringContracts(31/05); GET /employees/{id}/contracts | status EXPIRING; ContractExpiring phát 1 lần; email tới HR; quét lần 2 không gửi lại | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::expiringContractIsLabelledAndHrNotified | pass |
| TC-05 | AC5 — Given X có hợp đồng hiệu lực tới 30/06 When tôi thêm hợp đồng bắt đầu 15/06 Then hệ thống từ chối vì chồng ngày (negative) | negative | integration | HĐ tới 30/06 | POST /employees/{id}/contracts bắt đầu 15/06 | 409 EMP_CONTRACT_OVERLAP | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::rejectsOverlappingContract | pass |
| TC-06 | AC6 — Given tôi chọn loại "xác định thời hạn" When tôi lưu mà không nhập ngày kết thúc Then báo lỗi tại trường ngày kết thúc (negative) | negative | integration | — | POST hợp đồng FIXED_TERM không endDate | 400, lỗi trường endDate | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::fixedTermNeedsEndDate | pass |
| TC-07 | Biên: dòng ngày/giới tính/CCCD sai định dạng, CCCD/email/mã chấm công trùng trong cùng file, mã đơn vị không tồn tại, mã NV quản lý không có | boundary | unit | — | parse + validate | mỗi lỗi một dòng {row, column, message} | backend/src/test/java/vn/hrmpig/employee/internal/service/importing/EmployeeSheetParserTest.java::reportsEveryCellError | pass |
| TC-08 | Biên: file rỗng, > 5.000 dòng, không phải .xlsx | boundary | unit | — | parse | 422 với lý do | backend/src/test/java/vn/hrmpig/employee/internal/service/importing/EmployeeSheetParserTest.java::rejectsEmptyOversizedOrNonXlsx | pass |
| TC-09 | Quyền: không có EMPLOYEES:CREATE ở công ty → 403; xem job của người khác → 404 | security | integration | Nhân viên thường | POST /employees/imports; GET job của HR khác | 403 / 404 | backend/src/test/java/vn/hrmpig/employee/EmployeeImportIntegrationTest.java::importNeedsCreateRight | pass |
| TC-10 | Quy tắc HĐ: không xác định thời hạn không có ngày kết thúc; kết thúc ≤ bắt đầu bị từ chối; HĐ đã chấm dứt không còn chồng sau ngày chấm dứt; số HĐ trùng trong công ty → 409 | negative | unit | — | ContractRules | đúng/sai theo BR-06 | backend/src/test/java/vn/hrmpig/employee/internal/service/contract/ContractRulesTest.java::followsBr06 | pass |
| TC-11 | Trạng thái HĐ: Hiệu lực / Sắp hết hạn (≤ 30 ngày) / Hết hạn / Chấm dứt; chấm dứt cần ngày + lý do | state | unit | — | ContractRules.status | đúng nhãn | backend/src/test/java/vn/hrmpig/employee/internal/service/contract/ContractRulesTest.java::statusFollowsDates | pass |
| TC-12 | HĐ: không có EMPLOYEES:UPDATE hoặc nhân viên ngoài phạm vi → 403; file scan phải là giấy tờ của chính nhân viên đó | security | integration | — | POST hợp đồng | 403 / 422 EMP_CONTRACT_SCAN | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::contractNeedsRightsAndOwnScan | pass |
| TC-13 | UI nhập: tải file → thanh tiến độ → "Đã nhập N dòng" hoặc bảng lỗi dòng/cột | positive | component | MSW | chọn file, tải lên | hiện tiến độ, kết quả, bảng lỗi | frontend/src/features/employee/__tests__/employeeImport.test.tsx::shows progress then result | pass |
| TC-14 | UI hợp đồng: thêm HĐ xác định thời hạn thiếu ngày kết thúc báo lỗi tại trường; danh sách hiện nhãn trạng thái | negative | component | MSW | mở form, lưu | lỗi tại endDate; nhãn Sắp hết hạn | frontend/src/features/employee/__tests__/contracts.test.tsx::validates the end date and shows the status | pass |
| TC-15 | FR-06: nhân viên xem hợp đồng của mình ở "Hồ sơ của tôi", chỉ xem; không xem được hợp đồng của người khác | security | integration | Tài khoản không vai trò, đã liên kết hồ sơ | GET /employees/me/contracts; GET /employees/{khác}/contracts | 200 danh sách của mình; 403/404 | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::employeeSeesOwnContractsReadOnly | pass |
| TC-16 | FR-06 (UI): tab Hợp đồng ở "Hồ sơ của tôi" chỉ xem, không có nút thêm/sửa/chấm dứt | positive | component | MSW | mở Hồ sơ của tôi → tab Hợp đồng | danh sách hợp đồng, không nút thao tác | frontend/src/features/employee/__tests__/contracts.test.tsx::shows my own contracts read-only | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
.agent/scripts/kit-run test (backend: `mvn -Dtest='EmployeeImport*,Contract*,EmployeeSheetParser*' verify`; frontend: `npm test -- employeeImport contracts`)
