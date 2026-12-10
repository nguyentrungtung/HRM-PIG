---
task: TASK-017
title: Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình
change: 
updated: 2026-12-10
---
# Test cases — TASK-017 Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình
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
| TC-01 | AC1 — HR tạo hồ sơ đủ trường bắt buộc | positive | integration | công ty tiền tố PIG, đơn vị KD | POST /employees hai lần | 201; mã PIG00001 rồi PIG00002; GET trả đúng dữ liệu | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::createdEmployeeGetsTheNextCodeOfItsCompany | pass |
| TC-02 | AC1 — kiểm dữ liệu | negative | integration | | thiếu họ tên; CCCD 11 số; SĐT 9 số; ngày sinh sau ngày vào làm; đơn vị của công ty khác | 400 theo từng trường; đơn vị sai → 422 EMPLOYEE_INVALID_UNIT | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::invalidProfilesAreRejected | pass |
| TC-03 | AC2 — CCCD trùng hồ sơ đang làm việc (công ty khác cùng tập đoàn) | negative | integration | có NV ACTIVE CCCD 001090000001 ở công ty A | tạo hồ sơ CCCD đó ở công ty B | 409 EMPLOYEE_NATIONAL_ID_EXISTS, không lưu | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::duplicateNationalIdOfActiveEmployeeIsRejected | pass |
| TC-04 | AC3 — quản lý không có quyền nhạy cảm | negative | integration | vai trò Quản lý (UNIT) tại KD | GET /employees/{id} NV trong KD | 200; CCCD "********0001", STK che; không có dòng nhật ký VIEW_SENSITIVE | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::managerWithoutSensitiveRightSeesMaskedValues | pass |
| TC-05 | AC4 — HR có quyền nhạy cảm | security | integration | vai trò HR | GET /employees/{id} | CCCD đầy đủ; audit_log có actor = HR, entity = hồ sơ, fields chứa NATIONAL_ID, thời điểm | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::sensitiveViewIsLogged | pass |
| TC-06 | AC5 — Hồ sơ của tôi | positive | integration | tài khoản liên kết NV X | GET /employees/me | 200 hồ sơ X, trường nhạy cảm của X đầy đủ (ghi nhật ký); tài khoản chưa liên kết → 404 EMPLOYEE_PROFILE_NOT_LINKED | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::employeeSeesOwnProfile | pass |
| TC-07 | AC6 — nhân viên mở hồ sơ người khác | negative | integration | vai trò Nhân viên (SELF) | GET /employees/{id người khác}; PUT | 403 | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::employeeCannotOpenSomeoneElsesProfile | pass |
| TC-08 | AC7 — danh sách theo phạm vi đơn vị | positive | integration | KD > KD Miền Bắc; Kế toán; công ty B | U (UNIT tại KD) GET /employees | chỉ NV KD + KD Miền Bắc; không Kế toán, không công ty B; tổng số đúng | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::listFollowsTheDataScope | pass |
| TC-09 | AC8 — liên kết khi lưu hồ sơ | positive | integration | tài khoản x@congty.vn đã có | tạo hồ sơ email X@CongTy.vn | hồ sơ có accountId của tài khoản | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::profileLinksExistingAccount | pass |
| TC-10 | AC8 — liên kết khi tạo tài khoản | positive | integration | hồ sơ email y@congty.vn chưa có tài khoản | POST /accounts y@congty.vn | hồ sơ được gắn tài khoản (chờ sự kiện) | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::newAccountLinksExistingProfile | pass |
| TC-11 | AC9 — nhật ký sửa | positive | integration | hồ sơ có sẵn | PUT đổi SĐT + STK (version đúng); PUT form cũ | nhật ký UPDATE fields = [PHONE, BANK_ACCOUNT], không có giá trị; form cũ → 409 COMMON_CONFLICT | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::updateIsLoggedWithChangedFieldsOnly | pass |
| TC-12 | AC10 — dữ liệu mã hoá trong DB | security | integration | hồ sơ CCCD 001090000001 | select thẳng emp_employee | cột CCCD/STK/MST là bytea không chứa chuỗi gốc; hash CCCD khác giá trị gốc | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::sensitiveColumnsAreEncryptedAtRest | pass |
| TC-13 | BR-20 — nhật ký chỉ thêm | security | integration | kết nối hrm_app | update/delete audit_log | bị từ chối (permission denied) | backend/src/test/java/vn/hrmpig/audit/AuditLogIntegrationTest.java::auditLogIsAppendOnly | pass |
| TC-14 | ADR-0013 — mã hoá AES-GCM | boundary | unit | khoá 32 byte | mã hoá → giải mã; hai lần mã hoá cùng giá trị; sửa 1 byte bản mã; khoá sai độ dài | về đúng giá trị; hai bản mã khác nhau; sửa → lỗi; khoá sai → lỗi khởi tạo | backend/src/test/java/vn/hrmpig/shared/crypto/FieldCipherTest.java::roundTripsAndRejectsTampering | pass |
| TC-15 | AC1/AC3/AC5 (giao diện) — danh sách, tạo, xem che, Hồ sơ của tôi | positive | component | MSW | tạo hồ sơ qua form; mở hồ sơ thấy CCCD che; mở Hồ sơ của tôi | mã mới trong danh sách; dạng che; trang chỉ xem không có nút Sửa | frontend/src/features/employee/__tests__/employee.test.tsx::manages employee profiles | pass |
| TC-16 | AC7 (giao diện) — menu theo quyền | positive | component | MSW: tài khoản không có EMPLOYEES:VIEW | mở ứng dụng | không có menu "Nhân sự", có "Hồ sơ của tôi" | frontend/src/features/employee/__tests__/employee.test.tsx::shows the menu by permission | pass |
| TC-17 | AC6 — vai trò GROUP không mang quyền sang công ty khác | security | integration | HR công ty A + vai trò GROUP chỉ ORGANIZATION:VIEW; hồ sơ ở công ty B | GET /employees; GET /employees/{id B} | danh sách không có hồ sơ B; xem B → 403 | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::groupRoleCarriesNoRightsToOtherCompanies | pass |
| TC-18 | AC4 — người thấy dạng che không sửa được | security | integration | vai trò EMPLOYEES:VIEW+UPDATE, không có quyền nhạy cảm | PUT hồ sơ với email của chính mình | 403; hồ sơ không gắn tài khoản | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::maskedEditorCannotChangeTheRecord | pass |
| TC-19 | AC8 — sửa không chuyển liên kết | security | integration | hồ sơ đã gắn tài khoản | PUT đổi email | 200; accountId giữ nguyên | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::editKeepsTheExistingAccountLink | pass |
| TC-20 | US-05 AC1 — Hồ sơ của tôi không cần vai trò ở công ty của hồ sơ | positive | integration | tài khoản chỉ có vai trò ở công ty khác, hồ sơ ở công ty A | GET /employees/me | 200, đúng hồ sơ, ghi VIEW_SENSITIVE | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::ownProfileNeedsNoRoleInItsCompany | pass |
| TC-21 | AC2 — chuỗi rỗng ở trường tuỳ chọn = bỏ trống | boundary | integration | — | POST với MST, số BHXH, STK, SĐT khẩn cấp, MST người phụ thuộc = "" ; MST = "12" | 201, các trường null; "12" → 400 taxCode | backend/src/test/java/vn/hrmpig/employee/EmployeeIntegrationTest.java::emptyOptionalValuesCountAsAbsent | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming. (CCCD 12 số, SĐT 10 số, mã đệm 5 số: TC-01, TC-02)
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields. (TC-02, TC-03)
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR). (TC-04, TC-05, TC-07, TC-08, TC-12, TC-13, TC-17, TC-18, TC-19)
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed). (CCCD chỉ trùng với hồ sơ ACTIVE: TC-03)
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock. (bộ đếm mã khoá dòng; version: TC-11)
- [x] **External Failures:** Downstream service timeout, network retry, database error handling. (thiếu khoá mã hoá → không khởi động: TC-14; sự kiện tạo tài khoản qua outbox: TC-10)

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd backend && mvn -B verify` · `cd frontend && npx vitest run`
