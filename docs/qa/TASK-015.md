---
task: TASK-015
title: Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job)
change: 
updated: 2026-12-10
---
# Test cases — TASK-015 Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job)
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
| TC-01 | AC1 — nhân bản "Quản lý" thành "Trưởng ca" | positive | integration | công ty có 4 vai trò mẫu | POST /companies/{id}/roles với quyền của Quản lý bỏ REQUESTS:APPROVE, phạm vi UNIT | 201; GET trả "Trưởng ca" đúng quyền, không có REQUESTS:APPROVE | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::copiedRoleKeepsExactlyTheChosenPermissions | pass |
| TC-02 | AC1 — tên vai trò trùng (không phân biệt hoa thường) | negative | integration | có "Trưởng ca" | tạo "trưởng ca" | 409 IDENTITY_ROLE_NAME_EXISTS | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::duplicateRoleNameIsRejected | pass |
| TC-03 | AC2 — phạm vi đơn vị gồm đơn vị con, không gồm đơn vị/công ty khác | positive | integration | Kinh doanh > KD Miền Bắc; Kế toán; công ty B | gán U vai trò UNIT tại Kinh doanh; U đăng nhập, gọi /auth/me | scope: công ty A, đơn vị {Kinh doanh, KD Miền Bắc}; không Kế toán, không công ty B; GET /companies chỉ A | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::unitScopeCoversTheUnitAndItsChildrenOnly | pass |
| TC-04 | AC2 — hợp nhiều vai trò; phạm vi tập đoàn | boundary | unit | DataScope từ 2 gán: UNIT + COMPANY; 1 gán GROUP | AccessService gộp | COMPANY thắng UNIT trong cùng công ty; GROUP → mọi công ty | backend/src/test/java/vn/hrmpig/identity/internal/service/DataScopesTest.java::unionOfAssignmentsWidensScope | pass |
| TC-05 | AC3 — xoá vai trò đang gán cho 4 người | negative | integration | "Trưởng ca" gán cho 4 tài khoản | DELETE /roles/{id} | 409 IDENTITY_ROLE_IN_USE, accounts = 4 email; vai trò vẫn còn | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::roleInUseCannotBeDeleted | pass |
| TC-06 | AC4 — tạo tài khoản → email kích hoạt → kích hoạt → đăng nhập | positive | integration | JavaMailSender giả bắt thư | POST /accounts {x@congty.vn, Nhân viên}; lấy link từ thư; POST /auth/activate; login | PENDING; 1 thư tới x@congty.vn có link; kích hoạt xong ACTIVE, đăng nhập được; dùng lại token → 400 IDENTITY_TOKEN_INVALID; bảng outbox không chứa token | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::invitedAccountActivatesOnceAndLogsIn | pass |
| TC-07 | AC4 — token sai/hết hạn, mật khẩu ngắn | boundary | integration | token đã hết 72 giờ (Clock) | POST /auth/activate | 400 IDENTITY_TOKEN_INVALID; mật khẩu 9 ký tự → 400 COMMON_VALIDATION_FAILED | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::expiredOrShortActivationIsRejected | pass |
| TC-08 | AC5 — khoá tài khoản đang đăng nhập | negative | integration | X ACTIVE đã đăng nhập | admin POST /accounts/{X}/lock; X gửi GET /auth/me | 401; gọi tiếp vẫn 401 (phiên đã huỷ); login của X bị từ chối | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::lockedAccountIsLoggedOutOnNextRequest | pass |
| TC-09 | AC6 — email trùng (khác hoa thường) | negative | integration | có x@congty.vn | POST /accounts X@CongTy.vn | 409 IDENTITY_EMAIL_EXISTS | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::duplicateEmailIsRejected | pass |
| TC-10 | AC7 — không leo thang quyền | security | integration | HR có USERS:* nhưng không PAYROLL | HR tạo vai trò có PAYROLL:VIEW; vai trò phạm vi GROUP | 403 IDENTITY_PRIVILEGE_ESCALATION cả hai | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::nonAdminCannotGrantMoreThanTheyHave | pass |
| TC-11 | AC8 — không có quyền USERS | security | integration | nhân viên đăng nhập | GET /companies/{id}/roles, POST /accounts | 403 | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::usersWithoutUserAdminPermissionAreForbidden | pass |
| TC-12 | AC9 — vai trò mẫu cho công ty mới và công ty cũ | positive | integration | công ty mới qua API; công ty chèn thẳng DB rồi chạy runner | GET roles | 4 vai trò mẫu; Quản trị + HR có view_sensitive, Quản lý + Nhân viên không | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::everyCompanyGetsTheFourTemplateRoles | pass |
| TC-13 | RLS — vai trò/gán của công ty B không lộ cho người chỉ thấy công ty A | security | integration | kết nối hrm_app, app.company_ids = A | select iam_role, iam_role_assignment | không có dòng của B | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::rolesOfAnotherCompanyAreInvisible | pass |
| TC-14 | AC1/AC3/AC4/AC5 (giao diện) — nhân bản, xoá bị từ chối, tạo tài khoản, khoá | positive | component | MSW | nhân bản vai trò → Lưu; xoá vai trò đang dùng; tạo tài khoản; khoá | form điền sẵn từ nguồn; thông báo liệt kê người dùng; danh sách cập nhật; trạng thái Khoá | frontend/src/features/access/__tests__/access.test.tsx::manages roles and accounts | pass |
| TC-15 | AC4 — SMTP lỗi lần đầu | resilience | integration | JavaMailSender ném lỗi lần 1 | POST /accounts; gửi lại các sự kiện chưa hoàn tất | 201 dù SMTP lỗi; sự kiện còn trong event_publication; gửi lại thì thư tới và sự kiện hoàn tất | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::failedEmailStaysInTheOutboxAndIsSentAgain | pass |
| TC-16 | AC4 — vai trò phạm vi đơn vị không chọn đơn vị | negative | integration | vai trò mẫu "Quản lý" (UNIT) | POST /accounts không unitId | 422 IDENTITY_INVALID_ASSIGNMENT | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::unitScopedRoleNeedsUnitOfItsCompany | pass |
| TC-17 | AC4 (giao diện) — trang /kich-hoat đặt mật khẩu | positive | component | MSW | đặt mật khẩu hợp lệ | thông báo kích hoạt xong + link đăng nhập | frontend/src/features/access/__tests__/access.test.tsx::activates an invited account once | pass |
| TC-17b | AC4 (giao diện) — link không hợp lệ, mật khẩu không khớp | negative | component | MSW: /auth/activate trả 400 | nhập hai mật khẩu khác nhau; rồi gửi với link đã dùng | báo không khớp; báo link không hợp lệ | frontend/src/features/access/__tests__/access.test.tsx::shows an invalid link and a password mismatch | pass |
| TC-18 | AC5 (giao diện) — phiên kết thúc khi đang dùng | negative | component | MSW: /accounts trả 401, /auth/me vẫn 200 | mở trang Tài khoản | về trang đăng nhập | frontend/src/features/access/__tests__/access.test.tsx::goes back to the login page when the session ends (locked account) | pass |
| TC-19 | AC7 — quyền quản lý người dùng chỉ trong công ty của vai trò | security | integration | U có USERS:* ở công ty A, chỉ "Nhân viên" ở B | U xem/tạo vai trò ở B; tạo tài khoản với vai trò của B | 403 cả ba; ở A vẫn 200 | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::userAdminRightsStayInTheirCompany | pass |
| TC-20 | AC7 — người quản lý phạm vi đơn vị không mở rộng phạm vi | security | integration | U có vai trò UNIT + USERS:* tại "Kinh doanh" | tạo vai trò COMPANY; sửa vai trò của chính mình; gán vai trò COMPANY; gán vai trò UNIT ở "Kế toán"; đổi vai trò của chính mình; khoá tài khoản có vai trò COMPANY | 403 tất cả; gán vai trò UNIT ở "KD Miền Bắc" → 201 | backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java::unitScopedUserAdminCannotWidenScope | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock. (email trùng → unique index; sửa vai trò form cũ → version 409; token dùng một lần)
- [x] **External Failures:** Downstream service timeout, network retry, database error handling. (SMTP lỗi → sự kiện outbox chưa hoàn tất, gửi lại: TC-15)

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd backend && mvn -B verify` (unit + `*IntegrationTest`) · `cd frontend && npx vitest run`
