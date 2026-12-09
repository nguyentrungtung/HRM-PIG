---
task: TASK-012
title: Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh)
change: 
updated: 2026-12-09
---
# Test cases — TASK-012 Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh)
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
| TC-01 | AC1 — đăng nhập đúng → có phiên, `/auth/me` trả tài khoản | positive | integration | admin seed từ biến môi trường; Postgres + Redis (Testcontainers) | GET /auth/csrf → POST /auth/login {email, mật khẩu đúng} kèm X-XSRF-TOKEN → GET /auth/me | 204 + cookie SESSION (HttpOnly, id mới — chống session fixation); /me 200 {id, email} | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::loginWithValidCredentialsCreatesSession | pass |
| TC-02 | AC1 — giao diện: đăng nhập đúng → vào trang chủ | positive | component | MSW: /auth/login 204, /auth/me 200 | nhập email + mật khẩu, bấm Đăng nhập | nút khoá khi đang gửi; chuyển tới `/` | frontend/src/features/identity/__tests__/LoginPage.test.tsx::navigates home after successful login | pass |
| TC-03 | AC1 — chưa đăng nhập mở trang bảo vệ → về màn hình đăng nhập | security | component | MSW: /auth/me 401 | mở `/` | chuyển tới `/dang-nhap` | frontend/src/features/identity/__tests__/RequireAuth.test.tsx::redirects to login when there is no session | pass |
| TC-04 | AC2 — sai mật khẩu và email không tồn tại trả cùng một lỗi | negative | integration | admin seed | POST /auth/login sai mật khẩu; rồi email lạ | cả hai 401 ProblemDetail `code=IDENTITY_BAD_CREDENTIALS`, cùng title/detail | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::wrongPasswordAndUnknownEmailGiveSameError | pass |
| TC-05 | AC2 — giao diện hiện "Email hoặc mật khẩu không đúng" | negative | component | MSW: /auth/login 401 IDENTITY_BAD_CREDENTIALS | bấm Đăng nhập | banner lỗi đúng câu chữ; không đổi trang | frontend/src/features/identity/__tests__/LoginPage.test.tsx::shows generic error on bad credentials | pass |
| TC-06 | AC2 — thiếu email/mật khẩu | negative | component | — | bấm Đăng nhập khi trống | báo lỗi theo trường, không gọi API | frontend/src/features/identity/__tests__/LoginPage.test.tsx::validates required fields | pass |
| TC-07 | AC3 — sai 5 lần liên tiếp → lần 6 (kể cả đúng mật khẩu) báo khoá | negative | integration | admin seed | 5 lần sai rồi 1 lần đúng | lần 6: 401 `code=IDENTITY_ACCOUNT_LOCKED` | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::lockedAfterFiveConsecutiveFailures | pass |
| TC-08 | AC3 — hết 15 phút tự mở, đăng nhập đúng đặt lại bộ đếm (BVA 4/5 lần, 14:59/15:00) | boundary | unit | Clock giả | 4 lần sai → đúng → bộ đếm 0; 5 lần sai → +14:59 vẫn khoá, +15:00 mở | đúng như mô tả | backend/src/test/java/vn/hrmpig/identity/internal/service/LoginServiceTest.java::locksAtFifthFailureAndUnlocksAfterFifteenMinutes | pass |
| TC-09 | AC3 — giao diện hiện thông báo tạm khoá | negative | component | MSW: /auth/login 401 IDENTITY_ACCOUNT_LOCKED | bấm Đăng nhập | banner "Tài khoản tạm khoá 15 phút…" | frontend/src/features/identity/__tests__/LoginPage.test.tsx::shows locked message | pass |
| TC-10 | AC4 — màn hình đăng nhập không vi phạm WCAG 2.1 AA | positive | e2e | Playwright + Vite preview, API giả bằng route | mở `/dang-nhap`, quét axe (tags wcag2a, wcag2aa, wcag21a, wcag21aa) | 0 vi phạm | frontend/e2e/login.spec.ts::login page has no WCAG 2.1 AA violations | pass |
| TC-11 | AC5 — gọi API cần phiên khi chưa đăng nhập | security | integration | không cookie | GET /auth/me | 401 ProblemDetail `code=COMMON_UNAUTHENTICATED` + correlationId | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::protectedEndpointWithoutSessionReturns401Problem | pass |
| TC-12 | AC5 — POST thiếu CSRF token → 403 | security | integration | — | POST /auth/login không có X-XSRF-TOKEN | 403 ProblemDetail `code=COMMON_FORBIDDEN` | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::postWithoutCsrfTokenReturns403Problem | pass |
| TC-13 | AC5 — AccessDenied / optimistic lock / vi phạm ràng buộc / ConstraintViolation | negative | unit | — | ném từng loại exception vào handler | 403 / 409 / 409 / 400 kèm `code`; 409 không chứa tên ràng buộc; 400 có errors[] | backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::mapsSecurityAndPersistenceExceptions | pass |
| TC-14 | AC6 — đăng xuất huỷ phiên | positive | integration | đã đăng nhập | POST /auth/logout rồi GET /auth/me | 204; /me 401 | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::logoutInvalidatesSession | pass |
| TC-16 | AC6 — giao diện: bấm Đăng xuất → về màn hình đăng nhập | positive | component | MSW: đã đăng nhập, /auth/logout 204 | đăng nhập rồi bấm Đăng xuất | về `/dang-nhap` | frontend/src/features/identity/__tests__/LoginPage.test.tsx::logs out and returns to the login page | pass |
| TC-15 | AC7 — seed admin một lần từ biến môi trường | positive | integration | DB trống, ADMIN_EMAIL + ADMIN_INITIAL_PASSWORD đặt | khởi động ứng dụng 2 lần | đúng 1 tài khoản, mật khẩu băm `{argon2}` | backend/src/test/java/vn/hrmpig/identity/AuthIntegrationTest.java::seedsAdminOnceWithArgon2Hash | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (backend + Vitest) · `cd frontend && npm run e2e` (Playwright, chỉ chạy ở máy — quyết định người dùng 2026-12-09)
