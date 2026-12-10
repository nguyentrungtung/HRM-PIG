---
task: TASK-049
title: Sửa góp ý review PR #14 + chống ghi đè khi sửa bằng form cũ (version)
change: 
updated: 2026-12-10
---
# Test cases — TASK-049 Sửa góp ý review PR #14 + chống ghi đè khi sửa bằng form cũ (version)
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
| TC-01 | AC1 — form đơn vị cũ bị từ chối | negative | integration | đơn vị version 0; A lưu (→ version 1) | B gửi PUT với version 0 | 409 COMMON_CONFLICT; tên của A giữ nguyên | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::staleUnitFormIsRejected | pass |
| TC-02 | AC2 — công ty: version cũ 409, version đúng 200 | negative | integration | công ty đã sửa một lần | PUT version cũ; PUT version hiện tại | 409; rồi 200 và version tăng | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::staleCompanyFormIsRejected | pass |
| TC-03 | AC3 — thiếu version khi sửa | negative | integration | đơn vị, công ty có sẵn | PUT không có version | 400 COMMON_VALIDATION_FAILED | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::updateWithoutVersionIsRejected | pass |
| TC-04 | AC4 — compose prod/staging không mặc định mật khẩu; dev có | security | manual | không đặt APP_DB_PASSWORD | `docker compose -f compose.yaml -f compose/compose.prod.yaml config` và bản dev | prod: APP_DB_PASSWORD rỗng, không có APP_DB_USER; dev: app-db-local-only | manual — cấu hình compose, không có test runner; ghi kết quả lệnh vào §7 | manual — pass 2026-12-10 (lệnh ở §7) |
| TC-05 | AC5 — lỗi mạng khi lưu không làm vỡ trang | negative | component | MSW trả `HttpResponse.error()` cho POST /companies | tạo công ty | thông báo "Không lưu được…", trang vẫn hoạt động | frontend/src/features/organization/__tests__/organization.test.tsx::shows a generic message on network failure | pass |
| TC-06 | AC6 — danh sách công ty lỗi → thông báo + Thử lại | negative | component | GET /companies 500 lần đầu, 200 lần sau | mở /to-chuc/cong-ty, bấm Thử lại | thấy thông báo lỗi; sau Thử lại thấy danh sách | frontend/src/features/organization/__tests__/organization.test.tsx::shows load error with retry | pass |
| TC-07 | AC7 — cha bị xoá khi hộp thêm đang mở | negative | component | MSW: sau khi mở hộp, cây tải lại không còn Hà Nội | nhập và Lưu | request có parentId = Hà Nội; hiện lỗi 422 | frontend/src/features/organization/__tests__/organization.test.tsx::keeps the parent chosen when the dialog opened | pass |
| TC-08 | AC1 (giao diện) — lưu bằng form cũ báo người khác đã sửa | negative | component | MSW PUT /units trả 409 COMMON_CONFLICT | sửa đơn vị → Lưu | "Dữ liệu đã được người khác thay đổi…"; request có version | frontend/src/features/organization/__tests__/organization.test.tsx::sends the version and reports a conflict | pass |
| TC-13 | AC2 (giao diện) + review — form công ty cũ đóng lại, trang báo xung đột | negative | component | MSW PUT /companies trả 409 | sửa công ty → Lưu | hộp đóng; trang hiện "Dữ liệu đã được người khác thay đổi…"; request có version 0 | frontend/src/features/organization/__tests__/organization.test.tsx::closes a stale company form and reports the conflict | pass |
| TC-14 | AC8 — khởi động lần đầu dùng chèn nguyên tử | positive | unit | kho rỗng (mock) | GroupService.run | gọi insertIfAbsent("GROUP", …), không save | backend/src/test/java/vn/hrmpig/organization/internal/service/GroupServiceTest.java::firstStartCreatesTheGroupWithAnAtomicInsert | pass |
| TC-09 | AC8 — tạo tập đoàn đồng thời | concurrency | integration | DB dùng chung | 4 luồng riêng, chốt CountDownLatch, gọi insertIfAbsent cùng mã; GroupService.run đi qua insertIfAbsent (unit) | không lỗi; một dòng mã đó | backend/src/test/java/vn/hrmpig/organization/TenantIsolationIntegrationTest.java::groupCreationIsIdempotentUnderConcurrency | pass |
| TC-10 | AC9 — seeder tạo một quản trị hệ thống | positive | unit | kho tài khoản rỗng (giả) | run() hai lần | 1 tài khoản, system_admin, hash `{argon2}`; lần 2 không tạo | backend/src/test/java/vn/hrmpig/identity/internal/service/AdminSeederTest.java::seedsOneSystemAdminOnce | pass |
| TC-11 | TASK-013 TC-09 bổ sung — path nhánh con sau khi chuyển | regression | integration | MB, HN > KT | chuyển HN dưới MB | unit_path(KT) = /MB-id/HN-id/KT-id/ | backend/src/test/java/vn/hrmpig/organization/OrganizationApiIntegrationTest.java::movedSubtreeKeepsItsPathUnderTheNewParent | pass |
| TC-12 | AC10 — header ở 360px | positive | manual | đăng nhập quản trị, viewport 360px | mở trang chủ | không cuộn ngang, nút Đăng xuất hiện | manual — bố cục CSS, jsdom không tính layout; kiểm bằng DevTools 360px | manual — pass 2026-12-10 (người dùng kiểm) |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd backend && mvn -B verify` (unit + `*IntegrationTest` qua Failsafe) · `cd frontend && npm test`
